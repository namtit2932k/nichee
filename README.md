<div align="center">

<img src="docs/assets/banner.png" alt="nichee — Pure Local Music Player for Android" width="100%" />

<br />

# nichee

**A fast, warm, ad-free local music player for Android — built for people who own their music.**

<p>
  <b>🌐 Language:</b> <b>English</b> · <a href="README.vi.md">Tiếng Việt</a>
</p>

<p>
  <a href="https://github.com/namtit2932k/nichee/releases/latest">
    <img src="https://img.shields.io/github/v/release/namtit2932k/nichee?style=flat-square&color=D9A690&labelColor=221916&label=Download" alt="Latest Release" />
  </a>
  <img src="https://img.shields.io/badge/Android-7.0%2B-EFE0D8?style=flat-square&labelColor=221916" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Size-~4%20MB-D9A690?style=flat-square&labelColor=221916" alt="App Size ~4 MB" />
  <img src="https://img.shields.io/badge/No%20Ads%20%7C%20No%20Tracking-EFE0D8?style=flat-square&labelColor=221916" alt="No Ads or Tracking" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-D9A690?style=flat-square&labelColor=221916" alt="MIT License" />
  </a>
</p>

<p>
  <a href="#-download--install">⬇️ Download APK</a> •
  <a href="#-what-makes-nichee-special">✨ Highlights</a> •
  <a href="#-screenshots">📱 Screenshots</a> •
  <a href="#-easy-gestures">👆 Gestures</a> •
  <a href="#-hi-res-usb-dac-ready">🎧 USB DAC</a>
</p>

</div>

---

## 💡 Meet **nichee**

If you keep your own library of **FLAC, MP3, M4A, or WAV** songs neatly organized in folders on your phone, **nichee** is made for you.

No accounts, no ads, no clutter, and it takes less than **4 MB** of storage. Your music files stay completely untouched — **nichee** only reads them so you can sit back and listen.

---

## ✨ What makes nichee special?

- 🗂️ **Instant Folder & Album Browsing**
  - Open any folder (like `Modern` or `Prog`) and see every album inside right away — no endless tapping through nested folders.
  - Multi-disc albums (`CD1/CD2`, `Disc 1/2`, `(One)/(Two)`, `Side A/B`) are automatically combined into one clean album with proper track order.
  - Switch anytime between **Folders** (default), **All Tracks**, **Albums**, **Artists**, **Genres**, and **Years**, plus instant search across thousands of songs.

- 🎧 **Studio-Quality Sound & USB-C DAC Support**
  - Plays high-resolution **FLAC** (16-bit & 24-bit up to 192 kHz) seamlessly without gaps between songs.
  - Plug in an external **USB-C DAC or headphones** (Android 14+) and turn on **Original quality for USB-C DAC** in Settings to keep your music's original quality intact without Android altering it.
  - Built-in **Volume Leveling** keeps overly loud songs comfortable between tracks.

- 🎤 **Fullscreen Synced Lyrics**
  - Swipe up from the bottom of Now Playing for a **big, clean, Spotify-style fullscreen lyrics view** — tap any line to jump straight to that part of the song.
  - Works with your local `.lrc` files and embedded song tags first, and can optionally find synced lyrics online (including word-by-word lyrics) and save them on your phone for offline listening next time.

- 🌊 **Smooth Scrolling Waveform & Fluid Gestures**
  - Scrub through any song with a responsive **center-playhead scrolling waveform bar** — drag left or right to glide straight to your favorite moment.
  - Large near-edge-to-edge album art with smooth swipe animations and a warm dark espresso look that is gentle on your eyes at night.

- ⚡ **Fast, Lightweight & Private**
  - Opens a 3,500+ song library in **under 1 second** and skips unnecessary rescanning when your music hasn't changed.
  - **English & Tiếng Việt** built in — switch languages anytime in Settings.
  - Zero ads, zero analytics, zero accounts. Turn off online lyrics in Settings to run **100% offline**.

---

## 👆 Easy Gestures

| Where | Gesture | Action |
|---|---|---|
| **Album Cover** | 👈 Swipe left / right 👉 | Next or previous song |
| **Waveform Bar** | 👈 Drag left / right 👉 | Scrub smoothly through the song |
| **Now Playing** | 👇 Swipe down *(or swipe from left edge)* | Minimize & jump straight back to the playing album |
| **Now Playing** | 👆 Swipe up from bottom | Open fullscreen synced lyrics |
| **Lyrics Screen** | 👇 Swipe down *(or tap any line)* | Return to Now Playing *(or jump to that lyric)* |

---

## 📱 Screenshots

*Captured directly on a real phone with a 3,500+ FLAC library and external USB-C DAC:*

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/01_library_folders.png" width="210" alt="Library & 6 Browse Modes" /><br /><sub><b>🗂️ Library & 6 Browse Modes</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/02_modern_albums.png" width="210" alt="Clean Album Grouping" /><br /><sub><b>💿 Clean Album Grouping</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/03_now_playing.png" width="210" alt="Now Playing with Waveform" /><br /><sub><b>🌊 Now Playing & Waveform</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/04_synced_lyrics.png" width="210" alt="Fullscreen Synced Lyrics" /><br /><sub><b>🎤 Fullscreen Synced Lyrics</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/05_usb_dac_output.png" width="210" alt="USB-C DAC Output" /><br /><sub><b>🎧 Hi-Res USB-C DAC</b></sub></td>
    <td align="center"><img src="docs/assets/icon.png" width="170" alt="nichee App Icon" /><br /><sub><b>✨ nichee Icon</b></sub></td>
  </tr>
</table>
</div>

---

## 🎧 Hi-Res USB DAC Ready

Tested on **Xiaomi 17T Pro (Android 17)** with an **EPZ TP35 Pro USB-C DAC** and **Truthear Pure** earphones — nichee automatically matches your song's native sample rate and bit depth with **zero 48 kHz resampling**:

| Song Quality | Output Sent to USB DAC | Resampled? |
|---|---|---|
| CD-Quality FLAC (`16-bit · 44.1 kHz`) | **`44.1 kHz · 16-bit`** | ✅ No |
| Hi-Res FLAC (`24-bit · 96 kHz`) | **`96 kHz · 24-bit`** | ✅ No |
| Studio Master FLAC (`24-bit · 192 kHz`) | **`192 kHz · 24-bit`** | ✅ No |

---

## ⬇️ Download & Install

1. Open the [**Latest Release**](https://github.com/namtit2932k/nichee/releases/latest) page and download **`nichee-v1.2.0-release.apk`** (~4 MB).
2. Tap the downloaded APK on your Android phone (**Android 7.0 or newer**) to install.
3. Grant **Music & Audio** permission when prompted — nichee never modifies or deletes your files.
4. *(Tip for Xiaomi / HyperOS / MIUI users)*: set **Battery saver → No restrictions** for **nichee** so long screen-off listening never stops.

---

<details>
<summary>🛠️ <b>For developers: building from source</b></summary>

Built with Kotlin, Jetpack Compose (Material 3), Media3 ExoPlayer, Room, DataStore, and Coil 3 (`minSdk 24`, `targetSdk 37`).

```bash
# Run unit tests & Android Lint
./gradlew testDebugUnitTest lintDebug

# Build signed/minified Release APK
./gradlew assembleRelease
```

</details>

---

## 📄 License

Open-source under the [MIT License](LICENSE).
