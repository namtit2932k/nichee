<div align="center">

<img src="docs/assets/banner.png" alt="nichee banner" width="100%" />

<br />

# nichee

**Trình phát nhạc FLAC nội bộ cho Android — duyệt theo thư mục gộp album, đường xuất âm thanh Hi-Res USB DAC & lời bài hát đồng bộ.**

<p>
  <a href="https://github.com/namtit2932k/nichee/releases/latest">
    <img src="https://img.shields.io/github/v/release/namtit2932k/nichee?style=flat-square&color=D9A690&labelColor=221916&label=Release" alt="Latest Release" />
  </a>
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024--37)-EFE0D8?style=flat-square&labelColor=221916" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.5%20%7C%20Compose-D9A690?style=flat-square&labelColor=221916" alt="Kotlin & Jetpack Compose" />
  <img src="https://img.shields.io/badge/Media3-ExoPlayer%20Float%20PCM-EFE0D8?style=flat-square&labelColor=221916" alt="Media3 Float PCM" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-MIT-D9A690?style=flat-square&labelColor=221916" alt="MIT License" />
  </a>
</p>

<p>
  <a href="#tải-xuống--cài-đặt">Tải xuống APK</a> •
  <a href="#tính-năng-nổi-bật">Tính năng</a> •
  <a href="#ảnh-chụp-thực-tế">Ảnh chụp thực tế</a> •
  <a href="#kiểm-chứng-hi-res-usb-dac">Kiểm chứng USB DAC</a> •
  <a href="#kiến-trúc--tự-build">Tự build</a>
</p>

</div>

---

## Vì sao có **nichee**?

**nichee** được xây dựng cho người chơi nhạc offline sở hữu kho `.flac` lớn được tổ chức ngăn nắp theo thư mục trên máy — gọn nhẹ (~4 MB bản release), nền tối tông nâu espresso ấm dễ nhìn ban đêm, không quảng cáo, không tài khoản, không bao giờ chỉnh sửa hay xoá tệp nhạc của bạn.

---

## Tính năng nổi bật

- **Duyệt thư mục gộp album thông minh (mặc định)**
  - Mở một thư mục danh mục (vd `Music/Modern/`) là thấy **ngay toàn bộ album** bên trong, không phải bấm qua tầng thư mục nghệ sĩ.
  - Tự động gộp các thư mục nhiều đĩa (`CD1`, `CD 2`, `Disc 1`, `Disk2`) thành một album duy nhất; gom các tệp lẻ trong thư mục nghệ sĩ thành mục **Bài lẻ**.
  - Sắp xếp đúng thứ tự thời gian theo tiền tố năm của thư mục (`2022 → 2023 → 2025`), nhưng hiển thị **tiêu đề album sạch** từ tag `ALBUM` kèm năm phát hành gọn gàng.
  - Menu `⋮` chuyển nhanh giữa **Gộp album** và **Cây thư mục** (nhớ riêng từng thư mục), nút `↑` giữ nguyên vị trí cuộn.
- **6 chế độ duyệt thư viện**
  - **Thư mục** (mặc định) · **Tất cả bài hát** · **Album** · **Nghệ sĩ** · **Thể loại (Genre)** · **Năm**.
  - Tìm kiếm tức thì không phân biệt dấu tiếng Việt / Unicode trên cả thư viện hàng nghìn bài.
- **Đường xuất âm thanh chuẩn Audiophile (FLAC 16/24-bit lên tới 192 kHz)**
  - Phát **gapless** mượt mà bằng Media3 ExoPlayer với **PCM 32-bit float** (`setEnableFloatOutput(true)`), bỏ qua mọi DSP không cần thiết.
  - **Android 14+ USB DAC Mixer Matching (`AudioManager.setPreferredMixerAttributes`)**: tự động khớp **đúng sample rate và độ sâu bit gốc** của từng bài (`44.1 / 48 / 88.2 / 96 / 176.4 / 192 kHz`), hỗ trợ cả `MIXER_BEHAVIOR_BIT_PERFECT` lẫn `Hi-Res USB Mixer`, hiển thị trung thực đường ra thực tế của `AudioTrack` và danh sách định dạng DAC hỗ trợ.
  - **ReplayGain (Track / Album)** áp qua volume (chỉ giảm âm tránh clipping, tự khoá khi bật chế độ USB DAC Bit-perfect).
- **Hệ thống Lyrics đồng bộ 3 tầng (Word → Line → Plain)**
  - Ưu tiên offline 100%: đọc trước tệp `.lrc` cạnh file nhạc (hỗ trợ **Enhanced LRC từng từ**) và tag `SYNCEDLYRICS`/`LYRICS` nhúng trong FLAC.
  - Tuỳ chọn tải lời trực tuyến (có công tắc bật/tắt trong Menu): kết hợp **LRCLIB** (mã nguồn mở, phủ tốt cả nhạc prog/niche như *Gentle Giant*) + nguồn phụ **NetEase YRC** (đồng bộ từng chữ kiểu karaoke, mạnh cho J-pop / Anime / Game OST) + **Tìm lời thủ công**.
  - Chạm trực tiếp vào bất kỳ dòng lời nào để tua tới đúng đoạn đó; mọi lời tải xong được **lưu cache offline vĩnh viễn** trong Room DB.
