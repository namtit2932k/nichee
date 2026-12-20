<div align="center">

<img src="docs/assets/banner.png" alt="nichee local music player for Android" width="100%" />

<br />

# nichee

**A simple, fast offline music player for Android. No ads, no accounts, pure local sound.**

<p>
  <b>🌐 Language:</b> <b>English</b> · <a href="README.vi.md">Tiếng Việt</a>
</p>

<p>
  <a href="https://github.com/namtit2932k/nichee/releases/latest"><img src="https://img.shields.io/github/v/release/namtit2932k/nichee?style=flat-square&color=D9A690&labelColor=221916&label=Download" alt="Latest Release" /></a>
  <img src="https://img.shields.io/badge/Android-7.0%2B-EFE0D8?style=flat-square&labelColor=221916" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Audio-Lossless%20FLAC-D9A690?style=flat-square&labelColor=221916" alt="Lossless FLAC Audio" />
  <img src="https://img.shields.io/badge/Privacy-No%20Ads%20%26%20No%20Tracking-EFE0D8?style=flat-square&labelColor=221916" alt="No Ads or Tracking" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-D9A690?style=flat-square&labelColor=221916" alt="MIT License" /></a>
</p>

<p>
  <a href="#-download">⬇️ Download</a> ·
  <a href="#-what-it-does">✨ Features</a> ·
  <a href="#-screenshots">📱 Screenshots</a> ·
  <a href="#-high-quality-audio-on-every-device">🎧 Audio Quality</a>
</p>

</div>

---

## 👋 About nichee

If you keep your own FLAC, MP3, M4A, or WAV music in folders on your phone, **nichee** lets you play it without clutter.

It opens a 3,500-song library in under a second, plays smoothly at 120Hz, and never touches your files. Everything stays on your phone.

---

## ✨ What it does

### 🗂️ Organizes your folders the way you expect
- Keeps your folder structure intact and groups albums cleanly inside each folder.
- Merges multi-disc albums (`CD1/CD2`, `Part 1/2`, `Side A/B`) into one album automatically.
- Browse by **Folders**, **All tracks**, **Albums**, **Artists**, **Genres**, or **Years**, with instant search and per-view saved sort order.
- Pick exactly which subfolders to show or hide in **Settings > Music folders**.

### ✏️ Fix names without touching your files
- Long-press any **folder** to rename it inside the app or hide it from the library.
- Long-press any **album** or **song** to fix titles, artists, years, or genres.
- Every edit is saved inside nichee only. Your original music files and folders are never modified, moved, or deleted.

### 🎵 Clean player, signature themes, and full tablet support
- Switch between **nichee (Orange)**, pure black **Dark**, **Light**, or **System** in Settings.
- Smooth scrolling waveform seek bar and swipeable album covers.
- Adaptive layouts for phones, tablets, and landscape mode.
- Switch between **English** and **Tiếng Việt** directly in Settings.

### 🎤 Synced lyrics
- Reads local `.lrc` files next to your songs and embedded FLAC lyrics first (100% offline).
- Optionally looks up synced lyrics online from **LRCLIB** (on by default) and caches them on your phone so each song is only fetched once. You can also opt in to **NetEase** in Settings for extra word-by-word lyrics on Japanese, Anime, and Game soundtracks.
- **What gets sent online:** Only the current song's title, artist, album name, and duration when local lyrics are not found. No audio files, device IDs, or listening history ever leave your phone. Turn **Auto-find synced lyrics online** off in Settings anytime to keep the app 100% offline.

### 🎛️ High-precision Equalizer & AutoEQ
- Shape your sound with a smooth **10-band equalizer**, **Preamp**, live frequency curve, `0.1 dB` precision faders, tap-to-type exact numbers, and custom saved presets.
- Optionally import **AutoEQ `.txt`** profiles made for your exact headphone model in the dedicated **AutoEQ** tab.
- Turn the Equalizer off (or use Original quality with a USB-C DAC) to bypass processing completely for 100% untouched original sound.

### 🎧 Built for Bluetooth, wired headphones, and USB-C DACs
- Plays gapless FLAC up to 24-bit / 192 kHz with optional volume leveling between loud and quiet songs.
- Full Bluetooth earbud controls (Play/Pause/Next/Prev and background resume), automatic pause on disconnect, and optional auto-resume on reconnect.
- On Android 14+, sends native sample rates straight to external USB-C DACs without forcing audio to 48 kHz.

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

nichee automatically delivers the highest sound quality your connected audio gear supports:

| Connection | How nichee plays your music | Key Benefit |
|---|---|---|
| **USB-C External DAC** | Sends native sample rates (`44.1 / 96 / 192 kHz`, up to `24-bit`) on Android 14+ | ✅ Keeps original file quality without 48 kHz resampling |
| **Bluetooth Headphones** (`LDAC`, `aptX`, `AAC`, `SBC`) | Decodes FLAC at full 32-bit float precision into Android's high-res audio path | ✅ Clean wireless detail, earbud controls, auto-pause & optional auto-resume |
| **Wired Headphones & Speakers** | Gapless high-precision playback up to `24-bit / 192 kHz` | ✅ Pure, untouched sound with optional volume leveling |

---

## ⬇️ Download

1. Go to the [**Latest Release**](https://github.com/namtit2932k/nichee/releases/latest) page and download the `.apk` file.
2. Open the downloaded file on your Android phone (**Android 7.0 or newer**) to install.
3. Allow **Music & Audio** access when asked. nichee only reads your files.
4. On phones with aggressive battery optimization, set **Battery > Unrestricted** for nichee so playback stays active when the screen is off.

---

<details>
<summary>🛠️ <b>Building from source</b></summary>

Written in Kotlin with Jetpack Compose, Media3 ExoPlayer, Room, DataStore, and Coil (`minSdk 24`, `targetSdk 37`).

```bash
./gradlew testDebugUnitTest lintDebug
./gradlew assembleRelease
```

</details>

---

## 📄 License

MIT License. See [LICENSE](LICENSE) for details.
