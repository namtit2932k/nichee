<div align="center">

<img src="docs/assets/banner.png" alt="nichee trình phát nhạc nội bộ cho Android" width="100%" />

<br />

# nichee

**Trình phát nhạc nội bộ gọn nhẹ cho Android — tối ưu cho FLAC lossless, DAC rời USB-C và màn hình tần số quét cao.**

<p>
  <b>🌐 Ngôn ngữ:</b> <a href="README.md">English</a> · <b>Tiếng Việt</b>
</p>

<p>
  <a href="https://github.com/namtit2932k/nichee/releases/latest"><img src="https://img.shields.io/github/v/release/namtit2932k/nichee?style=flat-square&color=D9A690&labelColor=221916&label=Tải%20về" alt="Bản mới nhất" /></a>
  <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024--37)-EFE0D8?style=flat-square&labelColor=221916" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/APK-~3.5%20MB-D9A690?style=flat-square&labelColor=221916" alt="APK ~3.5 MB" />
  <img src="https://img.shields.io/badge/Âm%20thanh-FLAC%20%7C%20USB%20DAC%20%7C%20EQ%2064--bit-EFE0D8?style=flat-square&labelColor=221916" alt="Âm thanh FLAC gốc" />
  <a href="https://github.com/namtit2932k/nichee/actions"><img src="https://img.shields.io/github/actions/workflow/status/namtit2932k/nichee/ci.yml?style=flat-square&label=CI&labelColor=221916" alt="Trạng thái CI" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/Giấy%20phép-MIT-D9A690?style=flat-square&labelColor=221916" alt="MIT License" /></a>
</p>

<p>
  <a href="#-tải-về">⬇️ Tải về</a> ·
  <a href="#-tính-năng-chính">✨ Tính năng</a> ·
  <a href="#-ảnh-chụp-thực-tế">📱 Ảnh chụp</a> ·
  <a href="#-âm-thanh-chất-lượng-cao-trên-mọi-thiết-bị">🎧 Chất lượng âm thanh</a> ·
  <a href="#%EF%B8%8F-kiến-trúc--điểm-nhấn-kỹ-thuật">⚙️ Kỹ thuật</a>
</p>

</div>

---

## 👋 Giới thiệu

Nếu bạn lưu sẵn nhạc **FLAC, MP3, M4A hoặc WAV** theo thư mục trên máy Android, **nichee** giúp bạn nghe nhạc nhanh, tinh gọn — không quảng cáo, không cần tài khoản, không theo dõi.

Ứng dụng khởi động nguội kho nhạc hơn 3.500 bài chỉ mất **~135 ms**, tự động chạy theo **tần số quét tối đa của màn hình** không rớt khung, dung lượng bản cài release chỉ **~3.5 MB** và giữ cam kết **chỉ đọc tuyệt đối**: tệp nhạc và thư mục gốc của bạn không bao giờ bị sửa, đổi tên, di chuyển hay xóa.

---

## ✨ Tính năng chính

### 🗂️ Duyệt thư mục, Yêu thích, Hàng đợi, Playlist & tệp CUE
- Giữ nguyên cây thư mục của bạn, tự gom album gọn đẹp và gộp tự động các album nhiều đĩa (`CD1/CD2`, `Part 1/2`, `Side A/B`, `(One)/(Two)`), hỗ trợ **nhiều bộ nhớ / thẻ nhớ SD** (`stableKey` tách theo volume).
- Duyệt theo **Thư mục**, **Yêu thích ❤️**, **Danh sách phát**, **Tất cả bài hát**, **Album**, **Nghệ sĩ**, **Thể loại**, **Năm** và **Lịch sử**, kèm tìm kiếm bỏ dấu tiếng Việt tức thì, nhớ riêng kiểu sắp xếp và **thanh cuộn nhanh `A–Z` 120 fps** tự thích nghi màn hình ngang và lưới nhiều cột tablet.
- **Hàng đợi linh hoạt (`Phát tiếp theo` / `Thêm vào hàng đợi`):** nhấn giữ bài hát, album, thư mục hoặc playlist để chèn phát ngay sau bài hiện tại hoặc nối cuối hàng đợi không làm gián đoạn nhạc đang phát.
- **Playlist nội bộ & nhập `.m3u/.m3u8`:** tạo/sắp xếp danh sách phát, tự nối bài mới vào hàng đợi đang phát và nhập `.m3u` đa bảng mã (xử lý an toàn bài thiếu tệp).
- **Hỗ trợ tệp `.cue`:** tự tách album rip 1 tệp thành từng bài ảo theo mốc thời gian (hỗ trợ UTF-8, UTF-16, Shift-JIS, Windows-1252) mà không ghi vào file gốc.
- **Ảnh bìa thư mục thông minh:** tự tìm ảnh nhúng, thumbnail hệ thống và ảnh bìa đặt trong thư mục (`cover.*`, `folder.*`, `front.*`) mà **không cần xin quyền đọc thư viện ảnh** (`READ_MEDIA_IMAGES`).
- Chọn ẩn hoặc hiện từng thư mục con ngay trong **Cài đặt > Thư viện nhạc**.

