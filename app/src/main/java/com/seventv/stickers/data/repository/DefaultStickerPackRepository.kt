package com.seventv.stickers.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.seventv.stickers.R
import com.seventv.stickers.whatsapp.StickerContentProvider
import com.seventv.stickers.core.common.result.StickerError
import com.seventv.stickers.core.common.result.StickerResult
import com.seventv.stickers.whatsapp.WhatsAppWhitelistChecker
import com.seventv.stickers.core.domain.engine.PackSplittingEngine
import com.seventv.stickers.core.domain.model.PackSticker
import com.seventv.stickers.core.domain.model.StickerPack
import com.seventv.stickers.core.media.StickerMediaPipeline
import com.seventv.stickers.core.media.model.AnimationFrame
import com.seventv.stickers.core.media.animated.DefaultFrameExtractor
import com.seventv.stickers.core.network.downloader.EmoteDownloader
import com.seventv.stickers.core.network.model.EmoteProvider
import com.seventv.stickers.core.network.model.SevenTvEmote
import com.seventv.stickers.data.local.AppDatabase
import com.seventv.stickers.data.local.dao.StickerDao
import com.seventv.stickers.data.local.dao.StickerPackDao
import com.seventv.stickers.data.local.entity.PackWithStickers
import com.seventv.stickers.data.local.entity.StickerEntity
import com.seventv.stickers.data.local.entity.StickerPackEntity
import com.seventv.stickers.data.local.storage.StickerStorageManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

