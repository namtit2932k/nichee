<div align="center">

<img src="docs/assets/banner.png" alt="nichee local music player for Android" width="100%" />

<br />

# nichee

**A fast, offline-first local music player for Android — built for lossless FLAC, external USB-C DACs, and silky high-refresh-rate displays.**

<p>
  <b>🌐 Language:</b> <b>English</b> · <a href="README.vi.md">Tiếng Việt</a>
</p>

<p>
  <a href="https://github.com/namtit2932k/nichee/releases/latest"><img src="https://img.shields.io/github/v/release/namtit2932k/nichee?style=flat-square&color=D9A690&labelColor=221916&label=Download" alt="Latest Release" /></a>
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024--37)-EFE0D8?style=flat-square&labelColor=221916" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/APK-~3.5%20MB-D9A690?style=flat-square&labelColor=221916" alt="APK ~3.5 MB" />
  <img src="https://img.shields.io/badge/Audio-FLAC%20%7C%20USB%20DAC%20%7C%2064--bit%20EQ-EFE0D8?style=flat-square&labelColor=221916" alt="Lossless FLAC Audio" />
  <a href="https://github.com/namtit2932k/nichee/actions"><img src="https://img.shields.io/github/actions/workflow/status/namtit2932k/nichee/ci.yml?style=flat-square&label=CI&labelColor=221916" alt="CI Status" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-D9A690?style=flat-square&labelColor=221916" alt="MIT License" /></a>
</p>

<p>
  <a href="#-download">⬇️ Download</a> ·
  <a href="#-what-it-does">✨ Features</a> ·
  <a href="#-screenshots">📱 Screenshots</a> ·
  <a href="#-high-quality-audio-on-every-device">🎧 Audio Quality</a> ·
  <a href="#%EF%B8%8F-engineering--architecture">⚙️ Engineering</a>
</p>

</div>

---

## 👋 About nichee

If you organize your own **FLAC, MP3, M4A, or WAV** music in folders on Android, **nichee** plays your library cleanly without ads, accounts, or background clutter.

It cold-starts a 3,500+ track library in **~135 ms**, runs at your display's **native peak refresh rate** with zero dropped frames, ships in a **~3.5 MB** minified APK, and enforces a strict **read-only guarantee** — your original music files and folders are never modified, renamed, moved, or deleted.

---

## ✨ What it does

### 🗂️ Folder-first library, Favorites, Queue, Playlists & CUE sheets
- Keeps your exact folder hierarchy intact, groups albums cleanly inside folders, and merges multi-disc releases (`CD1/CD2`, `Part 1/2`, `Side A/B`, `(One)/(Two)`) automatically — with **multi-volume SD card support** (volume-scoped `stableKey`).
- Browse by **Folders**, **Favorites ❤️**, **Playlists**, **All tracks**, **Albums**, **Artists**, **Genres**, **Years**, and **History**, with instant diacritic-insensitive search, per-view saved sort order, and a **120 fps `A–Z` Fast Scroller** (`All tracks`, `Albums`, `Artists`) that adapts cleanly to landscape and multi-column tablet grids.
- **Flexible Queue (`Play next` / `Add to queue`):** long-press any song, album, folder, or playlist to queue tracks immediately after the current song or append to the end without interrupting playback.
- **Internal Playlists & `.m3u/.m3u8` import:** create/reorder playlists, append tracks live into the active queue, and import multi-encoding `.m3u` files with missing-track resilience.
- **CUE sheet support (`.cue`):** splits single-file album rips into virtual tracks with multi-encoding decoding (UTF-8, UTF-16, Shift-JIS, Windows-1252) without touching the source audio file.
- **Smart Folder Cover Art:** reads embedded tags, system thumbnails, and album folder art (`cover.*`, `folder.*`, `front.*`) without requesting `READ_MEDIA_IMAGES`.
- Pick exactly which subfolders to show or hide in **Settings > Music library**.

### ✏️ Non-destructive metadata editing, Offline Backup & Diagnostics
- Long-press any **folder**, **album**, or **song** to edit display titles, artists, years, genres, or album order inside nichee only — original files remain 100% untouched.
- **JSON Backup & Restore:** export and restore playlists, favorites, folder aliases, track metadata edits, listening history, EQ presets, crossfade, and app settings to a local JSON file (100% offline).
- **Local Diagnostics Export (`.txt`):** export audio routing, USB DAC mixer status, DSP settings, and recent sanitized error events via SAF with zero device models, serials, or personal file paths.

