# Changelog

All notable changes to **7TV Stickers for WhatsApp** are documented in this file.

## [v1.5.2] - 2026-12-13

### Fixed & Improved
- **Explore Trending vs. Top Category Propagation:**
  - Propagated `category` (`TRENDING_DAY` / `TOP`) across `ExploreViewModel`, `AggregatedEmoteCatalogRepository`, `DefaultAggregatedEmoteCatalogRepository` (with category-aware `SearchCacheKey`), and `EmoteProviderRepository` implementations so **Trending** and **Top** return distinct results and caches.
  - Updated `SevenTvProviderRepository` to forward the requested category instead of hardcoding `TRENDING_DAY`, and wired `BttvApi` / `BttvProviderRepository` to query `3/emotes/shared/top` for `TOP` vs. `3/emotes/shared/trending` for `TRENDING_DAY`.
- **Compact Explore Filter Bar:**
  - Replaced three tall Material 3 `FilterChip` rows with two sleek `CompactFilterPill` rows (`32 dp` height), combining category + type filters on row 1 and keeping provider pills on row 2 without layout jumps during loading.

## [v1.5.1] - 2026-12-13

### Changed
- **App Logo & Adaptive Launcher Icons Refresh:**
  - Updated the app emblem (`docs/assets/logo.png`, `ic_seventv_logo.png`) to the unified green-to-cyan WhatsApp speech-bubble gradient framing the **7TV** lockup.
  - Regenerated all launcher mipmap assets (`mdpi`–`xxxhdpi`, including square, round, and adaptive foreground icons) and aligned `ic_launcher_background` (`#0E1319`) for seamless adaptive icon masking.

## [v1.5.0] - 2026-12-13

### Added
- **Sticker Studio (Sound Stickers):**
  - Native `MediaCodec` H.264 (`512 × 512`, `24 FPS`, `1.5 Mbps`, `16 px` canvas padding) + `MediaMuxer` (`44.1 kHz` stereo, `128 kbps` AAC-LC) MP4 generator (`SoundStickerMp4Muxer`, `SoundStickerSpecs`).
  - Interactive audio range trimmer (`1–10 s` static visuals / `1–5 s` animated visuals) with waveform preview (`AudioInspector`) and **8 ms linear PCM edge fade-in/fade-out** to remove boundary clicks/pops.
  - Direct microphone voiceover recording in AAC (`VoiceRecorderManager`, `VOICE_RECOGNITION`).
  - MP4 / WebM video visual sources via `ImageAndVideo` picker with OOM-bounded frame extraction (`VideoFrameExtractor`) and optional video audio-track reuse.
  - **Contain vs. Crop** scale framing (`StudioScaleMode`) and **Loop vs. Hold last frame** loop behavior (`StudioLoopMode`) synced between Compose preview and MP4 encoding.
- **Full Localization (English Default + Spanish):**
  - English-default string resources (`app/src/main/res/values/strings.xml`) paired with complete Spanish translations (`app/src/main/res/values-es/strings.xml`) via `UiText` mappers across Compose UI, ViewModels, media pipeline, validators, and in-app updater.
- **Documentation & Showcase:**
  - English-first `README.md` with Mermaid architecture/muxing diagrams, download callouts, technical specs, and preserved Spanish docs at `README.es.md`, plus `ROADMAP.md`.

### Fixed & Hardened
- Resolved Android Lint `NewApi` issues (`AudioInspector` SDK < 28 sample-size fallback, `values-v27/themes.xml` navigation bar attribute), `ObsoleteSdkInt` (`ApkDownloadWorker`), and `StaticFieldLeak` (`StudioViewModel`).
- Made `DefaultEmoteDownloader` coroutine cancellation reactive (`call.cancel()` + `ensureActive()`) and stabilized `coroutineCancellationDeletesTempFile` unit test synchronization.

## [v1.4.0] - 2026-11-20

- Hardened `libwebp` C++ JNI media pipeline against `std::bad_alloc`, zero-size division, and OOM crashes; added frame duration normalization and cooperative RAII transcoding cancellation.
- Enforced `StickerContentProvider` path-traversal canonicalization, WhatsApp contract metadata columns, atomic tray icon selection, and strict `< 100 KB` / `< 500 KB` validation.
- Added Room `@Transaction` atomicity, orphan cache cleanup, HTTP 429 exponential backoff, gesture pointer cleanup, drag-and-drop viewport stabilization, and `SavedStateHandle` draft persistence.

> Earlier releases (`v1.0.0` – `v1.3.2`) are archived on [GitHub Releases](https://github.com/gek0v/7tv-whatsapp/releases).
