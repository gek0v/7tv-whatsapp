<p align="center">
  <img src="docs/assets/logo.png" alt="7TV Stickers Logo" width="144" />
</p>

<h1 align="center">7TV Stickers for WhatsApp</h1>

<p align="center">
  <b>Native Android app for turning 7TV, BTTV, FFZ, and Twitch emotes — plus custom audio/video creations — into WhatsApp-ready sticker packs and Sound Stickers.</b>
</p>

<p align="center">
  <b>English</b> | <a href="README.es.md">Español</a>
</p>

<p align="center">
  <a href="https://github.com/gek0v/7tv-whatsapp/releases/latest"><img src="https://img.shields.io/github/v/release/gek0v/7tv-whatsapp?style=for-the-badge&logo=github&label=Latest%20Release&color=FF6B6B" alt="Latest Release" /></a>
  <a href="https://github.com/gek0v/7tv-whatsapp/actions/workflows/android-ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/gek0v/7tv-whatsapp/android-ci.yml?branch=master&style=for-the-badge&logo=githubactions&logoColor=white&label=Android%20CI" alt="Android CI" /></a>
  <a href="https://developer.android.com/about/versions/oreo"><img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" /></a>
  <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-2.0.0-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.0.0" /></a>
  <a href="https://developer.android.com/jetpack/compose"><img src="https://img.shields.io/badge/Jetpack-Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-green?style=for-the-badge" alt="MIT License" /></a>
</p>

---