### 🎵 Themes, Dynamic Ambient Glow, Crossfade, History & Widget
- Choose from **nichee (Orange)**, **Blue**, **Green**, Android 12+ **Dynamic** (wallpaper-synced), **Dark**, **Light**, or **System**, and toggle **English** / **Tiếng Việt** directly in Settings.
- **Album Ambient Glow:** pure-Kotlin palette extractor subtly tints **Now Playing** and **Lyrics** from the active album cover with zero theme-color flash (toggleable in Settings).
- **Dual-Deck 64-bit Crossfade (`1–8s`):** sample-accurate audio-thread transitions with an asymmetric perceptual fade curve, automatically bypassed when **USB-C DAC original quality** is active.
- **Listening History & Live Stats:** tracks plays (`≥ 15s`), **Recently played**, **Most played**, **Recently added**, and a live-syncing **Listening time** counter.
- **Sleep Timer:** presets, end-of-track stop, or a custom haptic **H:M:S** wheel picker, with smooth 5-second fade-out (automatically bypassed for bit-exact USB-C DAC playback).
- **Home Screen Widget** (`RemoteViews`) with album art and instant playback controls.

### 📱 Adaptive Phone, Tablet & Android Auto Experience
- **Phone:** one-handed bottom bar, full-bleed waveform seek bar, swipeable album cover carousel, and collapsible parallax header.
- **Tablet (Portrait & Landscape):** 4–6 column square **Album Grid Cards**, centered floating MiniPlayer with Previous/Play/Next, **2-column balanced Settings** in landscape, **2-column split Lyrics** (artwork + controls on the left, large synced lyrics on the right), and side `NavigationRail`.
- **Android Auto (`MediaLibraryService`):** exposes **Recent**, **Favorites**, **Folders**, **Albums**, and **Playlists** plus offline voice/text search with diacritic-insensitive matching.

### 🎤 Synced & Word-by-Word Lyrics
- Prioritizes local `.lrc` sidecar files and embedded FLAC lyrics first (100% offline).
- Optionally fetches synced lyrics from **LRCLIB** (on by default) and caches them locally in Room. Opt in to an additional word-by-word karaoke lyrics source in Settings when needed.
- **Privacy disclosure:** Only the current track's title, artist, album name, and duration are sent when local lyrics are missing. No audio files, device IDs, or listening history ever leave your device. Toggle **Auto-find synced lyrics online** off anytime for 100% offline use.

### 🎛️ 64-bit Hi-Res Equalizer, AutoEQ, Balance & Mono
- **10-band Graphic EQ** and dedicated **AutoEQ Parametric** tab supporting standard AutoEQ `.txt` headphone profiles (`10 Hz – 24 kHz`, `-20 to +12 dB` preamp).
- **L/R Channel Balance & Mono Downmix:** processed directly in 64-bit `Double` precision on the audio thread alongside EQ, available even when EQ is off and automatically bypassed bit-exact on USB-C DACs.
- Real-time frequency response graph, `0.1 dB` haptic faders, tap-to-type exact dB entry, and custom saved presets.
- Turning EQ off (or enabling Original quality on a USB-C DAC) engages a **bit-exact zero-overhead bypass**.

---

## 📱 Screenshots

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/01_library_folders.png" width="210" alt="Library and browse modes" /><br /><sub><b>🗂️ Library & Browse Modes</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/02_album_tracks.png" width="210" alt="Album view and active track highlight" /><br /><sub><b>💿 Album View</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/03_now_playing.png" width="210" alt="Now Playing screen" /><br /><sub><b>🌊 Now Playing</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/04_synced_lyrics.png" width="210" alt="Synced lyrics" /><br /><sub><b>🎤 Synced Lyrics</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/05_settings.png" width="210" alt="Settings and audio output" /><br /><sub><b>⚙️ Settings & Audio Output</b></sub></td>
    <td align="center"><img src="docs/assets/icon.png" width="170" alt="nichee icon" /><br /><sub><b>✨ App Icon</b></sub></td>
  </tr>
</table>
</div>

---

