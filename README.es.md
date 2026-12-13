<p align="center">
  <img src="docs/assets/logo.png" alt="7TV Stickers Logo" width="144" />
</p>

<h1 align="center">7TV Stickers for WhatsApp</h1>

<p align="center">
  Lleva los mejores emotes de <b>7TV</b>, <b>BTTV</b>, <b>FFZ</b> y <b>Twitch</b> —además de creaciones propias con audio y vídeo— directamente a <b>WhatsApp</b> en Android de forma nativa.
</p>

<p align="center">
  <a href="README.md">English</a> | <b>Español</b>
</p>

<p align="center">
  <a href="https://github.com/gek0v/7tv-whatsapp/releases/latest"><img src="https://img.shields.io/github/v/release/gek0v/7tv-whatsapp?style=for-the-badge&logo=github&label=Última%20Release&color=FF6B6B" alt="Última Release" /></a>
  <a href="https://github.com/gek0v/7tv-whatsapp/actions/workflows/android-ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/gek0v/7tv-whatsapp/android-ci.yml?branch=master&style=for-the-badge&logo=githubactions&logoColor=white&label=Android%20CI" alt="Android CI" /></a>
  <a href="https://developer.android.com/about/versions/oreo"><img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%2B)-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0+" /></a>
  <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-2.0.0-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.0.0" /></a>
  <a href="https://developer.android.com/jetpack/compose"><img src="https://img.shields.io/badge/Jetpack-Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-green?style=for-the-badge" alt="MIT License" /></a>
</p>

---