### ✏️ Sửa tên hiển thị không đụng file gốc, Sao lưu & Chẩn đoán Offline
- Nhấn giữ **thư mục**, **album** hoặc **bài hát** để chỉnh lại tiêu đề, nghệ sĩ, năm, thể loại chỉ lưu riêng trong nichee — file gốc luôn nguyên vẹn 100%.
- **Sao lưu & Khôi phục JSON:** xuất/nhập trọn bộ playlist, yêu thích, tên thư mục đổi, chỉnh sửa tag, lịch sử nghe, preset EQ, crossfade và cài đặt ra tệp JSON cục bộ (offline 100%).
- **Xuất báo cáo chẩn đoán cục bộ (`.txt`):** lưu trạng thái đường ra âm thanh, USB DAC mixer, EQ và tối đa 25 sự kiện lỗi gần nhất qua SAF — tuyệt đối không chứa model máy, serial hay đường dẫn cá nhân.

### 🎵 Bộ sưu tập chủ đề, Ánh nền bìa album, Crossfade, Lịch sử & Widget
- Chọn giữa **nichee (Cam)**, **Xanh dương**, **Xanh lá**, **Dynamic** (đồng bộ màu hình nền Android 12+), **Tối**, **Sáng** hoặc **Theo thiết bị**; chuyển **Tiếng Anh / Tiếng Việt** trực tiếp trong Cài đặt.
- **Ánh nền theo ảnh bìa (`Album ambient glow`):** tự trích xuất tông màu chủ đạo thuần Kotlin từ cache ảnh bìa, nhuộm mượt màn **Đang phát** và **Lời bài hát** không nháy màu nền.
- **Crossfade Dual-Deck 64-bit (`1–8s`):** hòa chuyển mượt từng mẫu âm thanh ngay trên audio thread với đường cong tâm âm học dịu tai, tự động tạm bỏ qua khi bật **chất lượng gốc DAC USB-C**.
- **Lịch sử nghe & Thống kê trực tiếp:** ghi nhận lượt nghe (`≥ 15 giây`), xem **Nghe gần đây**, **Nghe nhiều nhất**, **Mới thêm** cùng đồng hồ **Thời gian nghe** nhảy trực tiếp theo bài đang phát.
- **Hẹn giờ tắt nhạc:** chọn mốc nhanh, dừng cuối bài hoặc bánh xe rung tùy chỉnh **Giờ:Phút:Giây**, có fade-out 5 giây mượt (tự tắt fade khi đang phát chất lượng gốc qua DAC USB-C).
- **Widget màn hình chính** (`RemoteViews`) hiện ảnh bìa và điều khiển tức thì.

### 📱 Tối ưu trọn vẹn cho Điện thoại, Tablet & Android Auto
- **Điện thoại:** thanh điều hướng gọn 1 tay, thanh tua dạng sóng âm, vuốt bìa album chuyển bài êm và header ảnh bìa thu gọn mượt theo tay cuộn.
- **Máy tính bảng (Dọc & Ngang):** lưới thẻ **Album ảnh vuông lớn 4–6 cột**, `MiniPlayer` nổi căn giữa kèm nút Trước/Phát/Sau, **Cài đặt 2 cột cân đối** khi xoay ngang, **Lời bài hát 2 cột song song** (trái: ảnh bìa + điều khiển, phải: lời bài hát lớn dễ đọc) và `NavigationRail` bên trái.
- **Android Auto (`MediaLibraryService`):** hỗ trợ 5 mục duyệt chuẩn xe hơi (**Gần đây**, **Yêu thích**, **Thư mục**, **Album**, **Playlist**) cùng tìm kiếm giọng nói/văn bản bỏ dấu offline.