> [!IMPORTANT]
> **Download Installable APK:** Get the latest ready-to-install Android build from **[GitHub Releases (Latest)](https://github.com/gek0v/7tv-whatsapp/releases/latest)**.  
> Includes a built-in **In-App Updater** backed by GitHub Releases API + automatic **SHA-256** checksum verification.

---

## Key Capabilities

- **Multi-Provider Emote Explorer:** Browse and search emotes across **7TV**, **BetterTTV (BTTV)**, **FrankerFaceZ (FFZ)**, and **Twitch** with filters for trending, top, animated, static, provider, or direct emote URLs/IDs.
- **Channel Importer & Smart Pack Splitting:** Import full Twitch streamer emote sets across providers in one tap; sets exceeding WhatsApp's 30-sticker pack limit are automatically split into balanced 3–30 sticker packs.
- **Sticker Studio (Sound Stickers):** Create custom `512 × 512` H.264 + AAC-LC MP4 sound stickers directly on device:
  - Trim external audio files (`1–10 s` for static visuals, `1–5 s` for animated visuals) with automatic **8 ms linear PCM edge fade-in/out** to eliminate clicks and pops.
  - Record custom voiceovers straight from the microphone as **AAC (`.m4a`, `MIC`)** audio.
  - Use **MP4 / WebM video clips** as visual sources (with bounded frame extraction and optional audio-track reuse) alongside emotes or images.
  - Control framing (**Contain** vs **Crop**) and animation end behavior when audio is longer than the loop (**Loop** vs **Hold last frame**), synced 1:1 between live Compose preview and MP4 encoding.
- **WhatsApp Pack Manager & Chat Inspector:** Create, rename, reorder (drag & drop), update synced WhatsApp packs, inspect transparency on dark / light / WhatsApp chat wallpapers, attach up to **3 contextual emojis per sticker**, and export animated emotes as GIFs.
- **Native C++ (`libwebp`) Media Engine:** JNI/NDK pipeline enforces `512 × 512` sizing, `16 px` safe transparent padding, OOM/dimension bounds, duration normalization, and strict `< 100 KB` (static) / `< 500 KB` (animated) compression ceilings.
- **Localized UI & In-App Updates:** Ships in **English (default)** and **Spanish (`values-es`)**, with background APK download via WorkManager and SHA-256 integrity checks.

---

## Visual Pipeline Architecture

```mermaid
flowchart LR
    subgraph Sources ["Emote & Media Sources"]
        S1["7TV / BTTV / FFZ / Twitch APIs"]
        S2["Twitch Channels"]
        S3["Audio File / Mic AAC / MP4 & WebM"]
    end

    subgraph Engine ["Native & Hardware Media Engines"]
        E1["libwebp C++ JNI (WebP Encoder/Decoder)"]
        E2["SoundStickerMp4Muxer (MediaCodec H.264 + AAC)"]
    end

    subgraph Storage ["Persistence & Validation"]
        P1["Room DB & Drafts"]
        P2["StickerPackInspector (WhatsApp Limits)"]
    end

    subgraph Output ["WhatsApp & Share Targets"]
        O1["StickerContentProvider (512x512 WebP Packs)"]
        O2["Android Share Sheet (MP4 Sound Stickers / GIF)"]
    end

    S1 --> E1
    S2 --> E1
    E1 --> P1 --> P2 --> O1
    S1 --> E2
    S3 --> E2 --> O2
```

### Sticker Studio Audio/Video Muxing Flow

```mermaid
flowchart TD
    V["Visual Source: Static/Animated Emote, Image, or MP4/WebM Clip"] --> C["512x512 Canvas (Contain or Crop + 16 px Padding)"]
    A["Audio Source: Audio File, Mic Recording (AAC), or Video Track"] --> T["Range Trimmer (1-10 s Static / 1-5 s Animated)"]
    T --> F["PCM Decoder -> 8 ms Linear Edge Fade-In / Fade-Out"]
    C --> L["Loop Mode Sync: Loop vs Hold Last Frame"]
    L --> M["Hardware MediaCodec H.264 (24 FPS, 1.5 Mbps) + AAC-LC (44.1 kHz, 128 kbps)"]
    F --> M
    M --> OUT["MediaMuxer Output (.mp4 Ready for Sharing / WhatsApp)"]
```

---

## Technical Specifications

### WhatsApp Sticker Pack Requirements

| Parameter | Static Stickers | Animated Stickers | Tray Icon |
| :--- | :--- | :--- | :--- |
| **Format** | Static WebP (`.webp`) | Animated WebP (`.webp`) | Static WebP / PNG |
| **Dimensions** | Exact `512 × 512 px` | Exact `512 × 512 px` | Exact `96 × 96 px` |
| **Max File Size** | `< 100 KB` | `< 500 KB` | `< 50 KB` |
| **Safe Padding** | `16 px` transparent border | `16 px` transparent border | `1 px` transparent border |
| **Duration / FPS** | N/A | `≤ 3 s` / `≤ 30 FPS` | Static |
| **Pack Capacity** | `3–30` stickers | `3–30` stickers | `1` icon per pack |
| **Emoji Mapping** | Up to `3` emojis | Up to `3` emojis | N/A |

### Sticker Studio MP4 Output Specs

| Parameter | Value |
| :--- | :--- |
| **Video Codec & Canvas** | H.264 (`512 × 512 px`, `16 px` canvas padding, `24 FPS`, `1.5 Mbps`) |
| **Audio Codec & Fade** | AAC-LC (`44.1 kHz` stereo, `128 kbps`, `8 ms` edge fade-in/out) |
| **Clip Duration Bounds** | `1–10 s` (static visuals) / `1–5 s` (animated visuals) |
| **Scale & Loop Modes** | `CONTAIN` / `CROP` &nbsp;•&nbsp; `LOOP` / `HOLD_LAST_FRAME` |

---

## Install APK (End Users)

1. Open **[GitHub Releases (Latest)](https://github.com/gek0v/7tv-whatsapp/releases/latest)**.
2. Download `7tv-stickers-v1.5.2.apk` (or the latest attached `.apk`).
3. Verify the SHA-256 digest listed in the release notes if desired, open the APK on **Android 8.0+**, and allow installation from unknown sources when prompted.
4. Once installed, the app automatically checks for future releases and verifies downloads before launching the system package installer.

---

## Build & Verify Locally (Developers)

### Prerequisites

- **JDK 17**
- **Android SDK 34** (`minSdk 26`, `targetSdk 34`)
- **Android NDK & CMake 3.22.1** (compiles `app/src/main/cpp/` with `libwebp` for `arm64-v8a`, `armeabi-v7a`, `x86_64`)

### Commands

```bash
# Clone repository
git clone https://github.com/gek0v/7tv-whatsapp.git
cd 7tv-whatsapp

# Run full unit test suite (Debug & Release)
./gradlew test

# Run Android Lint verification
./gradlew lintDebug

# Build debug / release APKs
./gradlew assembleDebug
./gradlew assembleRelease
```

On Windows PowerShell:

```powershell
.\gradlew.bat test lintDebug assembleDebug assembleRelease --console=plain
```

Outputs are generated under `app/build/outputs/apk/debug/` and `app/build/outputs/apk/release/`.

---

## Project Architecture & Documentation

- **[ROADMAP.md](ROADMAP.md):** Milestone tracking (`Milestone 1–3`) and feature status.
- **[ARCHITECTURE.md](ARCHITECTURE.md):** Clean Architecture + MVI/MVVM breakdown, Room schema, JNI/CMake media pipeline, and WhatsApp `StickerContentProvider` contract.
- **[FUNCIONALIDADES.md](FUNCIONALIDADES.md):** Feature specifications and WhatsApp sticker constraints (Spanish).
- **[DESIGN.md](DESIGN.md):** Vaporwave / Material 3 UI design system, palette, and user flows.
- **[CONTRIBUTING.md](CONTRIBUTING.md):** Code conventions, commit format, and contribution guidelines.
- **[README.es.md](README.es.md):** Documentación completa en español.

---

## License

Licensed under the **MIT License**. See [LICENSE](LICENSE) for details.

Copyright © 2026 **gek0v & contributors**.