## 🎧 High-Quality Audio on Every Device

| Connection | How nichee routes audio | Key Benefit |
|---|---|---|
| **USB-C External DAC** | Requests native mixer rates (`44.1 – 192 kHz`, `16/24-bit`) via Android 14+ `AudioManager.setPreferredMixerAttributes` | ✅ Preserves native sample rate without 48 kHz resampling |
| **Bluetooth Headphones** (`LDAC`, `aptX`, `AAC`, `SBC`) | Decodes FLAC at full 32-bit float precision into Android's high-res audio path | ✅ Full wireless detail, earbud media controls, auto-pause & optional auto-resume |
| **Wired Headphones & Device Speakers** | Gapless high-precision playback up to `24-bit / 192 kHz` with ReplayGain volume leveling | ✅ Clean, untouched sound with optional 64-bit DSP EQ |

---

## ⚙️ Engineering & Architecture

**nichee** is built as a solo native Android engineering project focused on **audio pipeline precision, high-refresh-rate UI performance, battery discipline, security, and minimal footprint**.

### Tech Stack & Modularity
- **Language & UI:** 100% Kotlin · Jetpack Compose (Material 3) · single-module feature-sliced architecture (`app/`, `core/`, `data/`, `domain/`, `feature/`, `playback/`, `widget/`) with zero cross-feature imports.
- **Audio & Media:** AndroidX Media3 ExoPlayer (`MediaLibraryService`), custom `ForwardingAudioSink` DSP wrapper, ReplayGain via player gain, `AudioOutputInspector` for real-time USB DAC & Bluetooth route inspection.
- **Persistence & Imaging:** Room `v9` (exported schemas + tested sequential migrations + multi-volume `stableKey` + atomic `@Transaction` writes), split Preferences DataStore (isolating frequent playback snapshots from settings flows), Coil 3 with custom 3-tier read-only cover fetcher (`EmbeddedCoverArtFetcher`) and pure-Kotlin 36×36 `AlbumAmbientColorExtractor`.
- **Footprint:** Zero ad/analytics/network SDKs (uses standard `HttpURLConnection` for opt-in lyrics only); release R8 + resource shrinking builds to **`3.50 MB`**.

### Key Technical Highlights

| Area | Engineering Challenge & Implemented Solution |
|---|---|
| **64-bit Hi-Res DSP & Audio-Thread Crossfade** | Bytecode inspection of Media3's `DefaultAudioSink.configure()` revealed that enabling `PCM_FLOAT` output skips `AudioProcessor` chains. Built `EqualizerAudioSink` as a `ForwardingAudioSink` running a lock-free, pure-Kotlin **64-bit `Double` Direct Form II Transposed Biquad IIR** filter bank, unity-gain Mono downmix, L/R Balance, and **sample-accurate per-frame dual-deck Crossfade ramps** across `16/24/32-bit` and `PCM_FLOAT` (`44.1–192 kHz`), with 5 ms anti-click smoothing, gapless state retention, and bit-exact passthrough when bypassed. |
| **Android 14+ USB-C DAC Routing** | Implemented `AudioOutputInspector`, `UsbMixerFormatSelector`, and `PlayerRecreateCoordinator` to align `AudioMixerAttributes` with native file sample rates (`44.1–192 kHz`), automatically switching between `PCM_FLOAT` (`24/32-bit`) and integer PCM (`16-bit` bit-perfect) with safe fallback if integer output fails. |
| **High-Refresh-Rate Zero-Recomposition Motion** | Dynamically requests the display's highest native refresh rate via `preferredDisplayModeId` (no frame-rate cap). All scroll-linked parallax (`BrowserHeader`), cover carousel scaling (`NowPlayingScreen`), waveform scrubbing (`WaveformSeekBar`), and progress bar drawing (`MiniPlayerBar`) execute strictly in **Layout / Draw / RenderThread (`graphicsLayer`, `layout`, `drawWithCache`)**. Compose Compiler metrics verified **`0` non-skippable restartable composables** (`544` total) and **`100%` memoized lambdas (`719/719`)**. |
| **Screen-Off Battery & Memory Discipline** | Gated every UI ticker (`WaveformSeekBar`, `MiniPlayerProgressBar`, `LiveListeningTimeColumn`, `SleepTimerSheet`) with `repeatOnLifecycle(Lifecycle.State.STARTED)` (eliminating ~14,400 Binder IPC wakeups/hr while screen is off). Rewrote `PlaybackSleepTimerBridge` to suspend directly until the 5-second fade window (0 periodic wakeups). Bounded artwork decode sizes and scroll caches. |
| **Security & Read-Only Hardening** | Separated internal widget playback actions into a non-exported `NicheeWidgetActionReceiver`. Added `MediaCallerAccessPolicy` on `MediaLibraryService` to prevent untrusted external callers from browsing the library, injecting arbitrary URIs into ExoPlayer, or invoking internal commands while preserving standard transport controls for system UI, Bluetooth, and Android Auto. |
| **Data Integrity & Scale** | Deterministic file-path `stableKey` survives MediaStore ID churn across playlists, lyrics, history, and metadata overrides. Batched scanner updates in atomic Room `@Transaction`s (reducing ~20 table emissions to `1`), capped persisted queue snapshots to a 500-track window (`~200 KB → ≤ 3 KB`), and added pure-ASCII search fast paths + folder-prefix narrowing. |