### 🎤 Lời bài hát đồng bộ & Karaoke từng từ
- Ưu tiên đọc tệp `.lrc` cạnh bài hát và lời nhúng trong file FLAC trước (offline 100%).
- Tuỳ chọn tìm lời từ **LRCLIB** (bật mặc định) và lưu cache offline trong Room. Có thể bật thêm nguồn mở rộng lời sáng từng chữ kiểu karaoke trong Cài đặt khi cần.
- **Minh bạch quyền riêng tư:** Chỉ gửi tên bài, nghệ sĩ, tên album và thời lượng khi chưa có lời trên máy. Không gửi file nhạc, mã thiết bị hay lịch sử nghe. Tắt **Tự tìm lời bài hát trên mạng** bất cứ lúc nào để dùng offline 100%.

### 🎛️ Equalizer 64-bit Hi-Res, AutoEQ, Cân bằng L/R & Mono
- **Equalizer 10 dải tần** và tab **AutoEQ Parametric** riêng biệt hỗ trợ nhập tệp AutoEQ `.txt` theo từng mẫu tai nghe (`10 Hz – 24 kHz`, Preamp `-20 đến +12 dB`).
- **Cân bằng Trái/Phải & Âm thanh Mono:** xử lý trực tiếp 64-bit `Double` trên audio thread cùng luồng DSP, dùng được cả khi tắt EQ và tự động bypass nguyên vẹn 100% khi cắm DAC USB-C.
- Đồ thị đáp ứng tần số trực tiếp, thanh kéo khấc `0.1 dB` có phản hồi rung, chạm vào số để nhập tay chính xác và lưu preset cá nhân.
- Gạt tắt EQ (hoặc bật chế độ chất lượng gốc cho DAC USB-C) sẽ **bypass nguyên vẹn 100% bit-exact**.

---

## 📱 Ảnh chụp thực tế

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/01_library_folders.png" width="210" alt="Thư viện và chế độ duyệt" /><br /><sub><b>🗂️ Thư viện & Chế độ duyệt</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/02_album_tracks.png" width="210" alt="Danh sách bài hát trong album" /><br /><sub><b>💿 Danh sách Album</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/03_now_playing.png" width="210" alt="Màn hình Đang phát" /><br /><sub><b>🌊 Đang phát</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshots/04_synced_lyrics.png" width="210" alt="Lời bài hát" /><br /><sub><b>🎤 Lời bài hát</b></sub></td>
    <td align="center"><img src="docs/assets/screenshots/05_settings.png" width="210" alt="Cài đặt và âm thanh" /><br /><sub><b>⚙️ Cài đặt & Âm thanh</b></sub></td>
    <td align="center"><img src="docs/assets/icon.png" width="170" alt="Biểu tượng nichee" /><br /><sub><b>✨ Biểu tượng</b></sub></td>
  </tr>
</table>
</div>

---

## 🎧 Âm thanh chất lượng cao trên mọi thiết bị

| Thiết bị kết nối | Cách nichee xử lý âm thanh | Điểm nổi bật |
|---|---|---|
| **DAC rời USB-C** | Khớp trực tiếp tần số gốc (`44.1 – 192 kHz`, `16/24-bit`) qua `AudioManager.setPreferredMixerAttributes` trên Android 14+ | ✅ Giữ nguyên tần số lấy mẫu gốc, không bị ép về 48 kHz |
| **Tai nghe Bluetooth** (`LDAC`, `aptX`, `AAC`, `SBC`) | Giải mã FLAC ở chuẩn 32-bit float đưa thẳng vào đường âm thanh chính xác cao của Android | ✅ Chi tiết không dây sạch, đủ nút tai nghe, tự tạm dừng & tuỳ chọn tự phát tiếp |
| **Tai nghe dây & Loa thiết bị** | Phát FLAC liền mạch không ngắt quãng tới `24-bit / 192 kHz` kèm ReplayGain | ✅ Chất âm mộc nguyên bản, hỗ trợ EQ DSP 64-bit |

---

## ⚙️ Kiến trúc & Điểm nhấn kỹ thuật

**nichee** được xây dựng như một dự án Android native hoàn chỉnh tập trung vào **kiểm soát đường truyền âm thanh Hi-Res, hiệu năng giao diện tần số quét cao, tối ưu pin, bảo mật và kích thước siêu gọn**.

