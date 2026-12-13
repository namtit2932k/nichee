<div align="center">

<img src="docs/assets/banner.png" alt="nichee local music player for Android" width="100%" />

<br />

# nichee

**A simple, fast offline music player for Android. No ads, no accounts, and under 4 MB.**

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
  <a href="#-download">⬇️ Download</a> ·
  <a href="#-what-it-does">✨ Features</a> ·
  <a href="#-screenshots">📱 Screenshots</a> ·
  <a href="#-usb-c-dac-support">🎧 USB DAC</a>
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
- Browse by **Folders**, **All tracks**, **Albums**, **Artists**, **Genres**, or **Years**, with instant search and sort options.
- Pick exactly which subfolders to show or hide in **Settings > Music folders**.

### ✏️ Fix names without touching your files
- Long-press any **folder** to rename it inside the app or hide it from the library.
- Long-press any **album** or **song** to fix titles, artists, years, or genres.
- Every edit is saved inside nichee only. Your original music files and folders are never modified, moved, or deleted.

### 🎵 Clean player, dark OLED look, and full landscape mode
- Pure black **OLED Dark** theme, crisp **Light** theme, or **Follow device** in Settings.
- Smooth scrolling waveform seek bar and swipeable album covers.
- Full **landscape layout** for both phones and tablets.
- Switch between **English** and **Tiếng Việt** directly in Settings.

### 🎤 Synced lyrics
- Reads local `.lrc` files and embedded lyrics first.
- Optionally finds synced lyrics online and caches them on your phone for offline listening next time.
- Turn online lyrics off in Settings anytime to keep the app 100% offline.

### 🎧 Clear sound for headphones and USB-C DACs
- Plays gapless FLAC up to 24-bit / 192 kHz with optional volume leveling between loud and quiet songs.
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

## 🎧 USB-C DAC Support

Verified on Android 14+ with external USB-C Hi-Res DACs:

| Original File | Output to USB DAC | Keeps Original Quality? |
|---|---|---|
| CD FLAC (`16-bit · 44.1 kHz`) | **`44.1 kHz · 16-bit`** | ✅ Yes |
| Hi-Res FLAC (`24-bit · 96 kHz`) | **`96 kHz · 24-bit`** | ✅ Yes |
| Studio Master FLAC (`24-bit · 192 kHz`) | **`192 kHz · 24-bit`** | ✅ Yes |

---

## ⬇️ Download

1. Go to the [**Latest Release**](https://github.com/namtit2932k/nichee/releases/latest) page and download the `.apk` file (~4 MB).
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