### Measured Benchmarks & Automated Quality Gates

Measured on a physical **Android API 37** device (**120 Hz**, minified release build, **3,550 real tracks**) and repeatable JVM micro-benchmarks (**20,000 synthetic tracks**, `PerformanceBaselineBenchmarkTest`):

- **Cold Start (TTID = TTFD via `ReportDrawnWhen`):** **`130 ms`** median (`45.0 ms` warm start).
- **120 Hz Scroll Jank (`gfxinfo`):** **`0.00%`** janky frames (`0/1,440`, p90 **`6 ms`**, GPU p99 **`3 ms`**), `0` Missed Vsync, `0` Slow bitmap uploads.
- **Scroll Memory (`meminfo` Total PSS, single-pass before/after M19 audit):** Post-scroll footprint dropped **`267.5 → 178.0 MB` (`-33.5%`, Graphics `-49.8%`, Native `-48.9%`)** via embedded FLAC cover downsizing (`≤ 1024 px` JPEG 90) and lazy search/folder-tree indexing.
- **20,000-track JVM Pipelines:** Android Auto album lookup **`1.51 ms`**, folder tree **`4.99 ms`**, cold search **`8.31 ms`**, search index build **`12.42 ms`**.
- **Automated Verification & CI:** **236 JVM unit tests** (DSP math, LUT crossfade, click/bypass verification, Room `v1→v9` migrations, CUE/M3U/LRC parsers, access policy & URI-injection hardening, privacy-safe diagnostics, coroutine bridges) + **9 multi-viewport Compose UI Tests** (phone portrait, split-screen, compact landscape + A–Z scroller, tablet) + GitHub Actions CI enforcing `ktlintCheck`, `testDebugUnitTest`, `lintDebug` (`UnusedResources`), `lintVitalRelease`, and `assembleRelease`.

Full engineering records: [ARCHITECTURE.md](docs/ARCHITECTURE.md) · [DECISIONS.md](docs/DECISIONS.md) · [PERF_BASELINE.md](docs/PERF_BASELINE.md)

---

## ⬇️ Download

1. Go to the [**Latest Release**](https://github.com/namtit2932k/nichee/releases/latest) page and download the `.apk` file (SHA-256 checksum included in release notes).
2. Open the downloaded file on your Android device (**Android 7.0 or newer**) to install.
3. Allow **Music & Audio** access when asked. nichee only reads your files.
4. On devices with aggressive battery optimization, set **Battery > Unrestricted** for nichee so background playback stays uninterrupted.

---

<details>
<summary>🛠️ <b>Building & Testing from source</b></summary>

Requires JDK 17+ and Android SDK (`compileSdk = 37.2`, `minSdk = 24`, `targetSdk = 37`).

```bash
# Style check, 236 unit tests, Android Lint (including UnusedResources), and release R8 build
./gradlew ktlintCheck testDebugUnitTest lintDebug lintVitalRelease assembleRelease

# Multi-viewport Compose UI Tests (on connected emulator / debug device)
./gradlew connectedDebugAndroidTest
```

</details>

---

## 📄 License

MIT License — Copyright (c) sickyturtlez. See [LICENSE](LICENSE) for details.
