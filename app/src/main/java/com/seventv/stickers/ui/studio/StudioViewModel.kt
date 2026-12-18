package com.seventv.stickers.ui.studio

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.seventv.stickers.R
import com.seventv.stickers.core.common.result.StickerError
import com.seventv.stickers.core.common.result.StickerResult
import com.seventv.stickers.core.common.text.UiText
import com.seventv.stickers.core.domain.mapper.EmoteEmojiMapper
import com.seventv.stickers.core.domain.model.StickerPack
import com.seventv.stickers.core.media.sound.AudioInspector
import com.seventv.stickers.core.media.sound.SoundStickerExporter
import com.seventv.stickers.core.media.sound.SoundStickerSpecs
import com.seventv.stickers.core.media.sound.StudioCanvasBackground
import com.seventv.stickers.core.media.sound.StudioLoopMode
import com.seventv.stickers.core.media.sound.StudioScaleMode
import com.seventv.stickers.core.media.sound.VoiceRecorderController
import com.seventv.stickers.core.network.downloader.EmoteDownloader
import com.seventv.stickers.core.network.model.EmoteProvider
import com.seventv.stickers.core.network.model.SevenTvEmote
import com.seventv.stickers.core.network.model.toSevenTvEmote
import com.seventv.stickers.core.network.model.toUnifiedEmote
import com.seventv.stickers.data.repository.AggregatedEmoteCatalogRepository
import com.seventv.stickers.data.repository.SevenTvRepository
import com.seventv.stickers.data.repository.StickerPackRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class StudioViewModel(
    context: Context,
    private val sevenTvRepository: SevenTvRepository,
    private val aggregatedRepository: AggregatedEmoteCatalogRepository? = null,
    private val emoteDownloader: EmoteDownloader? = null,
    private val audioInspector: AudioInspector,
    private val voiceRecorder: VoiceRecorderController,
    private val soundStickerExporter: SoundStickerExporter,
    private val stickerPackRepository: StickerPackRepository? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    @SuppressLint("StaticFieldLeak")
    private val appContext: Context = context.applicationContext

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var emoteSearchJob: Job? = null
    private var exportJob: Job? = null
    private var packSaveJob: Job? = null
    private var autoStoppedHandledFile: File? = null

    init {
        viewModelScope.launch {
            voiceRecorder.state.collect { recState ->
                val wasRecording = _uiState.value.recordingState.isRecording
                _uiState.update { it.copy(recordingState = recState) }

                // If MediaRecorder hit maxDuration auto-stop, import the recorded file automatically
                val recorded = recState.recordedFile
                if (wasRecording && !recState.isRecording && recorded != null && recorded != autoStoppedHandledFile) {
                    autoStoppedHandledFile = recorded
                    importAudioFromUri(Uri.fromFile(recorded), isFromMicrophone = true)
                }
            }
        }

        if (stickerPackRepository != null) {
            viewModelScope.launch {
                stickerPackRepository.observeAllPacks().collect { packs ->
                    _uiState.update { it.copy(availablePacks = packs) }
                }
            }
        }
    }

    fun applyVisualSelection(selection: StudioVisualSelection) {
        _uiState.update { current ->
            val next = current.copy(
                visual = selection,
                isEmotePickerOpen = false,
                exportState = StudioExportState.Idle,
                packSaveState = StudioPackSaveState.Idle
            )
            reclampAudioToVisual(next)
        }
    }

    fun onSelectEmoteVisual(emote: SevenTvEmote) {
        applyVisualSelection(StudioVisualSelection.EmoteVisual(emote))
    }

    fun onSelectLocalFileVisual(filePath: String, displayName: String, isAnimated: Boolean) {
        applyVisualSelection(
            StudioVisualSelection.LocalFileVisual(
                filePath = filePath,
                displayName = displayName,
                isAnimated = isAnimated
            )
        )
    }

    private data class ResolvedGalleryMetadata(
        val displayName: String,
        val isAnimated: Boolean,
        val isVideo: Boolean
    )

    fun onSelectGalleryVisual(uri: Uri) {
        viewModelScope.launch {
            val metadata = withContext(ioDispatcher) {
                resolveVisualMetadata(uri)
            }
            applyVisualSelection(
                StudioVisualSelection.GalleryVisual(
                    uri = uri,
                    displayName = metadata.displayName,
                    isAnimated = metadata.isAnimated || metadata.isVideo,
                    isVideo = metadata.isVideo
                )
            )
            if (metadata.isVideo &&
                _uiState.value.audio is StudioAudioSelection.None &&
                !_uiState.value.recordingState.isRecording
            ) {
                tryAutoImportVideoAudio(uri)
            }
        }
    }

    private suspend fun tryAutoImportVideoAudio(uri: Uri) {
        _uiState.update {
            it.copy(
                isLoadingAudio = true,
                audioError = null,
                isAudioPreviewPlaying = false
            )
        }
        when (val result = audioInspector.inspect(uri)) {
            is StickerResult.Success -> {
                val info = result.data
                _uiState.update { state ->
                    if (state.audio !is StudioAudioSelection.None || state.recordingState.isRecording) {
                        state.copy(isLoadingAudio = false)
                    } else {
                        val maxDur = state.maxClipDurationMs
                        val (startMs, endMs) = SoundStickerSpecs.clampTrimRange(
                            startMs = 0L,
                            endMs = minOf(info.durationMs, maxDur),
                            totalDurationMs = info.durationMs,
                            maxClipDurationMs = maxDur
                        )
                        state.copy(
                            isLoadingAudio = false,
                            audioError = null,
                            audio = StudioAudioSelection.Ready(
                                info = info,
                                trimStartMs = startMs,
                                trimEndMs = endMs,
                                isFromMicrophone = false
                            )
                        )
                    }
                }
            }
            is StickerResult.Failure -> {
                // Silent videos without an audio track are valid visuals; keep audio empty without error
                _uiState.update { it.copy(isLoadingAudio = false) }
            }
        }
    }

    fun onClearVisual() {
        _uiState.update {
            it.copy(
                visual = StudioVisualSelection.None,
                exportState = StudioExportState.Idle,
                packSaveState = StudioPackSaveState.Idle
            )
        }
    }

    fun onSelectBackground(background: StudioCanvasBackground) {
        _uiState.update {
            it.copy(
                canvasBackground = background,
                exportState = StudioExportState.Idle,
                packSaveState = StudioPackSaveState.Idle
            )
        }
    }

    fun onSelectLoopMode(mode: StudioLoopMode) {
        _uiState.update {
            it.copy(
                loopMode = mode,
                exportState = StudioExportState.Idle,
                packSaveState = StudioPackSaveState.Idle
            )
        }
    }

    fun onSelectScaleMode(mode: StudioScaleMode) {
        _uiState.update {
            it.copy(
                scaleMode = mode,
                exportState = StudioExportState.Idle,
                packSaveState = StudioPackSaveState.Idle
            )
        }
    }

    fun onImportAudioUri(uri: Uri) {
        importAudioFromUri(uri, isFromMicrophone = false)
    }

    private fun importAudioFromUri(uri: Uri, isFromMicrophone: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingAudio = true,
                    audioError = null,
                    isAudioPreviewPlaying = false,
                    exportState = StudioExportState.Idle,
                    packSaveState = StudioPackSaveState.Idle
                )
            }
            when (val result = audioInspector.inspect(uri)) {
                is StickerResult.Success -> {
                    val info = result.data
                    _uiState.update { state ->
                        val maxDur = state.maxClipDurationMs
                        val (startMs, endMs) = SoundStickerSpecs.clampTrimRange(
                            startMs = 0L,
                            endMs = minOf(info.durationMs, maxDur),
                            totalDurationMs = info.durationMs,
                            maxClipDurationMs = maxDur
                        )
                        state.copy(
                            isLoadingAudio = false,
                            audioError = null,
                            audio = StudioAudioSelection.Ready(
                                info = info,
                                trimStartMs = startMs,
                                trimEndMs = endMs,
                                isFromMicrophone = isFromMicrophone
                            )
                        )
                    }
                }
                is StickerResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isLoadingAudio = false,
                            audioError = UiText.StringResource(R.string.studio_error_audio_read)
                        )
                    }
                }
            }
        }
    }

    fun onStartVoiceRecording() {
        _uiState.update {
            it.copy(
                isAudioPreviewPlaying = false,
                audioError = null,
                exportState = StudioExportState.Idle,
                packSaveState = StudioPackSaveState.Idle
            )
        }
        autoStoppedHandledFile = null
        voiceRecorder.startRecording(maxDurationMs = _uiState.value.maxClipDurationMs)
    }

    fun onStopVoiceRecording() {
        val file = voiceRecorder.stopRecording()
        if (file != null) {
            autoStoppedHandledFile = file
            importAudioFromUri(Uri.fromFile(file), isFromMicrophone = true)
        }
    }

    fun onCancelVoiceRecording() {
        voiceRecorder.cancelRecording()
    }

    fun onTrimRangeChanged(startMs: Long, endMs: Long) {
        _uiState.update { state ->
            val ready = state.audio as? StudioAudioSelection.Ready ?: return@update state
            val (clampedStart, clampedEnd) = SoundStickerSpecs.clampTrimRange(
                startMs = startMs,
                endMs = endMs,
                totalDurationMs = ready.info.durationMs,
                maxClipDurationMs = state.maxClipDurationMs
            )
            state.copy(
                audio = ready.copy(trimStartMs = clampedStart, trimEndMs = clampedEnd),
                exportState = StudioExportState.Idle,
                packSaveState = StudioPackSaveState.Idle
            )
        }
    }

    fun onClearAudio() {
        _uiState.update {
            it.copy(
                audio = StudioAudioSelection.None,
                isAudioPreviewPlaying = false,
                audioError = null,
                exportState = StudioExportState.Idle,
                packSaveState = StudioPackSaveState.Idle
            )
        }
    }

    fun onSetAudioPreviewPlaying(playing: Boolean) {
        _uiState.update { it.copy(isAudioPreviewPlaying = playing) }
    }

    fun onDismissAudioError() {
        _uiState.update { it.copy(audioError = null) }
    }

    fun onOpenEmotePicker() {
        _uiState.update { it.copy(isEmotePickerOpen = true) }
        if (_uiState.value.emotePickerResults.isEmpty()) {
            loadPickerEmotes(_uiState.value.emoteSearchQuery)
        }
    }

    fun onDismissEmotePicker() {
        _uiState.update { it.copy(isEmotePickerOpen = false) }
    }

    fun onEmoteSearchQueryChanged(query: String) {
        _uiState.update { it.copy(emoteSearchQuery = query) }
        emoteSearchJob?.cancel()
        emoteSearchJob = viewModelScope.launch {
            delay(350L)
            loadPickerEmotes(query)
        }
    }

    private fun loadPickerEmotes(query: String) {
        emoteSearchJob?.cancel()
        emoteSearchJob = viewModelScope.launch {
            _uiState.update { it.copy(isSearchingEmotes = true) }
            val trimmed = query.trim()

            if (aggregatedRepository != null) {
                var latestList: List<SevenTvEmote> = emptyList()
                val flow = aggregatedRepository.searchAllProvidersProgressive(query = trimmed, page = 1, limit = 40)
                flow.collect { result ->
                    if (result is StickerResult.Success) {
                        val mapped = result.data.values.flatten().map { it.toSevenTvEmote() }
                            .distinctBy { it.provider to it.id }
                        if (mapped.isNotEmpty()) {
                            latestList = mapped
                            _uiState.update {
                                it.copy(
                                    emotePickerResults = latestList,
                                    isSearchingEmotes = false
                                )
                            }
                        }
                    }
                }
                _uiState.update { it.copy(isSearchingEmotes = false) }
            } else {
                val res = sevenTvRepository.searchEmotes(query = trimmed, page = 1, limit = 40)
                when (res) {
                    is StickerResult.Success -> {
                        _uiState.update {
                            it.copy(
                                emotePickerResults = res.data,
                                isSearchingEmotes = false
                            )
                        }
                    }
                    is StickerResult.Failure -> {
                        _uiState.update { it.copy(isSearchingEmotes = false) }
                    }
                }
            }
        }
    }

    fun onGenerateSoundSticker() {
        val state = _uiState.value
        val visual = state.visual
        val audio = state.audio as? StudioAudioSelection.Ready ?: return
        if (visual is StudioVisualSelection.None || state.exportState is StudioExportState.Processing) return

        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAudioPreviewPlaying = false,
                    exportState = StudioExportState.Processing(
                        0.02f,
                        UiText.StringResource(R.string.studio_progress_downloading)
                    )
                )
            }

            try {
                val videoUri = (visual as? StudioVisualSelection.GalleryVisual)?.takeIf { it.isVideo }?.uri
                val visualBytes = if (videoUri != null) {
                    ByteArray(0)
                } else {
                    withContext(ioDispatcher) {
                        loadVisualBytes(visual)
                    } ?: ByteArray(0)
                }
                if (videoUri == null && visualBytes.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            exportState = StudioExportState.Error(
                                UiText.StringResource(R.string.studio_error_load_visual)
                            )
                        )
                    }
                    return@launch
                }

                val result = soundStickerExporter.exportMp4(
                    visualBytes = visualBytes,
                    audioUri = audio.info.uri,
                    trimStartMs = audio.trimStartMs,
                    trimEndMs = audio.trimEndMs,
                    background = state.canvasBackground,
                    loopMode = state.loopMode,
                    scaleMode = state.scaleMode,
                    videoUri = videoUri,
                    onProgress = { progress, msg ->
                        _uiState.update {
                            it.copy(
                                exportState = StudioExportState.Processing(
                                    progress,
                                    UiText.DynamicString(msg)
                                )
                            )
                        }
                    }
                )

                when (result) {
                    is StickerResult.Success -> {
                        _uiState.update {
                            it.copy(exportState = StudioExportState.Success(result.data))
                        }
                    }
                    is StickerResult.Failure -> {
                        val msg: UiText = when (val err = result.error) {
                            is StickerError.NativeEncodingFailed -> UiText.DynamicString(err.details)
                            is StickerError.CorruptedSourceData -> UiText.StringResource(R.string.studio_error_corrupted)
                            else -> UiText.StringResource(R.string.studio_error_export_generic)
                        }
                        _uiState.update {
                            it.copy(exportState = StudioExportState.Error(msg))
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    val detail = e.message ?: "unknown"
                    it.copy(
                        exportState = StudioExportState.Error(
                            UiText.StringResource(R.string.studio_error_unexpected, detail)
                        )
                    )
                }
            }
        }
    }

    fun onResetExportState() {
        _uiState.update { it.copy(exportState = StudioExportState.Idle) }
    }

    fun onOpenPackPicker() {
        _uiState.update { it.copy(isPackPickerOpen = true) }
    }

    fun onDismissPackPicker() {
        _uiState.update { it.copy(isPackPickerOpen = false) }
    }

    fun onResetPackSaveState() {
        _uiState.update { it.copy(packSaveState = StudioPackSaveState.Idle) }
    }

    fun onAddSoundStickerToPack(targetPack: StickerPack, customName: String? = null) {
        val repo = stickerPackRepository ?: run {
            _uiState.update {
                it.copy(
                    isPackPickerOpen = false,
                    packSaveState = StudioPackSaveState.Error(UiText.StringResource(R.string.studio_pack_error_no_repo))
                )
            }
            return
        }
        val state = _uiState.value
        val visual = state.visual
        val audio = state.audio as? StudioAudioSelection.Ready ?: return
        if (visual is StudioVisualSelection.None ||
            state.packSaveState is StudioPackSaveState.Saving ||
            !StudioPackCompatibility.isCompatible(targetPack, state.isVisualAnimated)
        ) {
            return
        }

        packSaveJob?.cancel()
        packSaveJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isPackPickerOpen = false,
                    isAudioPreviewPlaying = false,
                    packSaveState = StudioPackSaveState.Saving(
                        0.15f,
                        UiText.StringResource(R.string.studio_pack_saving_visual)
                    )
                )
            }

            try {
                val videoUri = (visual as? StudioVisualSelection.GalleryVisual)?.takeIf { it.isVideo }?.uri
                val visualBytes = if (videoUri != null) {
                    ByteArray(0)
                } else {
                    withContext(ioDispatcher) { loadVisualBytes(visual) } ?: ByteArray(0)
                }
                if (videoUri == null && visualBytes.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            packSaveState = StudioPackSaveState.Error(
                                UiText.StringResource(R.string.studio_error_load_visual)
                            )
                        )
                    }
                    return@launch
                }

                val webpBytes = when (
                    val webpResult = soundStickerExporter.preparePackVisualWebp(
                        visualBytes = visualBytes,
                        videoUri = videoUri,
                        trimStartMs = audio.trimStartMs,
                        trimEndMs = audio.trimEndMs,
                        isVisualAnimated = state.isVisualAnimated,
                        targetAnimated = targetPack.isAnimated,
                        scaleMode = state.scaleMode
                    )
                ) {
                    is StickerResult.Success -> webpResult.data
                    is StickerResult.Failure -> {
                        _uiState.update {
                            it.copy(packSaveState = StudioPackSaveState.Error(mapStickerError(webpResult.error)))
                        }
                        return@launch
                    }
                }

                _uiState.update {
                    it.copy(
                        packSaveState = StudioPackSaveState.Saving(
                            0.55f,
                            UiText.StringResource(R.string.studio_pack_saving_audio)
                        )
                    )
                }

                val soundBytes = when (
                    val soundResult = soundStickerExporter.exportPackM4aSound(
                        audioUri = audio.info.uri,
                        trimStartMs = audio.trimStartMs,
                        trimEndMs = audio.trimEndMs
                    )
                ) {
                    is StickerResult.Success -> soundResult.data
                    is StickerResult.Failure -> {
                        _uiState.update {
                            it.copy(packSaveState = StudioPackSaveState.Error(mapStickerError(soundResult.error)))
                        }
                        return@launch
                    }
                }

                _uiState.update {
                    it.copy(
                        packSaveState = StudioPackSaveState.Saving(
                            0.85f,
                            UiText.StringResource(R.string.studio_pack_saving_db)
                        )
                    )
                }

                val resolvedName = customName?.trim()?.takeIf { it.isNotBlank() }
                    ?: state.visualDisplayName
                    ?: "Sound Sticker"
                val emoteId = when (visual) {
                    is StudioVisualSelection.EmoteVisual -> visual.emote.id
                    else -> "studio_${System.currentTimeMillis()}"
                }
                val provider = when (visual) {
                    is StudioVisualSelection.EmoteVisual -> visual.emote.provider
                    else -> EmoteProvider.SEVENTV
                }
                val emojis = EmoteEmojiMapper.mapEmoteNameToEmojis(resolvedName)

                when (
                    val addResult = repo.addCustomStickerToPack(
                        packIdentifier = targetPack.identifier,
                        emoteId = emoteId,
                        emoteName = resolvedName,
                        webpBytes = webpBytes,
                        soundBytes = soundBytes,
                        soundExtension = "m4a",
                        emojis = emojis,
                        provider = provider
                    )
                ) {
                    is StickerResult.Success -> {
                        val refreshedPack = (repo.getPack(targetPack.identifier) as? StickerResult.Success)?.data ?: targetPack
                        _uiState.update {
                            it.copy(packSaveState = StudioPackSaveState.Success(refreshedPack))
                        }
                    }
                    is StickerResult.Failure -> {
                        _uiState.update {
                            it.copy(packSaveState = StudioPackSaveState.Error(mapStickerError(addResult.error)))
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val detail = e.message ?: "unknown"
                _uiState.update {
                    it.copy(
                        packSaveState = StudioPackSaveState.Error(
                            UiText.StringResource(R.string.studio_error_unexpected, detail)
                        )
                    )
                }
            }
        }
    }

    fun markPackSynced(packIdentifier: String) {
        val repo = stickerPackRepository ?: return
        viewModelScope.launch {
            repo.markPackSynced(packIdentifier)
        }
    }

    private fun mapStickerError(error: StickerError): UiText {
        return when (error) {
            is StickerError.NativeEncodingFailed -> UiText.DynamicString(error.details)
            is StickerError.UnsupportedFormat -> UiText.DynamicString(error.mimeType)
            is StickerError.CorruptedSourceData -> UiText.StringResource(R.string.studio_error_corrupted)
            is StickerError.ExceedsPackLimit -> UiText.StringResource(R.string.packs_error_max_30)
            else -> UiText.StringResource(R.string.studio_error_export_generic)
        }
    }

    private fun reclampAudioToVisual(state: StudioUiState): StudioUiState {
        val ready = state.audio as? StudioAudioSelection.Ready ?: return state
        val (clampedStart, clampedEnd) = SoundStickerSpecs.clampTrimRange(
            startMs = ready.trimStartMs,
            endMs = ready.trimEndMs,
            totalDurationMs = ready.info.durationMs,
            maxClipDurationMs = state.maxClipDurationMs
        )
        return state.copy(
            audio = ready.copy(trimStartMs = clampedStart, trimEndMs = clampedEnd)
        )
    }

    private suspend fun loadVisualBytes(visual: StudioVisualSelection): ByteArray? {
        return when (visual) {
            is StudioVisualSelection.None -> null
            is StudioVisualSelection.EmoteVisual -> {
                val emote = visual.emote
                val res = if (emote.provider != EmoteProvider.SEVENTV && emoteDownloader != null) {
                    emoteDownloader.downloadEmote(emote.toUnifiedEmote())
                } else {
                    sevenTvRepository.downloadEmote(emote)
                }
                (res as? StickerResult.Success)?.data?.bytes
            }
            is StudioVisualSelection.GalleryVisual -> {
                appContext.contentResolver.openInputStream(visual.uri)?.use { it.readBytes() }
            }
            is StudioVisualSelection.LocalFileVisual -> {
                val candidate = File(visual.filePath)
                val file = if (candidate.isAbsolute && candidate.exists()) candidate else File(appContext.filesDir, visual.filePath)
                if (file.exists()) file.readBytes() else null
            }
        }
    }

    private fun resolveVisualMetadata(uri: Uri): ResolvedGalleryMetadata {
        val name = try {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        } catch (_: Exception) {
            null
        } ?: (uri.lastPathSegment ?: "File")

        val mime = appContext.contentResolver.getType(uri) ?: ""
        val isVideo = isVideoSource(uri = uri, mime = mime, displayName = name)
        if (isVideo) {
            return ResolvedGalleryMetadata(
                displayName = name,
                isAnimated = true,
                isVideo = true
            )
        }

        val isGifOrWebpAnim = mime.equals("image/gif", ignoreCase = true) ||
            name.endsWith(".gif", ignoreCase = true) ||
            detectAnimatedBytes(uri)
        return ResolvedGalleryMetadata(
            displayName = name,
            isAnimated = isGifOrWebpAnim,
            isVideo = false
        )
    }

    private fun isVideoSource(uri: Uri, mime: String, displayName: String): Boolean {
        if (mime.startsWith("video/", ignoreCase = true)) {
            return true
        }
        val lowerName = displayName.lowercase()
        val lowerPath = uri.lastPathSegment?.lowercase() ?: ""
        val videoExtensions = listOf(".mp4", ".webm", ".mkv", ".mov", ".m4v", ".3gp")
        if (videoExtensions.any { lowerName.endsWith(it) || lowerPath.endsWith(it) }) {
            return true
        }
        if (mime.startsWith("image/", ignoreCase = true)) {
            return false
        }
        return detectVideoContainerBytes(uri)
    }

    private fun detectVideoContainerBytes(uri: Uri): Boolean {
        return try {
            val head = ByteArray(16)
            val read = appContext.contentResolver.openInputStream(uri)?.use { it.read(head) } ?: 0
            if (read < 8) return false
            // ISO BMFF / MP4 / MOV: ....ftyp
            val isIsoBmff = head[4] == 'f'.code.toByte() &&
                head[5] == 't'.code.toByte() &&
                head[6] == 'y'.code.toByte() &&
                head[7] == 'p'.code.toByte()
            // EBML / WebM / Matroska: 0x1A 0x45 0xDF 0xA3
            val isEbml = head[0] == 0x1A.toByte() &&
                head[1] == 0x45.toByte() &&
                head[2] == 0xDF.toByte() &&
                head[3] == 0xA3.toByte()
            isIsoBmff || isEbml
        } catch (_: Exception) {
            false
        }
    }

    private fun detectAnimatedBytes(uri: Uri): Boolean {
        return try {
            val head = ByteArray(128)
            val read = appContext.contentResolver.openInputStream(uri)?.use { it.read(head) } ?: 0
            if (read < 12) return false
            // GIF87a / GIF89a
            if (head[0] == 'G'.code.toByte() && head[1] == 'I'.code.toByte() && head[2] == 'F'.code.toByte()) {
                return true
            }
            // WebP VP8X ANIM chunk signature check ("ANIM")
            if (head[0] == 'R'.code.toByte() && head[1] == 'I'.code.toByte() && head[2] == 'F'.code.toByte() && head[3] == 'F'.code.toByte()) {
                for (i in 12 until (read - 4)) {
                    if (head[i] == 'A'.code.toByte() &&
                        head[i + 1] == 'N'.code.toByte() &&
                        head[i + 2] == 'I'.code.toByte() &&
                        head[i + 3] == 'M'.code.toByte()
                    ) {
                        return true
                    }
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceRecorder.cancelRecording()
    }

    class Factory(
        private val context: Context,
        private val sevenTvRepository: SevenTvRepository,
        private val aggregatedRepository: AggregatedEmoteCatalogRepository? = null,
        private val emoteDownloader: EmoteDownloader? = null,
        private val audioInspector: AudioInspector,
        private val voiceRecorder: VoiceRecorderController,
        private val soundStickerExporter: SoundStickerExporter,
        private val stickerPackRepository: StickerPackRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StudioViewModel(
                context = context.applicationContext,
                sevenTvRepository = sevenTvRepository,
                aggregatedRepository = aggregatedRepository,
                emoteDownloader = emoteDownloader,
                audioInspector = audioInspector,
                voiceRecorder = voiceRecorder,
                soundStickerExporter = soundStickerExporter,
                stickerPackRepository = stickerPackRepository
            ) as T
        }
    }
}
