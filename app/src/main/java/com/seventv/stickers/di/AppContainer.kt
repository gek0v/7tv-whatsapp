package com.seventv.stickers.di

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.seventv.stickers.BuildConfig
import com.seventv.stickers.core.media.DefaultStickerMediaPipeline
import com.seventv.stickers.core.media.sound.AndroidAudioInspector
import com.seventv.stickers.core.media.sound.AndroidVoiceRecorderManager
import com.seventv.stickers.core.media.sound.AudioInspector
import com.seventv.stickers.core.media.sound.DefaultSoundStickerExporter
import com.seventv.stickers.core.media.sound.SoundStickerExporter
import com.seventv.stickers.core.media.sound.VoiceRecorderController
import com.seventv.stickers.ui.studio.StudioVisualSelection
import kotlinx.coroutines.flow.MutableStateFlow
import com.seventv.stickers.core.network.api.SevenTvNetworkFactory
import com.seventv.stickers.core.network.downloader.DefaultEmoteDownloader
import com.seventv.stickers.core.network.downloader.EmoteDownloader
import com.seventv.stickers.core.updater.AppUpdateChecker
import com.seventv.stickers.core.updater.AppUpdateManager
import com.seventv.stickers.core.updater.DataStoreUpdatePreferencesRepository
import com.seventv.stickers.core.updater.GitHubReleaseService
import com.seventv.stickers.core.updater.OkHttpChecksumAssetFetcher
import com.seventv.stickers.data.local.AppDatabase
import com.seventv.stickers.data.local.storage.DefaultStickerStorageManager
import com.seventv.stickers.data.local.storage.StickerStorageManager
import com.seventv.stickers.data.repository.AggregatedEmoteCatalogRepository
import com.seventv.stickers.data.repository.BttvProviderRepository
import com.seventv.stickers.data.repository.DefaultAggregatedEmoteCatalogRepository
import com.seventv.stickers.data.repository.DefaultSevenTvRepository
import com.seventv.stickers.data.repository.DefaultStickerPackRepository
import com.seventv.stickers.data.repository.FfzProviderRepository
import com.seventv.stickers.data.repository.SevenTvProviderRepository
import com.seventv.stickers.data.repository.SevenTvRepository
import com.seventv.stickers.data.repository.StickerPackRepository
import com.seventv.stickers.data.repository.TwitchIdResolver
import com.seventv.stickers.data.repository.TwitchProviderRepository
import java.io.File

interface AppContainer {
    val sevenTvRepository: SevenTvRepository
    val aggregatedEmoteCatalogRepository: AggregatedEmoteCatalogRepository
    val stickerPackRepository: StickerPackRepository
    val storageManager: StickerStorageManager
    val database: AppDatabase
    val packImportManager: com.seventv.stickers.core.domain.manager.PackImportManager
    val stickerShareManager: com.seventv.stickers.core.domain.manager.StickerShareManager
    val appUpdateManager: AppUpdateManager
    val emoteDownloader: EmoteDownloader
    val audioInspector: AudioInspector
    val voiceRecorderManager: VoiceRecorderController
    val soundStickerExporter: SoundStickerExporter
    val pendingStudioVisual: MutableStateFlow<StudioVisualSelection?>
}

class DefaultAppContainer(private val context: Context) : AppContainer {

    override val database: AppDatabase by lazy {
        AppDatabase.getInstance(context)
    }

    override val storageManager: StickerStorageManager by lazy {
        DefaultStickerStorageManager(context.filesDir)
    }

    private val okHttpClient by lazy {
        SevenTvNetworkFactory.createOkHttpClient(File(context.cacheDir, "http_cache"))
    }

    private val sevenTvApi by lazy {
        SevenTvNetworkFactory.createApi(okHttpClient = okHttpClient)
    }

    private val bttvApi by lazy {
        SevenTvNetworkFactory.createBttvApi(okHttpClient = okHttpClient)
    }

    private val ffzApi by lazy {
        SevenTvNetworkFactory.createFfzApi(okHttpClient = okHttpClient)
    }

    private val twitchEmotesApi by lazy {
        SevenTvNetworkFactory.createTwitchEmotesApi(okHttpClient = okHttpClient)
    }