### Công nghệ & Kiến trúc
- **Ngôn ngữ & UI:** 100% Kotlin · Jetpack Compose (Material 3) · kiến trúc đơn module chia theo tính năng (`app/`, `core/`, `data/`, `domain/`, `feature/`, `playback/`, `widget/`), không import chéo giữa các `feature/*`.
- **Âm thanh & Media:** AndroidX Media3 ExoPlayer (`MediaLibraryService`), lớp DSP `ForwardingAudioSink` tùy biến, ReplayGain qua volume, `AudioOutputInspector` giám sát đường ra USB DAC & Bluetooth theo thời gian thực.
- **Dữ liệu & Ảnh bìa:** Room `v9` (xuất schema + unit test toàn bộ chuỗi migration + khóa `stableKey` đa volume + giao dịch `@Transaction` nguyên tử), tách riêng Preferences DataStore (tách snapshot phát nhạc khỏi flow cài đặt), Coil 3 kết hợp `EmbeddedCoverArtFetcher` chỉ-đọc 3 tầng và `AlbumAmbientColorExtractor` thuần Kotlin lấy mẫu `36×36`.
- **Kích thước tối giản:** Không cài bất kỳ SDK quảng cáo/tracking/mạng nặng nào (dùng `HttpURLConnection` chuẩn chỉ cho tìm lời bài hát opt-in); APK release bật R8 + shrinkResources chỉ **`3.50 MB`**.

### Các bài toán kỹ thuật nổi bật đã giải quyết

| Mảng | Bài toán & Giải pháp kỹ thuật |
|---|---|
| **DSP 64-bit & Crossfade trên Audio Thread** | Kiểm tra bytecode `DefaultAudioSink.configure()` của Media3 cho thấy chế độ `PCM_FLOAT` bỏ qua toàn bộ `AudioProcessor`. Xây dựng `EqualizerAudioSink` bọc `ForwardingAudioSink` với bộ lọc **Biquad IIR Direct Form II Transposed tính nội bộ 64-bit `Double`**, trộn Mono, cân bằng L/R và **ramp Crossfade Dual-Deck từng mẫu PCM** (thuần Kotlin, không khóa luồng, chạy trên `16/24/32-bit` & float `44.1–192 kHz`), ramp 5 ms chống tiếng "tách", giữ pha gapless và bypass bit-exact khi tắt. |
| **Điều phối USB-C DAC Android 14+** | Xây dựng `AudioOutputInspector`, `UsbMixerFormatSelector` và `PlayerRecreateCoordinator` để tự khớp `AudioMixerAttributes` theo tần số gốc của từng bài (`44.1–192 kHz`), phân tách thông minh đường `PCM_FLOAT` (24/32-bit) và integer `PCM 16-bit` kèm cơ chế fallback an toàn khi khởi tạo integer lỗi. |
| **Độ mượt tần số quét cao không recompose** | Tự động yêu cầu tần số quét gốc cao nhất của màn hình qua `preferredDisplayModeId` (không khóa giới hạn fps). Toàn bộ chuyển động theo tay cuộn (`BrowserHeader`), trượt bìa album (`NowPlayingScreen`), kéo sóng âm (`WaveformSeekBar`) và thanh tiến độ (`MiniPlayerBar`) chạy hoàn toàn ở pha **Layout / Draw / RenderThread (`graphicsLayer`, `layout`, `drawWithCache`)**. Báo cáo Compose Compiler xác nhận **`0` composable restartable không thể skip** (`544` tổng số) và **`100%` lambda memoize (`719/719`)**. |
| **Tối ưu pin tắt màn hình & bộ nhớ** | Bọc toàn bộ vòng lặp ticker UI trong `repeatOnLifecycle(Lifecycle.State.STARTED)` (loại bỏ ~14.400 lần đánh thức Binder IPC/giờ khi tắt màn hình). Tối ưu `PlaybackSleepTimerBridge` ngủ thẳng tới cửa sổ fade 5 giây (0 đánh thức định kỳ). Giới hạn kích thước giải mã ảnh bìa & bộ đệm cuộn. |
| **Bảo mật & Toàn vẹn dữ liệu** | Tách action điều khiển widget sang `NicheeWidgetActionReceiver` (`exported="false"`). Áp dụng `MediaCallerAccessPolicy` trên `MediaLibraryService` chặn app ngoài không tin cậy duyệt thư viện hoặc truyền URI tùy ý vào ExoPlayer, đồng thời giữ nguyên điều khiển cơ bản cho hệ thống, Bluetooth và Android Auto. Khóa bài hát ổn định `stableKey` chống mất dữ liệu khi MediaStore đổi ID. |
| **Hiệu năng ở quy mô lớn** | Gom cập nhật quét thư viện trong 1 Room `@Transaction` (giảm ~20 lần phát lại toàn bảng xuống `1`), giới hạn cửa sổ lưu hàng đợi 500 bài (`~200 KB → ≤ 3 KB`), đường nhanh pure-ASCII cho tìm kiếm và lọc tiền tố thư mục cho Android Auto. |