class DefaultStickerPackRepository(
    private val stickerPackDao: StickerPackDao,
    private val stickerDao: StickerDao,
    private val storageManager: StickerStorageManager,
    private val emoteBridge: EmoteStickerBridge,
    private val mediaPipeline: StickerMediaPipeline,
    private val splittingEngine: PackSplittingEngine = PackSplittingEngine,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val sevenTvRepository: SevenTvRepository? = null,
    private val context: Context? = null
) : StickerPackRepository {

    constructor(
        database: AppDatabase,
        storageManager: StickerStorageManager,
        mediaPipeline: StickerMediaPipeline,
        sevenTvRepository: SevenTvRepository,
        splittingEngine: PackSplittingEngine = PackSplittingEngine,
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
        context: Context? = null,
        emoteDownloader: EmoteDownloader? = null
    ) : this(
        stickerPackDao = database.stickerPackDao(),
        stickerDao = database.stickerDao(),
        storageManager = storageManager,
        emoteBridge = EmoteStickerBridge(sevenTvRepository, mediaPipeline, emoteDownloader),
        mediaPipeline = mediaPipeline,
        splittingEngine = splittingEngine,
        dispatcher = dispatcher,
        sevenTvRepository = sevenTvRepository,
        context = context?.applicationContext
    )

    override fun observeAllPacks(): Flow<List<StickerPack>> {
        return stickerPackDao.observeAllPacks()
            .map { packsWithStickers ->
                packsWithStickers.map { toDomain(it) }
            }
            .flowOn(dispatcher)
    }

    override suspend fun getPack(identifier: String): StickerResult<StickerPack> = withContext(dispatcher) {
        try {
            val packWithStickers = stickerPackDao.getPackByIdentifier(identifier)
            if (packWithStickers == null) {
                StickerResult.Failure(StickerError.PackNotFound(identifier))
            } else {
                StickerResult.Success(toDomain(packWithStickers))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StickerResult.Failure(StickerError.StorageIoError(e))
        }
    }

    override suspend fun createPacksFromEmotes(
        basePackName: String,
        publisher: String,
        emotes: List<SevenTvEmote>,
        onProgress: ((current: Int, total: Int) -> Unit)?,
        originSetId: String?,
        originStreamerName: String?
    ): StickerResult<List<StickerPack>> = withContext(dispatcher) {
        try {
            val splitResult = splittingEngine.splitEmotes(basePackName, emotes)
            val splitPlans = when (splitResult) {
                is StickerResult.Success -> splitResult.data
                is StickerResult.Failure -> return@withContext splitResult
            }

            val createdPacks = mutableListOf<StickerPack>()

            for (plan in splitPlans) {
                val packIdentifier = UUID.randomUUID().toString()
                val packDir = storageManager.getPackDirectory(packIdentifier)
                val stagingDir = File(packDir, "staging").apply { mkdirs() }

                val stickerEntities = mutableListOf<StickerEntity>()
                var firstProcessedFile: File? = null

                try {
                    val semaphore = Semaphore(4)
                    val totalInPlan = plan.emotes.size
                    val completedCounter = AtomicInteger(0)

                    val processedResults = coroutineScope {
                        plan.emotes.mapIndexed { index, emote ->
                            async(Dispatchers.Default) {
                                semaphore.withPermit {
                                    val stickerId = UUID.randomUUID().toString()
                                    val processResult = emoteBridge.convertEmoteToSticker(
                                        emote = emote,
                                        outputDir = stagingDir,
                                        allowStaticFallback = !plan.isAnimated
                                    )
                                    val done = completedCounter.incrementAndGet()
                                    onProgress?.invoke(done, totalInPlan)
                                    ProcessItem(
                                        index = index,
                                        emote = emote,
                                        stickerId = stickerId,
                                        result = processResult
                                    )
                                }
                            }
                        }.awaitAll()
                    }

                    val firstFailure = processedResults.firstOrNull { it.result is StickerResult.Failure }
                    if (firstFailure != null) {
                        stagingDir.deleteRecursively()
                        storageManager.deletePackDirectory(packIdentifier)
                        for (p in createdPacks) {
                            stickerPackDao.deletePack(p.identifier)
                            storageManager.deletePackDirectory(p.identifier)
                        }
                        return@withContext firstFailure.result as StickerResult.Failure
                    }

                    for (item in processedResults.sortedBy { it.index }) {
                        val processedSticker = (item.result as StickerResult.Success).data
                        if (firstProcessedFile == null) {
                            firstProcessedFile = processedSticker.file
                        }

                        val stickerBytes = processedSticker.file.readBytes()
                        val savedFile = storageManager.saveStickerFile(
                            packIdentifier = packIdentifier,
                            stickerId = item.stickerId,
                            bytes = stickerBytes
                        )

                        val relativePath = "sticker_packs/$packIdentifier/sticker_${item.stickerId}.webp"
                        stickerEntities.add(
                            StickerEntity(
                                id = item.stickerId,
                                packIdentifier = packIdentifier,
                                emoteId = item.emote.id,
                                emoteName = item.emote.name,
                                relativeFilePath = relativePath,
                                emojis = com.seventv.stickers.core.domain.mapper.EmoteEmojiMapper.mapEmoteNameToEmojis(item.emote.name),
                                fileLength = savedFile.length(),
                                sortOrder = item.index,
                                provider = item.emote.provider.name
                            )
                        )
                    }

                    if (firstProcessedFile == null || !firstProcessedFile.exists()) {
                        stagingDir.deleteRecursively()
                        storageManager.deletePackDirectory(packIdentifier)
                        for (p in createdPacks) {
                            stickerPackDao.deletePack(p.identifier)
                            storageManager.deletePackDirectory(p.identifier)
                        }
                        return@withContext StickerResult.Failure(StickerError.CorruptedSourceData)
                    }

                    val options = BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    var firstBitmap: Bitmap? = BitmapFactory.decodeFile(firstProcessedFile.absolutePath, options)
                    val extraFramesToRecycle = mutableListOf<AnimationFrame>()

                    if (firstBitmap == null) {
                        val frameExtractor = DefaultFrameExtractor()
                        val framesResult = frameExtractor.extractFrames(firstProcessedFile.readBytes())
                        if (framesResult is StickerResult.Success && framesResult.data.isNotEmpty()) {
                            firstBitmap = framesResult.data.first().bitmap
                            if (framesResult.data.size > 1) {
                                extraFramesToRecycle.addAll(framesResult.data.drop(1))
                            }
                        }
                    }

                    if (firstBitmap == null) {
                        stagingDir.deleteRecursively()
                        storageManager.deletePackDirectory(packIdentifier)
                        for (p in createdPacks) {
                            stickerPackDao.deletePack(p.identifier)
                            storageManager.deletePackDirectory(p.identifier)
                        }
                        return@withContext StickerResult.Failure(StickerError.CorruptedSourceData)
                    }

                    val trayOutFile = File(stagingDir, "tray_icon.png")
                    val trayResult = try {
                        mediaPipeline.processTrayIcon(firstBitmap, trayOutFile)
                    } finally {
                        for (extra in extraFramesToRecycle) {
                            if (!extra.bitmap.isRecycled) {
                                extra.bitmap.recycle()
                            }
                        }
                        if (!firstBitmap.isRecycled) {
                            firstBitmap.recycle()
                        }
                    }

                    when (trayResult) {
                        is StickerResult.Success -> {
                            val trayBytes = trayOutFile.readBytes()
                            storageManager.saveTrayIcon(packIdentifier, trayBytes)
                        }
                        is StickerResult.Failure -> {
                            stagingDir.deleteRecursively()
                            storageManager.deletePackDirectory(packIdentifier)
                            for (p in createdPacks) {
                                stickerPackDao.deletePack(p.identifier)
                                storageManager.deletePackDirectory(p.identifier)
                            }
                            return@withContext trayResult
                        }
                    }

                    stagingDir.deleteRecursively()

                    val trayRelativePath = "sticker_packs/$packIdentifier/tray_icon.png"
                    val createdAt = System.currentTimeMillis()
                    val packEntity = StickerPackEntity(
                        identifier = packIdentifier,
                        name = plan.packName,
                        publisher = publisher,
                        trayImageRelativePath = trayRelativePath,
                        isAnimated = plan.isAnimated,
                        isWhitelisted = false,
                        createdAt = createdAt,
                        originSetId = originSetId,
                        originStreamerName = originStreamerName
                    )

                    stickerPackDao.insertPackWithStickers(packEntity, stickerEntities)

                    val domainStickers = stickerEntities.sortedBy { it.sortOrder }.map { entity ->
                        PackSticker(
                            id = entity.id,
                            packIdentifier = entity.packIdentifier,
                            emoteId = entity.emoteId,
                            emoteName = entity.emoteName,
                            filePath = storageManager.getAbsoluteFile(entity.relativeFilePath).absolutePath,
                            emojis = entity.emojis,
                            fileLength = entity.fileLength,
                            sortOrder = entity.sortOrder,
                            provider = EmoteProvider.fromName(entity.provider)
                        )
                    }

                    val domainPack = StickerPack(
                        identifier = packIdentifier,
                        name = plan.packName,
                        publisher = publisher,
                        trayImagePath = storageManager.getAbsoluteFile(trayRelativePath).absolutePath,
                        isAnimated = plan.isAnimated,
                        isWhitelisted = false,
                        stickers = domainStickers,
                        createdAt = createdAt,
                        originSetId = originSetId,
                        originStreamerName = originStreamerName
                    )

                    createdPacks.add(domainPack)

                } catch (e: CancellationException) {
                    stagingDir.deleteRecursively()
                    storageManager.deletePackDirectory(packIdentifier)
                    for (p in createdPacks) {
                        stickerPackDao.deletePack(p.identifier)
                        storageManager.deletePackDirectory(p.identifier)
                    }
                    throw e
                } catch (e: Exception) {
                    stagingDir.deleteRecursively()
                    storageManager.deletePackDirectory(packIdentifier)
                    for (p in createdPacks) {
                        stickerPackDao.deletePack(p.identifier)
                        storageManager.deletePackDirectory(p.identifier)
                    }
                    return@withContext StickerResult.Failure(StickerError.StorageIoError(e))
                }
            }

            for (p in createdPacks) {
                notifyPackModified(p.identifier)
            }
            StickerResult.Success(createdPacks)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StickerResult.Failure(StickerError.StorageIoError(e))
        }
    }

    override suspend fun deletePack(identifier: String): StickerResult<Unit> = withContext(dispatcher) {
        try {
            stickerPackDao.deletePack(identifier)
            storageManager.deletePackDirectory(identifier)
            notifyPackModified(identifier)
            StickerResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StickerResult.Failure(StickerError.StorageIoError(e))
        }
    }

    override suspend fun deletePacks(identifiers: List<String>): StickerResult<Unit> = withContext(dispatcher) {
        try {
            stickerPackDao.deletePacks(identifiers)
            for (id in identifiers) {
                storageManager.deletePackDirectory(id)
                notifyPackModified(id)
            }
            StickerResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StickerResult.Failure(StickerError.StorageIoError(e))
        }
    }

    override suspend fun renamePack(identifier: String, newName: String): StickerResult<Unit> = withContext(dispatcher) {
        try {
            stickerPackDao.updatePackName(identifier, newName)
            stickerPackDao.incrementImageDataVersion(identifier)
            notifyPackModified(identifier)
            StickerResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StickerResult.Failure(StickerError.StorageIoError(e))
        }
    }

    override suspend fun mergePacks(
        sourcePackIdentifiers: List<String>,
        basePackName: String
    ): StickerResult<List<StickerPack>> = withContext(dispatcher) {
        try {
            if (sourcePackIdentifiers.size < 2) {
                return@withContext StickerResult.Failure(StickerError.InsufficientStickers(sourcePackIdentifiers.size, 2))
            }

            val sourcePacks = sourcePackIdentifiers.map { id ->
                stickerPackDao.getPackByIdentifier(id)
                    ?: return@withContext StickerResult.Failure(StickerError.PackNotFound(id))
            }

            val isAnimated = sourcePacks.first().pack.isAnimated
            if (sourcePacks.any { it.pack.isAnimated != isAnimated }) {
                return@withContext StickerResult.Failure(
                    StickerError.UnsupportedFormat(
                        context?.getString(R.string.packs_error_merge_mixed)
                            ?: "Cannot merge animated and static packs together."
                    )
                )
            }

            val seenEmoteIds = mutableSetOf<String>()
            val seenEmoteNames = mutableSetOf<String>()
            val allStickers = sourcePacks.flatMap { it.stickers }
                .filter { sticker ->
                    val id = sticker.emoteId.trim()
                    val name = sticker.emoteName.trim().lowercase()
                    val isDuplicate = (id.isNotEmpty() && seenEmoteIds.contains(id)) ||
                        (name.isNotEmpty() && seenEmoteNames.contains(name))
                    if (!isDuplicate) {
                        if (id.isNotEmpty()) seenEmoteIds.add(id)
                        if (name.isNotEmpty()) seenEmoteNames.add(name)
                        true
                    } else {
                        false
                    }
                }
            if (allStickers.size < 3) {
                return@withContext StickerResult.Failure(
                    StickerError.InsufficientStickers(allStickers.size, 3)
                )
            }

            val chunks = partitionStickersIntoPacks(allStickers, maxPerPack = 30, minPerPack = 3)
            val createdPacks = mutableListOf<StickerPack>()
            val packsToInsert = mutableListOf<Pair<StickerPackEntity, List<StickerEntity>>>()
            val createdPackDirectories = mutableListOf<java.io.File>()

            try {
                for ((chunkIndex, chunk) in chunks.withIndex()) {
                    val newPackId = java.util.UUID.randomUUID().toString()
                    val packName = if (chunks.size == 1) basePackName else "$basePackName ${chunkIndex + 1}"
                    val packDir = storageManager.getPackDirectory(newPackId)
                    packDir.mkdirs()
                    createdPackDirectories.add(packDir)

                    val newPackStickers = mutableListOf<PackSticker>()
                    val newPackStickerEntities = mutableListOf<StickerEntity>()
                    var firstSavedFile: java.io.File? = null

                    for ((stickerIndex, sticker) in chunk.withIndex()) {
                        val newStickerId = java.util.UUID.randomUUID().toString()
                        val sourceFile = storageManager.getAbsoluteFile(sticker.relativeFilePath)
                        val bytes = if (sourceFile.exists()) {
                            sourceFile.readBytes()
                        } else {
                            val fallback = java.io.File(storageManager.getPackDirectory(sticker.packIdentifier), "sticker_${sticker.id}.webp")
                            if (fallback.exists()) fallback.readBytes() else ByteArray(0)
                        }

                        if (bytes.isNotEmpty()) {
                            val savedFile = storageManager.saveStickerFile(newPackId, newStickerId, bytes)
                            if (firstSavedFile == null) {
                                firstSavedFile = savedFile
                            }
                            val relativePath = "sticker_packs/$newPackId/sticker_${newStickerId}.webp"
                            var newSoundRelativePath: String? = null
                            var newSoundFilePath: String? = null
                            val srcSoundRel = sticker.soundRelativePath
                            if (!srcSoundRel.isNullOrBlank()) {
                                val srcSoundFile = storageManager.getAbsoluteFile(srcSoundRel)
                                if (srcSoundFile.exists() && srcSoundFile.length() > 0L) {
                                    val ext = srcSoundFile.extension.lowercase().ifBlank { "m4a" }
                                    val savedSound = storageManager.saveStickerSoundFile(
                                        packIdentifier = newPackId,
                                        stickerId = newStickerId,
                                        extension = ext,
                                        bytes = srcSoundFile.readBytes()
                                    )
                                    newSoundRelativePath = "sticker_packs/$newPackId/${savedSound.name}"
                                    newSoundFilePath = savedSound.absolutePath
                                }
                            }
                            val entity = StickerEntity(
                                id = newStickerId,
                                packIdentifier = newPackId,
                                emoteId = sticker.emoteId,
                                emoteName = sticker.emoteName,
                                relativeFilePath = relativePath,
                                emojis = sticker.emojis,
                                fileLength = savedFile.length(),
                                sortOrder = stickerIndex,
                                provider = sticker.provider,
                                soundRelativePath = newSoundRelativePath
                            )
                            newPackStickerEntities.add(entity)
                            newPackStickers.add(
                                PackSticker(
                                    id = newStickerId,
                                    packIdentifier = newPackId,
                                    emoteId = sticker.emoteId,
                                    emoteName = sticker.emoteName,
                                    filePath = savedFile.absolutePath,
                                    emojis = sticker.emojis,
                                    fileLength = savedFile.length(),
                                    sortOrder = stickerIndex,
                                    provider = EmoteProvider.fromName(sticker.provider),
                                    soundFilePath = newSoundFilePath
                                )
                            )
                        }
                    }

                    var traySaved = false
                    for (srcId in sourcePackIdentifiers) {
                        val srcTrayPng = java.io.File(storageManager.getPackDirectory(srcId), "tray_icon.png")
                        if (srcTrayPng.exists() && srcTrayPng.length() > 0) {
                            storageManager.saveTrayIcon(newPackId, srcTrayPng.readBytes())
                            traySaved = true
                            break
                        }
                        val srcTrayWebp = java.io.File(storageManager.getPackDirectory(srcId), "tray_icon.webp")
                        if (srcTrayWebp.exists() && srcTrayWebp.length() > 0) {
                            try {
                                val bmp = BitmapFactory.decodeFile(srcTrayWebp.absolutePath)
                                if (bmp != null) {
                                    val baos = java.io.ByteArrayOutputStream()
                                    bmp.compress(Bitmap.CompressFormat.PNG, 100, baos)
                                    storageManager.saveTrayIcon(newPackId, baos.toByteArray())
                                    bmp.recycle()
                                    traySaved = true
                                    break
                                }
                            } catch (_: Exception) {}
                        }
                    }

                    if (!traySaved && firstSavedFile != null && firstSavedFile.exists()) {
                        val stagingDir = java.io.File(packDir, "staging_tray").apply { mkdirs() }
                        val trayOutFile = java.io.File(stagingDir, "tray_icon.png")
                        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                        var firstBitmap: Bitmap? = BitmapFactory.decodeFile(firstSavedFile.absolutePath, options)
                        if (firstBitmap == null) {
                            val frameExtractor = DefaultFrameExtractor()
                            val framesResult = frameExtractor.extractFrames(firstSavedFile.readBytes())
                            if (framesResult is StickerResult.Success && framesResult.data.isNotEmpty()) {
                                firstBitmap = framesResult.data.first().bitmap
                            }
                        }

                        if (firstBitmap != null) {
                            try {
                                val trayResult = mediaPipeline.processTrayIcon(firstBitmap, trayOutFile)
                                if (trayResult is StickerResult.Success && trayOutFile.exists()) {
                                    storageManager.saveTrayIcon(newPackId, trayOutFile.readBytes())
                                }
                            } finally {
                                stagingDir.deleteRecursively()
                                if (!firstBitmap.isRecycled) firstBitmap.recycle()
                            }
                        }
                    }

                    val createdAt = System.currentTimeMillis() + chunkIndex
                    val trayRelativePath = "sticker_packs/$newPackId/tray_icon.png"
                    val packEntity = StickerPackEntity(
                        identifier = newPackId,
                        name = packName,
                        publisher = "7TV Stickers",
                        trayImageRelativePath = trayRelativePath,
                        isAnimated = isAnimated,
                        isWhitelisted = false,
                        createdAt = createdAt
                    )
                    packsToInsert.add(packEntity to newPackStickerEntities)

                    createdPacks.add(
                        StickerPack(
                            identifier = newPackId,
                            name = packName,
                            publisher = "7TV Stickers",
                            trayImagePath = storageManager.getAbsoluteFile(trayRelativePath).absolutePath,
                            isAnimated = isAnimated,
                            isWhitelisted = false,
                            stickers = newPackStickers
                        )
                    )
                }

                stickerPackDao.replacePacksWithMerged(sourcePackIdentifiers, packsToInsert)

                for (srcId in sourcePackIdentifiers) {
                    storageManager.deletePackDirectory(srcId)
                    notifyPackModified(srcId)
                }

                for (p in createdPacks) {
                    notifyPackModified(p.identifier)
                }
                StickerResult.Success(createdPacks)
            } catch (e: Throwable) {
                for (dir in createdPackDirectories) {
                    dir.deleteRecursively()
                }
                if (e is CancellationException) throw e
                StickerResult.Failure(StickerError.StorageIoError(e))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StickerResult.Failure(StickerError.StorageIoError(e))
        }
    }

    private fun <T> partitionStickersIntoPacks(items: List<T>, maxPerPack: Int = 30, minPerPack: Int = 3): List<List<T>> {
        if (items.size <= maxPerPack) return listOf(items)
        val rawChunks = items.chunked(maxPerPack).toMutableList()
        if (rawChunks.size > 1 && rawChunks.last().size < minPerPack) {
            val needed = minPerPack - rawChunks.last().size
            val prev = rawChunks[rawChunks.size - 2].toMutableList()
            val last = rawChunks.last().toMutableList()
            if (prev.size - needed >= minPerPack) {
                val stolen = prev.takeLast(needed)
                rawChunks[rawChunks.size - 2] = prev.dropLast(needed)
                rawChunks[rawChunks.size - 1] = stolen + last
            }
        }
        return rawChunks
    }

    override suspend fun deleteStickerFromPack(packIdentifier: String, stickerId: String): StickerResult<Unit> = withContext(dispatcher) {
        try {
            stickerDao.deleteSticker(stickerId)
            storageManager.deleteStickerFile(packIdentifier, stickerId)
            stickerPackDao.incrementImageDataVersion(packIdentifier)
            notifyPackModified(packIdentifier)
            StickerResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StickerResult.Failure(StickerError.StorageIoError(e))
        }
    }

    override suspend fun addEmotesToPack(packIdentifier: String, emotes: List<SevenTvEmote>): StickerResult<Unit> = withContext(dispatcher) {
        try {
            val pack = stickerPackDao.getPackByIdentifier(packIdentifier)
                ?: return@withContext StickerResult.Failure(StickerError.PackNotFound(packIdentifier))

            val packIsAnimated = pack.pack.isAnimated
            if (emotes.any { it.isAnimated != packIsAnimated }) {
                return@withContext StickerResult.Failure(
                    StickerError.UnsupportedFormat(
                        context?.getString(R.string.packs_error_add_mixed)
                            ?: "Cannot mix animated and static stickers in the same pack"
                    )
                )
            }

            val currentCount = pack.stickers.size
            if (currentCount + emotes.size > 30) {
                return@withContext StickerResult.Failure(StickerError.ExceedsPackLimit(currentCount + emotes.size, 30))
            }

            val packDir = storageManager.getPackDirectory(packIdentifier)
            val stagingDir = File(packDir, "staging").apply { mkdirs() }

            try {
                val semaphore = Semaphore(4)
                val processedResults = coroutineScope {
                    emotes.mapIndexed { index, emote ->
                        async(Dispatchers.Default) {
                            semaphore.withPermit {
                                val stickerId = UUID.randomUUID().toString()
                                val processResult = emoteBridge.convertEmoteToSticker(
                                    emote = emote,
                                    outputDir = stagingDir,
                                    allowStaticFallback = false
                                )
                                ProcessItem(
                                    index = index,
                                    emote = emote,
                                    stickerId = stickerId,
                                    result = processResult
                                )
                            }
                        }
                    }.awaitAll()
                }

                val firstFailure = processedResults.firstOrNull { it.result is StickerResult.Failure }
                if (firstFailure != null) {
                    stagingDir.deleteRecursively()
                    return@withContext firstFailure.result as StickerResult.Failure
                }

                val savedFiles = mutableListOf<File>()
                val entitiesToInsert = mutableListOf<StickerEntity>()
                for (item in processedResults.sortedBy { it.index }) {
                    val processedSticker = (item.result as StickerResult.Success).data
                    val stickerBytes = processedSticker.file.readBytes()
                    val savedFile = storageManager.saveStickerFile(
                        packIdentifier = packIdentifier,
                        stickerId = item.stickerId,
                        bytes = stickerBytes
                    )
                    savedFiles.add(savedFile)

                    val relativePath = "sticker_packs/$packIdentifier/sticker_${item.stickerId}.webp"
                    val entity = StickerEntity(
                        id = item.stickerId,
                        packIdentifier = packIdentifier,
                        emoteId = item.emote.id,
                        emoteName = item.emote.name,
                        relativeFilePath = relativePath,
                        emojis = com.seventv.stickers.core.domain.mapper.EmoteEmojiMapper.mapEmoteNameToEmojis(item.emote.name),
                        fileLength = savedFile.length(),
                        sortOrder = currentCount + item.index,
                        provider = item.emote.provider.name
                    )
                    entitiesToInsert.add(entity)
                }

                val inserted = stickerPackDao.addStickersIfUnderLimit(packIdentifier, entitiesToInsert)
                if (!inserted) {
                    for (file in savedFiles) {
                        file.delete()
                    }
                    stagingDir.deleteRecursively()
                    return@withContext StickerResult.Failure(
                        StickerError.ExceedsPackLimit(currentCount + entitiesToInsert.size, 30)
                    )
                }

                stagingDir.deleteRecursively()
                notifyPackModified(packIdentifier)
                StickerResult.Success(Unit)
            } catch (e: Exception) {
                stagingDir.deleteRecursively()
                if (e is CancellationException) throw e
                StickerResult.Failure(StickerError.StorageIoError(e))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StickerResult.Failure(StickerError.StorageIoError(e))
        }
    }

    override suspend fun addCustomStickerToPack(
        packIdentifier: String,
        emoteId: String,
        emoteName: String,
        webpBytes: ByteArray,
        soundBytes: ByteArray?,
        soundExtension: String,
        emojis: List<String>,
        provider: EmoteProvider
    ): StickerResult<Unit> = withContext(dispatcher) {
        try {
            if (webpBytes.isEmpty()) {
                return@withContext StickerResult.Failure(StickerError.CorruptedSourceData)
            }
            val pack = stickerPackDao.getPackByIdentifier(packIdentifier)
                ?: return@withContext StickerResult.Failure(StickerError.PackNotFound(packIdentifier))

            val currentCount = pack.stickers.size
            if (currentCount + 1 > 30) {
                return@withContext StickerResult.Failure(StickerError.ExceedsPackLimit(currentCount + 1, 30))
            }

            val stickerId = UUID.randomUUID().toString()
            val savedWebpFile = storageManager.saveStickerFile(
                packIdentifier = packIdentifier,
                stickerId = stickerId,
                bytes = webpBytes
            )
            var savedSoundFile: File? = null
            var soundRelativePath: String? = null
            if (soundBytes != null && soundBytes.isNotEmpty()) {
                val file = storageManager.saveStickerSoundFile(
                    packIdentifier = packIdentifier,
                    stickerId = stickerId,
                    extension = soundExtension,
                    bytes = soundBytes
                )
                savedSoundFile = file
                soundRelativePath = "sticker_packs/$packIdentifier/${file.name}"
            }

            val validEmojis = emojis.map { it.trim() }.filter { it.isNotEmpty() }.take(3)
                .ifEmpty { listOf("🔊") }
            val nextSortOrder = (pack.stickers.maxOfOrNull { it.sortOrder } ?: -1) + 1
            val entity = StickerEntity(
                id = stickerId,
                packIdentifier = packIdentifier,
                emoteId = emoteId.ifBlank { stickerId },
                emoteName = emoteName.trim().ifBlank { "Sound Sticker" }.take(128),
                relativeFilePath = "sticker_packs/$packIdentifier/${savedWebpFile.name}",
                emojis = validEmojis,
                fileLength = savedWebpFile.length(),
                sortOrder = nextSortOrder,
                provider = provider.name,
                soundRelativePath = soundRelativePath
            )

            val inserted = stickerPackDao.addStickersIfUnderLimit(packIdentifier, listOf(entity))
            if (!inserted) {
                savedWebpFile.delete()
                savedSoundFile?.delete()
                return@withContext StickerResult.Failure(StickerError.ExceedsPackLimit(currentCount + 1, 30))
            }

            notifyPackModified(packIdentifier)
            StickerResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StickerResult.Failure(StickerError.StorageIoError(e))
        }
    }

    override suspend fun removeSoundFromSticker(
        packIdentifier: String,
        stickerId: String
    ): StickerResult<Unit> = withContext(dispatcher) {
        try {
            stickerDao.updateSoundRelativePath(stickerId, null)
            storageManager.deleteStickerSoundFiles(packIdentifier, stickerId)
            stickerPackDao.incrementImageDataVersion(packIdentifier)
            notifyPackModified(packIdentifier)
            StickerResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StickerResult.Failure(StickerError.StorageIoError(e))
        }
    }

    override suspend fun updateStickerEmojis(
        stickerId: String,
        emojis: List<String>
    ): StickerResult<Unit> = withContext(dispatcher) {
        try {
            val validEmojis = emojis.map { it.trim() }.filter { it.isNotEmpty() }
            if (validEmojis.isEmpty() || validEmojis.size > 3) {
                return@withContext StickerResult.Failure(
                    StickerError.ValidationError(
                        context?.getString(R.string.packs_error_emoji_range)
                            ?: "Each sticker must have 1 to 3 valid emojis."
                    )
                )
            }
            val packIdentifier = stickerDao.getPackIdentifierForSticker(stickerId)
            stickerDao.updateEmojis(stickerId, validEmojis)
            if (packIdentifier != null) {
                stickerPackDao.incrementImageDataVersion(packIdentifier)
                notifyPackModified(packIdentifier)
            }
            StickerResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StickerResult.Failure(StickerError.StorageIoError(e))
        }
    }

    override suspend fun reorderStickers(
        packIdentifier: String,
        orderedStickerIds: List<String>
    ): StickerResult<Unit> = withContext(dispatcher) {
        try {
            val packWithStickers = stickerPackDao.getPackByIdentifier(packIdentifier)
                ?: return@withContext StickerResult.Failure(StickerError.PackNotFound(packIdentifier))

            val existingStickers = packWithStickers.stickers.sortedBy { it.sortOrder }
            if (existingStickers.isEmpty() || orderedStickerIds.isEmpty()) {
                return@withContext StickerResult.Success(Unit)
            }

            val existingIds = existingStickers.map { it.id }.toSet()
            val validOrderedIds = orderedStickerIds.filter { it in existingIds }.distinct()
            val remainingIds = existingStickers.map { it.id }.filter { it !in validOrderedIds }
            val finalOrderedIds = validOrderedIds + remainingIds

            val previousFirstId = existingStickers.firstOrNull()?.id
            val newFirstId = finalOrderedIds.firstOrNull()

            stickerDao.reorderStickers(packIdentifier, finalOrderedIds)

            if (newFirstId != null && newFirstId != previousFirstId) {
                val firstSticker = existingStickers.firstOrNull { it.id == newFirstId }
                if (firstSticker != null) {
                    val stickerFile = storageManager.getAbsoluteFile(firstSticker.relativeFilePath)
                    if (stickerFile.exists()) {
                        val regenResult = regenerateTrayIconFromStickerFile(packIdentifier, stickerFile)
                        if (regenResult is StickerResult.Failure) {
                            return@withContext regenResult
                        }
                    }
                }
            }

            stickerPackDao.incrementImageDataVersion(packIdentifier)
            notifyPackModified(packIdentifier)
            StickerResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StickerResult.Failure(StickerError.StorageIoError(e))
        }
    }

    override suspend fun setStickerAsTrayIcon(
        packIdentifier: String,
        stickerId: String
    ): StickerResult<Unit> = withContext(dispatcher) {
        try {
            val packWithStickers = stickerPackDao.getPackByIdentifier(packIdentifier)
                ?: return@withContext StickerResult.Failure(StickerError.PackNotFound(packIdentifier))

            val existingStickers = packWithStickers.stickers.sortedBy { it.sortOrder }
            val targetSticker = existingStickers.firstOrNull { it.id == stickerId }
                ?: return@withContext StickerResult.Failure(
                    StickerError.ValidationError(
                        context?.getString(R.string.packs_error_sticker_not_found, stickerId)
                            ?: "Sticker not found in pack: $stickerId"
                    )
                )

            val newOrderedIds = listOf(stickerId) + existingStickers.map { it.id }.filter { it != stickerId }
            stickerDao.reorderStickers(packIdentifier, newOrderedIds)

            val stickerFile = storageManager.getAbsoluteFile(targetSticker.relativeFilePath)
            if (stickerFile.exists()) {
                val regenResult = regenerateTrayIconFromStickerFile(packIdentifier, stickerFile)
                if (regenResult is StickerResult.Failure) {
                    return@withContext regenResult
                }
            }

            stickerPackDao.incrementImageDataVersion(packIdentifier)
            notifyPackModified(packIdentifier)
            StickerResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StickerResult.Failure(StickerError.StorageIoError(e))
        }
    }

    private suspend fun regenerateTrayIconFromStickerFile(
        packIdentifier: String,
        stickerFile: File
    ): StickerResult<Unit> {
        val packDir = storageManager.getPackDirectory(packIdentifier)
        val stagingDir = File(packDir, "staging_tray_${UUID.randomUUID()}").apply { mkdirs() }
        val trayOutFile = File(stagingDir, "tray_icon.png")

        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bitmap: Bitmap? = BitmapFactory.decodeFile(stickerFile.absolutePath, options)
        val extraFramesToRecycle = mutableListOf<AnimationFrame>()

        try {
            if (bitmap == null) {
                val frameExtractor = DefaultFrameExtractor()
                val framesResult = frameExtractor.extractFrames(stickerFile.readBytes())
                if (framesResult is StickerResult.Success && framesResult.data.isNotEmpty()) {
                    bitmap = framesResult.data.first().bitmap
                    if (framesResult.data.size > 1) {
                        extraFramesToRecycle.addAll(framesResult.data.drop(1))
                    }
                }
            }

            val sourceBitmap = bitmap
                ?: return StickerResult.Failure(StickerError.CorruptedSourceData)

            val trayResult = mediaPipeline.processTrayIcon(sourceBitmap, trayOutFile)
            return when (trayResult) {
                is StickerResult.Success -> {
                    val trayBytes = trayOutFile.readBytes()
                    storageManager.saveTrayIcon(packIdentifier, trayBytes)
                    StickerResult.Success(Unit)
                }
                is StickerResult.Failure -> trayResult
            }
        } finally {
            stagingDir.deleteRecursively()
            for (extra in extraFramesToRecycle) {
                if (!extra.bitmap.isRecycled) {
                    extra.bitmap.recycle()
                }
            }
            if (bitmap != null && !bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    override suspend fun updatePackWhitelisted(
        identifier: String,
        isWhitelisted: Boolean
    ): StickerResult<Unit> = withContext(dispatcher) {
        try {
            stickerPackDao.updateWhitelisted(identifier, isWhitelisted)
            StickerResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StickerResult.Failure(StickerError.StorageIoError(e))
        }
    }

    override suspend fun syncWhitelistStatus(
        context: Context,
        packIdentifier: String
    ): StickerResult<Boolean> = withContext(dispatcher) {
        try {
            val isWhitelisted = WhatsAppWhitelistChecker.isPackWhitelisted(context, packIdentifier)
            stickerPackDao.updateWhitelisted(packIdentifier, isWhitelisted)
            StickerResult.Success(isWhitelisted)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            StickerResult.Failure(StickerError.StorageIoError("Failed to sync whitelist: ${e.message}"))
        }
    }

    override suspend fun markPackSynced(
        packIdentifier: String
    ): StickerResult<Unit> = withContext(dispatcher) {
        try {
            stickerPackDao.markPackSynced(packIdentifier)
            StickerResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            StickerResult.Failure(StickerError.StorageIoError(e))
        }
    }

    private fun notifyPackModified(packIdentifier: String) {
        val resolver = context?.contentResolver ?: return
        try {
            val metadataUri = Uri.Builder()
                .scheme("content")
                .authority(StickerContentProvider.AUTHORITY)
                .appendPath("metadata")
                .build()
            val packMetadataUri = Uri.Builder()
                .scheme("content")
                .authority(StickerContentProvider.AUTHORITY)
                .appendPath("metadata")
                .appendPath(packIdentifier)
                .build()
            val stickersUri = Uri.Builder()
                .scheme("content")
                .authority(StickerContentProvider.AUTHORITY)
                .appendPath("stickers")
                .appendPath(packIdentifier)
                .build()

            resolver.notifyChange(metadataUri, null)
            resolver.notifyChange(packMetadataUri, null)
            resolver.notifyChange(stickersUri, null)
        } catch (_: Exception) {
        }
    }

    override suspend fun checkForPackUpdates(
        packIdentifier: String
    ): StickerResult<List<SevenTvEmote>> = withContext(dispatcher) {
        try {
            val packWithStickers = stickerPackDao.getPackByIdentifier(packIdentifier)
                ?: return@withContext StickerResult.Failure(StickerError.PackNotFound(packIdentifier))

            val originSetId = packWithStickers.pack.originSetId
            if (originSetId.isNullOrBlank()) {
                return@withContext StickerResult.Failure(
                    StickerError.ValidationError(
                        context?.getString(R.string.packs_sync_not_linked)
                            ?: "This pack is not linked to a 7TV emote set."
                    )
                )
            }

            val repo = sevenTvRepository
                ?: return@withContext StickerResult.Failure(
                    StickerError.NetworkError(
                        message = context?.getString(R.string.packs_error_repo_unavailable)
                            ?: "7TV repository is unavailable."
                    )
                )

            val existingEmoteIds = packWithStickers.stickers.map { it.emoteId }.toSet()
            when (val setResult = repo.getEmoteSet(originSetId)) {
                is StickerResult.Success -> {
                    val newEmotes = setResult.data.emotes.filter { !existingEmoteIds.contains(it.id) }
                    StickerResult.Success(newEmotes)
                }
                is StickerResult.Failure -> {
                    val streamerName = packWithStickers.pack.originStreamerName
                    if (!streamerName.isNullOrBlank()) {
                        when (val channelResult = repo.getChannelData(streamerName)) {
                            is StickerResult.Success -> {
                                val channelEmotes = channelResult.data.activeSet.emotes
                                val newEmotes = channelEmotes.filter { !existingEmoteIds.contains(it.id) }
                                StickerResult.Success(newEmotes)
                            }
                            is StickerResult.Failure -> {
                                StickerResult.Failure(setResult.error)
                            }
                        }
                    } else {
                        StickerResult.Failure(setResult.error)
                    }
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            StickerResult.Failure(StickerError.StorageIoError("Error al verificar novedades: ${e.message}"))
        }
    }

    private fun toDomain(packWithStickers: PackWithStickers): StickerPack {
        return StickerPack(
            identifier = packWithStickers.pack.identifier,
            name = packWithStickers.pack.name,
            publisher = packWithStickers.pack.publisher,
            trayImagePath = storageManager.getAbsoluteFile(packWithStickers.pack.trayImageRelativePath).absolutePath,
            isAnimated = packWithStickers.pack.isAnimated,
            isWhitelisted = packWithStickers.pack.isWhitelisted,
            stickers = packWithStickers.stickers.sortedBy { it.sortOrder }.map { entity ->
                PackSticker(
                    id = entity.id,
                    packIdentifier = entity.packIdentifier,
                    emoteId = entity.emoteId,
                    emoteName = entity.emoteName,
                    filePath = storageManager.getAbsoluteFile(entity.relativeFilePath).absolutePath,
                    emojis = entity.emojis,
                    fileLength = entity.fileLength,
                    sortOrder = entity.sortOrder,
                    provider = EmoteProvider.fromName(entity.provider),
                    soundFilePath = entity.soundRelativePath
                        ?.takeIf { it.isNotBlank() }
                        ?.let { storageManager.getAbsoluteFile(it).absolutePath }
                )
            },
            createdAt = packWithStickers.pack.createdAt,
            originSetId = packWithStickers.pack.originSetId,
            originStreamerName = packWithStickers.pack.originStreamerName,
            imageDataVersion = packWithStickers.pack.imageDataVersion,
            lastSyncedVersion = packWithStickers.pack.lastSyncedVersion
        )
    }

    private data class ProcessItem(
        val index: Int,
        val emote: SevenTvEmote,
        val stickerId: String,
        val result: StickerResult<com.seventv.stickers.core.media.model.ProcessedSticker>
    )
}