    override val emoteDownloader: EmoteDownloader by lazy {
        DefaultEmoteDownloader(File(context.cacheDir, "7tv_emotes_cache"), okHttpClient = okHttpClient)
    }

    override val audioInspector: AudioInspector by lazy {
        AndroidAudioInspector(context)
    }

    override val voiceRecorderManager: VoiceRecorderController by lazy {
        AndroidVoiceRecorderManager(context)
    }

    private val mediaPipeline by lazy {
        DefaultStickerMediaPipeline()
    }

    override val soundStickerExporter: SoundStickerExporter by lazy {
        DefaultSoundStickerExporter(
            context = context,
            mediaPipeline = mediaPipeline
        )
    }

    override val pendingStudioVisual: MutableStateFlow<StudioVisualSelection?> = MutableStateFlow(null)

    override val sevenTvRepository: SevenTvRepository by lazy {
        DefaultSevenTvRepository(sevenTvApi, emoteDownloader)
    }

    private val twitchIdResolver by lazy {
        TwitchIdResolver(
            sevenTvApi = sevenTvApi,
            ffzApi = ffzApi,
            twitchApi = twitchEmotesApi
        )
    }

    override val aggregatedEmoteCatalogRepository: AggregatedEmoteCatalogRepository by lazy {
        val providers = listOf(
            SevenTvProviderRepository(sevenTvRepository),
            BttvProviderRepository(
                bttvApi = bttvApi,
                downloader = emoteDownloader,
                twitchIdResolver = { query -> twitchIdResolver.resolve(query) }
            ),
            FfzProviderRepository(
                ffzApi = ffzApi,
                downloader = emoteDownloader
            ),
            TwitchProviderRepository(
                twitchApi = twitchEmotesApi,
                downloader = emoteDownloader
            )
        )
        DefaultAggregatedEmoteCatalogRepository(
            providers = providers,
            sevenTvRepository = sevenTvRepository,
            downloader = emoteDownloader
        )
    }

    private val emoteStickerBridge by lazy {
        com.seventv.stickers.data.repository.EmoteStickerBridge(
            repository = sevenTvRepository,
            mediaPipeline = mediaPipeline,
            emoteDownloader = emoteDownloader
        )
    }

    override val stickerPackRepository: StickerPackRepository by lazy {
        DefaultStickerPackRepository(
            database = database,
            storageManager = storageManager,
            mediaPipeline = mediaPipeline,
            sevenTvRepository = sevenTvRepository,
            context = context,
            emoteDownloader = emoteDownloader
        )
    }

    override val packImportManager: com.seventv.stickers.core.domain.manager.PackImportManager by lazy {
        com.seventv.stickers.core.domain.manager.PackImportManager(stickerPackRepository)
    }

    override val stickerShareManager: com.seventv.stickers.core.domain.manager.StickerShareManager by lazy {
        com.seventv.stickers.core.domain.manager.StickerShareManager(
            context = context,
            emoteStickerBridge = emoteStickerBridge,
            sevenTvRepository = sevenTvRepository
        )
    }

    private val gitHubReleaseService by lazy {
        GitHubReleaseService.create()
    }

    private val updatePreferences by lazy {
        DataStoreUpdatePreferencesRepository(context)
    }

    private val checksumAssetFetcher by lazy {
        OkHttpChecksumAssetFetcher(GitHubReleaseService.createOkHttpClient())
    }

    private fun resolveInstalledVersionName(): String {
        return runCatching {
            val packageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            packageInfo.versionName?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: BuildConfig.VERSION_NAME
    }

    private val appUpdateChecker by lazy {
        AppUpdateChecker(
            releaseService = gitHubReleaseService,
            preferences = updatePreferences,
            checksumAssetFetcher = checksumAssetFetcher,
            currentVersionProvider = ::resolveInstalledVersionName
        )
    }

    override val appUpdateManager: AppUpdateManager by lazy {
        AppUpdateManager(
            context = context,
            checker = appUpdateChecker,
            preferences = updatePreferences,
            currentVersionProvider = ::resolveInstalledVersionName
        )
    }
}