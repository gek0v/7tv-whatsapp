# 7TV Stickers for WhatsApp — Project Roadmap

This roadmap tracks the evolution of `7tv-whatsapp` as a global, high-polish native Android application for converting Twitch, Kick, BTTV, FFZ, and 7TV emotes — plus custom audio/video creations — into WhatsApp-compatible sticker packs and Sound Stickers.

---

## Milestone 1 — Sticker Studio Integration, Stabilization & i18n

**Goal:** Consolidate all parallel Sticker Studio capabilities into a rock-solid, CI-verified, multi-language release baseline ready for global users.

### 1.1 Worker Audit & Branch Consolidation
- [x] **Base Sticker Studio (`81cef66`):** Native `MediaCodec` + `MediaMuxer` 512×512 MP4 exporter, `AudioInspector` (waveform + metadata), `VoiceRecorderManager` (AAC mic recording), `StudioScreen` & `StudioViewModel`, bottom bar tab (`Studio`), and entry points from Peek & Pop / Fullscreen Viewer / Sticker Inspector.
- [x] **Worker 1 — 8 ms PCM Edge Fade (`feat/studio-audio-fade`, PR #27):** Linear fade-in/fade-out on trimmed audio boundaries to eliminate clicks/pops.
- [x] **Worker 2 — Video Visual Sources (`feat/studio-video-source`, PR #28):** `ImageAndVideo` gallery picker, `VideoFrameExtractor` via `MediaMetadataRetriever` (capped safely for OOM), and automatic audio extraction from selected MP4/WebM clips.
- [x] **Worker 3 — Scale Mode Contain vs Crop (`feat/studio-scale-mode`, PR #26):** `StudioScaleMode` (`CONTAIN` / `CROP`) synced between Compose preview and 512×512 MP4 canvas rendering.
- [x] **Worker 4 — Animation Loop Behavior (`feat/studio-loop-mode`, PR #25):** `StudioLoopMode` (`LOOP` / `HOLD_LAST_FRAME`) when audio duration exceeds animation duration.
- [x] **Post-merge hygiene & verification:** Cleaned local branches/worktrees (`feat/studio-*`, `feat/sound-sticker-studio`) and untracked root APK, fixed Android Lint errors (`NewApi` in `AudioInspector` & `themes.xml`) + `StaticFieldLeak` in `StudioViewModel`, and verified `testDebugUnitTest` (462/462), `lintDebug` (0 errors), and `assembleDebug`.

### 1.2 Full Localization (English Default + Spanish `values-es`)
- [x] Extract all hardcoded Spanish UI strings across Jetpack Compose screens (`AppNavigation`, `ExploreScreen`, `ChannelScreen`, `PacksScreen`, `PackDetailScreen`, `StudioScreen`, dialogs, and components) into `app/src/main/res/values/strings.xml` (English default).
- [x] Move ViewModel/error/status strings (`ExploreViewModel`, `ChannelViewModel`, `PacksViewModel`, `StudioViewModel`, `StudioScaleMode`, `StudioLoopMode`, `StudioCanvasBackground`, `SoundStickerMp4Muxer`, `StickerPackInspector`, `PackImportManager`, `StickerShareManager`, `DefaultStickerPackRepository`, updater) to Android string resources and `UiText` mappers without breaking JVM unit tests.
- [x] Provide complete Spanish translations in `app/src/main/res/values-es/strings.xml`.
- [x] Verify layout conciseness for English and Spanish labels across compact bottom navigation tabs, filter chips, and Studio controls.

---

## Milestone 2 — Release `v1.5.0` & Global English Showcase

**Goal:** Publish an installable `v1.5.0` APK and upgrade repository presentation to an English-first, visual showcase standard. *(Requires explicit user confirmation before creating tags or publishing a GitHub Release.)*

### 2.1 Release `v1.5.0` Preparation
- [ ] Bump `versionCode` (10) and `versionName` (`1.5.0`) in `app/build.gradle.kts`.
- [ ] Verify full unit tests, lint checks, and reproducible APK build (`assembleRelease`) + compute SHA-256 checksum for the in-app updater.
- [ ] Prepare English release notes covering Sticker Studio (audio trim + 8 ms fade, mic recording, MP4/WebM video visual sources, Contain/Crop framing, Loop/Hold final frame) and full EN/ES localization.
- [ ] Tag `v1.5.0` and publish GitHub Release with attached APK artifact upon final user approval.

### 2.2 English-First `README.md` & Visual Showcase
- [ ] Migrate `README.md` to **English-first** (retaining Spanish version at `README.es.md`).
- [ ] Capture fresh English screenshots / animated demos of:
  - Multi-provider Emote Explorer (7TV, BTTV, FFZ, Twitch)
  - Channel Emote Importer & Smart Pack Splitting
  - Sticker Studio (custom Sound Stickers + audio waveform trimmer)
  - WhatsApp Sticker Pack Inspector & Export flow
- [ ] Add prominent direct download badge/link to the latest GitHub Release APK and update `ARCHITECURE.md` / `FUNCIONALIDADES.md` cross-links.

---

## Milestone 3 — Continuous Quality & Ecosystem Evolution

- [ ] Maintain full compatibility with WhatsApp static/animated WebP limits (512×512, <100 KB static, <500 KB animated, ≤3000 ms, ≤30 FPS) and native Sound Sticker MP4 workflow across Android 8.0–15+.
- [ ] Expand automated regression coverage for multi-provider emote parsing, `MediaCodec`/`MediaMuxer` math, Room migrations, and native `libwebp` JNI memory bounds (zero OOM / `SIGABRT`).
- [ ] Deliver clean periodic releases verified by CI and SHA-256 in-app updater metadata.