> [!IMPORTANT]
> **Descarga del APK instalable:** Consigue la última compilación lista para Android en **[GitHub Releases (Latest)](https://github.com/gek0v/7tv-whatsapp/releases/latest)**.  
> Incluye **actualizador integrado (In-App Updater)** conectado a GitHub Releases con verificación automática **SHA-256**.

---

## 📖 Descripción

**7TV Stickers for WhatsApp** es una aplicación nativa para Android desarrollada en **Kotlin** y **Jetpack Compose** que conecta la cultura de emotes de streaming con WhatsApp.

Permite explorar catálogos globales multi-proveedor, importar colecciones completas de canales de Twitch, convertir emotes en packs compatibles con WhatsApp mediante **libwebp** nativo en C++ (JNI/NDK) y crear **Sound Stickers MP4** propios desde **Sticker Studio**.

---

## ✨ Características Principales

* 🔍 **Explorador Multi-Proveedor:** Busca y filtra emotes en **7TV**, **BetterTTV (BTTV)**, **FrankerFaceZ (FFZ)** y **Twitch** (tendencias, populares, animados, estáticos, por proveedor o por URL/ID directo).
* 📺 **Importación por Canal y División Inteligente:** Introduce cualquier canal de Twitch (7TV, BTTV, FFZ y Twitch) y divide colecciones grandes automáticamente en packs balanceados de 3 a 30 stickers.
* 🎙️ **Sticker Studio (Stickers con Sonido):** Exporta vídeos MP4 `512 × 512` (H.264 + AAC-LC) directamente en el dispositivo:
  * Recorte de audio (`1–10 s` en visuales estáticos, `1–5 s` en animados) con **fade-in/fade-out PCM lineal de 8 ms** para eliminar clics en los bordes.
  * Grabación directa desde micrófono en **AAC (`.m4a`, `MIC`)**.
  * Soporte para **vídeos MP4 / WebM** como fuente visual con extracción automática de su pista de audio.
  * Modos de encuadre (**Contain** / **Crop**) y bucle de animación (**Loop** / **Último frame**) sincronizados 1:1 entre previsualización y renderizado.
* 🎭 **Gestor de Packs e Inspector de Chat:** Previsualiza stickers sobre fondos oscuros, claros y tapiz de WhatsApp, reordena con drag & drop, asigna hasta **3 emojis contextuales** y comparte emotes animados como GIF.
* ⚡ **Motor Nativo C++ (`libwebp`):** Normaliza dimensiones (`512 × 512`), aplica margen seguro de `16 px` y respeta límites estrictos (`< 100 KB` estáticos, `< 500 KB` animados).
* 🌐 **Multi-idioma y Actualizador In-App:** Interfaz completa en **Inglés (por defecto)** y **Español (`values-es`)**, con descarga en segundo plano vía WorkManager y validación criptográfica SHA-256.

---

## 🏗️ Arquitectura Visual

```mermaid
flowchart LR
    Sources["7TV / BTTV / FFZ / Twitch + Audio / Mic / Vídeo"] --> WebP["libwebp C++ JNI (Stickers WebP)"]
    Sources --> Muxer["SoundStickerMp4Muxer (MediaCodec H.264 + AAC)"]
    WebP --> Room["Room DB + StickerPackInspector"] --> Provider["StickerContentProvider (WhatsApp)"]
    Muxer --> Share["Share Sheet (MP4 Sound Stickers)"]
```

### Flujo de Muxing de Audio/Vídeo en Sticker Studio

```mermaid
flowchart TD
    V["Fuente visual: Emote estático/animado, Imagen o Clip MP4/WebM"] --> C["Lienzo 512x512 (Contain o Crop + Padding 16 px)"]
    A["Fuente de audio: Archivo de audio, Micrófono (AAC) o Pista de vídeo"] --> T["Recorte de rango (1-10 s estático / 1-5 s animado)"]
    T --> F["Decodificador PCM -> Fade-In / Fade-Out lineal de 8 ms"]
    C --> L["Sincronía de bucle: Loop vs Último frame"]
    L --> M["Hardware MediaCodec H.264 (24 FPS, 1.5 Mbps) + AAC-LC (44.1 kHz, 128 kbps)"]
    F --> M
    M --> OUT["Salida MediaMuxer (.mp4 listo para compartir / WhatsApp)"]
```

---

## ⚙️ Especificaciones Técnicas

| Parámetro | Stickers Estáticos | Stickers Animados | Icono de Bandeja |
| :--- | :--- | :--- | :--- |
| **Formato** | WebP estático (`.webp`) | WebP animado (`.webp`) | WebP / PNG estático |
| **Dimensiones** | `512 × 512 px` | `512 × 512 px` | `96 × 96 px` |
| **Tamaño máximo** | `< 100 KB` | `< 500 KB` | `< 50 KB` |
| **Margen de seguridad** | `16 px` transparente | `16 px` transparente | `1 px` transparente |
| **Duración / FPS** | N/A | `≤ 3 s` / `≤ 30 fps` | Estático |
| **Capacidad del pack** | `3–30` stickers | `3–30` stickers | `1` icono por pack |
| **Mapeo de emojis** | Hasta `3` emojis | Hasta `3` emojis | N/A |

* **Sticker Studio MP4:** H.264 `512 × 512` (`16 px` padding, `24 FPS`, `1.5 Mbps`) + AAC-LC (`44.1 kHz` estéreo, `128 kbps`, fade PCM `8 ms`).

---

## 📥 Descarga e Instalación

1. Entra en **[GitHub Releases (Última versión)](https://github.com/gek0v/7tv-whatsapp/releases/latest)**.
2. Descarga `7tv-stickers-v1.5.2.apk` (o el `.apk` más reciente adjunto).
3. Verifica opcionalmente el resumen SHA-256 de las notas de la release, ábrelo en tu dispositivo **Android 8.0 o superior** y habilita la instalación desde orígenes desconocidos si el sistema lo pide.

---

## 💻 Compilación Local

### Requisitos

* **JDK 17**
* **Android SDK 34** (`minSdk 26`, `targetSdk 34`)
* **Android NDK y CMake 3.22.1** (`libwebp` para `arm64-v8a`, `armeabi-v7a`, `x86_64`)

### Comandos

```bash
git clone https://github.com/gek0v/7tv-whatsapp.git
cd 7tv-whatsapp

./gradlew test
./gradlew lintDebug
./gradlew assembleDebug
./gradlew assembleRelease
```

En Windows PowerShell:

```powershell
.\gradlew.bat test lintDebug assembleDebug assembleRelease --console=plain
```

---

## 📚 Documentación Relacionada

* 🇺🇸 [**README.md**](README.md): English-first documentation.
* 🗺️ [**ROADMAP.md**](ROADMAP.md): Hoja de ruta por milestones y evolución continua.
* 📐 [**ARCHITECTURE.md**](ARCHITECTURE.md): Arquitectura detallada, esquema Room y pipeline JNI/IPC.
* ✨ [**FUNCIONALIDADES.md**](FUNCIONALIDADES.md): Especificación funcional de stickers y WhatsApp.
* 🎨 [**DESIGN.md**](DESIGN.md): Guía de diseño visual Material 3 / Vaporwave.
* 🤝 [**CONTRIBUTING.md**](CONTRIBUTING.md): Convenciones de código y colaboración.

---

## 📄 Licencia

Distribuido bajo licencia **MIT**. Consulta [LICENSE](LICENSE).

Copyright © 2026 **gek0v / contribuyentes de 7TV Stickers**.