### Số liệu đo thực tế & Hệ thống kiểm thử tự động

Đo trên thiết bị thật **Android API 37** (**120 Hz**, bản release R8, **3.550 bài thật**) và bộ micro-benchmark JVM (**20.000 bài tổng hợp**, `PerformanceBaselineBenchmarkTest`):

- **Khởi động nguội (`TTID = TTFD` qua `ReportDrawnWhen`):** trung vị **`130 ms`** (khởi động ấm **`45.0 ms`**).
- **Cuộn 120 Hz (`gfxinfo`):** **`0.00%`** khung trễ (`0/1.440`, p90 **`6 ms`**, GPU p99 **`3 ms`**), `0` Missed Vsync, `0` Slow bitmap uploads.
- **Bộ nhớ cuộn (`meminfo` Total PSS, 1 lượt đo trước/sau đợt audit M19):** giảm từ **`267.5 → 178.0 MB` (`-33.5%`, Graphics `-49.8%`, Native `-48.9%`)** nhờ nén ảnh bìa FLAC `> 256 KB` xuống `≤ 1024 px` JPEG 90 và khởi tạo lười chỉ mục Tìm kiếm / cây thư mục Settings.
- **Pipeline 20.000 bài (JVM):** mở album Android Auto **`1.51 ms`**, cây thư mục **`4.99 ms`**, tìm kiếm nguội **`8.31 ms`**, dựng chỉ mục **`12.42 ms`**.
- **Kiểm thử & CI tự động:** **236 unit test JVM** (toán DSP, Crossfade LUT 64-bit, chống click/bypass, Room migrations `v1→v9`, parser CUE/M3U/LRC, chính sách truy cập & chống chèn URI, xuất chẩn đoán bảo mật, coroutine bridges) + **9 Compose UI Test đa kích thước** (điện thoại dọc, chia đôi màn hình, ngang kèm thanh `A–Z`, máy tính bảng) + GitHub Actions CI chạy `ktlintCheck`, `testDebugUnitTest`, `lintDebug` (`UnusedResources`), `lintVitalRelease` và `assembleRelease`.

Tài liệu kỹ thuật chi tiết: [ARCHITECTURE.md](docs/ARCHITECTURE.md) · [DECISIONS.md](docs/DECISIONS.md) · [PERF_BASELINE.md](docs/PERF_BASELINE.md)

---

## ⬇️ Tải về

1. Vào trang [**Bản mới nhất**](https://github.com/namtit2932k/nichee/releases/latest) và tải tệp `.apk` (có kèm mã kiểm tra SHA-256).
2. Chạm vào tệp vừa tải trên thiết bị Android (**Android 7.0 trở lên**) để cài đặt.
3. Cấp quyền đọc nhạc khi ứng dụng hỏi. nichee chỉ đọc, không sửa hay xóa tệp.
4. Trên các máy có chế độ tiết kiệm pin gắt, đặt **Pin > Không hạn chế** cho nichee để phát nền lâu không bị ngắt.

---

<details>
<summary>🛠️ <b>Tự build & chạy kiểm thử từ mã nguồn</b></summary>

Yêu cầu JDK 17+ và Android SDK (`compileSdk = 37.2`, `minSdk = 24`, `targetSdk = 37`).

```bash
# Kiểm tra style, 236 unit test, Android Lint (gồm UnusedResources) và build release R8
./gradlew ktlintCheck testDebugUnitTest lintDebug lintVitalRelease assembleRelease

# Chạy bộ Compose UI Test đa kích thước màn hình (trên emulator / thiết bị debug)
./gradlew connectedDebugAndroidTest
```

</details>

---

## 📄 Giấy phép

Mã nguồn mở theo giấy phép [MIT](LICENSE) — Copyright (c) sickyturtlez.