- **Nhanh & Tiết kiệm pin**
  - Mở lạnh từ Room DB dưới **0.8 giây** với thư viện > 3.500 bài FLAC.
  - Kiểm tra `MediaStore.getGeneration()` để **bỏ qua quét lại hoàn toàn** mỗi khi mở app nếu tệp trên máy không thay đổi.
  - Animation mượt kiểu Poweramp (`HorizontalPager` trượt bìa đổi bài theo tay, chuyển cảnh zoom/fade); **vuốt xuống hoặc từ viền trái sang phải** để quay thẳng về album đang nghe; **vuốt từ dưới lên** kéo màn hình Lyrics cỡ lớn kiểu Spotify.

---

## Ảnh chụp thực tế

*Chụp trực tiếp từ Xiaomi 17T Pro (Android 17) với thư viện 3.537 tệp FLAC & USB DAC EPZ TP35 Pro:*

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/01_library_folders.png" width="210" alt="Thư viện & 6 chế độ duyệt" /><br /><sub><b>Thư viện & 6 chế độ duyệt</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/02_modern_albums.png" width="210" alt="Gộp album tiêu đề sạch" /><br /><sub><b>Gộp album (tiêu đề sạch)</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/03_now_playing.png" width="210" alt="Now Playing FLAC" /><br /><sub><b>Now Playing (FLAC)</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/04_synced_lyrics.png" width="210" alt="Lyrics đồng bộ" /><br /><sub><b>Lyrics đồng bộ (LRCLIB)</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/05_usb_dac_output.png" width="210" alt="Đường ra USB DAC Hi-Res" /><br /><sub><b>Đường ra USB DAC 192 kHz</b></sub></td>
    <td align="center"><img src="docs/assets/icon.png" width="170" alt="nichee App Icon" /><br /><sub><b>Adaptive App Icon</b></sub></td>
  </tr>
</table>
</div>

---

## Kiểm chứng Hi-Res USB DAC

Đo trực tiếp qua `dumpsys media.audio_flinger` trên **Xiaomi 17T Pro (Android 17)** + **USB DAC EPZ TP35 Pro** + **Truthear Pure** khi bật công tắc *Bit-perfect USB DAC (Android 14+)*:

| Tệp FLAC nguồn | Luồng USB HAL (`AudioFlinger`) | Sample rate HAL | Định dạng HAL | Resample 48 kHz? |
|---|---|---|---|---|
| `16-bit · 44.1 kHz` (*AC/DC – Hells Bells*) | `AudioOut_6BD` | **`44100 Hz`** | **`PCM 16-bit`** | Không |
| `24-bit · 96 kHz` (*Bon Jovi – Slippery When Wet*) | `AudioOut_6CD` | **`96000 Hz`** | **`PCM 24-bit`** | Không |
| `24-bit · 192 kHz` (*Eagles – Hotel California*) | `AudioOut_6AD` | **`192000 Hz`** | **`PCM 24-bit`** | Không |

> Trên các thiết bị Android 14+ mà HAL hỗ trợ cờ `MIXER_BEHAVIOR_BIT_PERFECT`, `nichee` tự động chuyển `DefaultAudioSink` sang integer PCM khớp bit depth để đạt bit-perfect thực thụ.

---

## Tải xuống & Cài đặt

1. Vào trang [**Releases**](https://github.com/namtit2932k/nichee/releases/latest) và tải tệp **`nichee-v1.1.0-release.apk`** (~4 MB).
2. Cài đặt trên máy Android 7.0 (API 24) trở lên.
3. Cấp quyền **Đọc tệp âm thanh** (và Thông báo trên Android 13+) — app chỉ đọc, không bao giờ sửa hay xoá tệp nhạc.
4. *(Khuyên dùng trên HyperOS / MIUI)*: đặt pin ứng dụng **nichee → Không hạn chế** để nghe tắt màn hình dài không bị hệ thống đóng dịch vụ nền.

---

## Kiến trúc & Tự build

- **Ngôn ngữ & UI:** Kotlin 2.5, Jetpack Compose (Material 3), Edge-to-Edge, hỗ trợ điện thoại dọc/ngang & tablet.
- **Audio Engine:** AndroidX Media3 ExoPlayer (`MediaSessionService`, `DefaultAudioSink` float/integer PCM, `AudioManager` mixer attributes).
- **Lưu trữ & Ảnh bìa:** Room DB (v2, cache metadata & lyrics offline), DataStore Preferences, Coil 3 (đọc ảnh bìa nhúng nội bộ, không mạng).
- **Quyền riêng tư:** Chỉ dùng `INTERNET` cho tính năng tải lời bài hát (có công tắc tắt hoàn toàn trong Menu). Không analytics, không SDK quảng cáo.

```bash
# Chạy toàn bộ unit test & lint
./gradlew testDebugUnitTest lintDebug

# Build bản Debug APK
./gradlew assembleDebug

# Build bản Release APK (R8 minify + shrink resources)
./gradlew assembleRelease
```

---

## Giấy phép

Phát hành theo giấy phép [MIT](LICENSE).
