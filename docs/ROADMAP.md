# Roadmap
Trạng thái: TODO / DOING / REVIEW / DONE. Mỗi milestone kết thúc bằng một APK.

## M0: Khung dự án (v0.0.x)
- [x] T-00 DONE Chạy skill `setup-env`. NT: `.\gradlew --version` và `adb devices` chạy được, thấy điện thoại.
- [x] T-01 DONE Tạo project, cấu trúc package, version catalog, keystore debug, `.gitignore`, git init. Nghiệm thu: APK cài được, mở ra màn trống đúng theme tối. (Đã cài và chạy trên Xiaomi 17T Pro.)

## M1: Nghe được FLAC (v0.1.x)
- [x] T-02 DONE Xin quyền, quét MediaStore, lưu Room. NT: số bài trong Modern khớp với số file (tham chiếu 312). (Đã kiểm chứng trên Xiaomi 17T Pro: Modern = 312, Classic = 481, Prog = 804, Game OST = 1448, tổng 3.537 bài.)
- [x] T-03 REVIEW PlaybackService + MediaSession, float output, danh sách bài phẳng tạm thời. NT: phát FLAC 16 và 24-bit, điều khiển từ lockscreen, tắt màn hình 15 phút không ngắt. (Đã kiểm chứng trên Xiaomi 17T Pro: phát FLAC ổn định không crash, `dumpsys media.audio_flinger` xác nhận track xuất `AUDIO_FORMAT_PCM_FLOAT` (0x5); còn cần user test tắt màn hình 15 phút + lockscreen.)

## M2: Duyệt thư mục (v0.2.x)
- [x] T-04 DONE `FolderAlbumGrouper` + unit test cho đủ 8 quy tắc trong PROJECT.md.
- [x] T-05 DONE Màn thư mục gốc, màn gộp album, màn album, nút ↑. NT: bấm Modern thấy ngay 3 album Black Country, New Road theo thứ tự 2022, 2023, 2025. (Đã xác minh ảnh chụp trên Xiaomi 17T Pro: BCNR `2022` 10 bài 58:51 → `2023` 9 bài 47:00 → `2025` 11 bài 52:15; menu `⋮` chuyển Cây thư mục ↔ Gộp album mượt; nút `↑` giữ vị trí cuộn.)

## M3: Giao diện (v0.3.x)
- [x] T-06 DONE Header ảnh bìa + chip, danh sách, bottom bar. (Đã xác minh trên Xiaomi 17T Pro cả màn dọc và xoay ngang; vá khoảng cách header thu gọn ở `v0.4.1`.)
- [x] T-07 DONE Mini player, Now Playing, dòng thông tin kỹ thuật. (Đã xác minh trên Xiaomi 17T Pro với cả 16-bit/44.1 kHz và 24-bit/192 kHz FLAC, xoay ngang cân đối.)

## M4: Hoàn thiện v1 (v0.4.x)
- [x] T-08 DONE Queue, shuffle, repeat, nhớ vị trí. (Đã xác minh trên Xiaomi 17T Pro: QueueBottomSheet 312 bài, mở lạnh lần 2 tự khôi phục đúng bài nghe dở ở trạng thái tạm dừng.)
- [x] T-09 DONE Tìm kiếm. (Đã xác minh trên Xiaomi 17T Pro + nâng cấp tìm kiếm bỏ dấu tiếng Việt/Unicode và tự ẩn bàn phím ở `v0.4.3`.)
- [x] T-10 REVIEW ReplayGain (track/album). (Pass `ReplayGainCalculatorTest`, UI chọn Tắt/Track/Album trên máy thật hoạt động; 58 bài trong máy có tag ReplayGain.)
- [x] T-11 REVIEW Kiểm tra gapless và đường ra audio trên máy thật, ghi kết quả. (Đã xác minh trên Xiaomi 17T Pro: FLAC 16-bit/44.1 kHz và 24-bit/192 kHz xuất đúng `AUDIO_FORMAT_PCM_FLOAT` (0x5) ở 44100/192000 Hz vào HAL 32-bit, chuyển bài tự động không crash; còn cần user nghe kiểm chứng thêm 15 phút tắt màn hình + lockscreen trên HyperOS.)
- [x] T-12 DONE Hiệu năng với thư viện lớn. (Mở lạnh lần 2 từ Room 3.537 bài trên Xiaomi 17T Pro đạt **684 ms** < 1 giây; benchmark 10.000 bài pass.)

## M5: Đường ra âm thanh (v0.5.x)
- [x] T-13 DONE Spike: in ra định dạng USB DAC và điện thoại hỗ trợ trên máy thật. NT: ghi kết quả vào DECISIONS, đề xuất làm hay không. (Đã kiểm chứng trực tiếp với `EPZ TP35 Pro` trên Xiaomi 17T Pro qua Wi-Fi ADB: `getSupportedMixerAttributes()` trả về 18 định dạng duy nhất `PCM 16/24/32-bit` × `44.1/48/88.2/96/176.4/192 kHz`, toàn bộ `MIXER_BEHAVIOR_DEFAULT` khớp với `mixerBehaviors: 0` của cổng `hifi_playback`; đã ghi `DECISIONS.md`.)
- [x] T-14 DONE Bit-perfect USB (nếu T-13 khả thi), màn thông tin đường ra. NT: `dumpsys media.audio_flinger` khớp sample rate của file 44.1 và 96 kHz. (Đã kiểm chứng trực tiếp trên `EPZ TP35 Pro` + `Truthear Pure` với `v0.5.1`: bật công tắc kích hoạt luồng USB HAL riêng khớp chuẩn `44100 Hz / PCM 16-bit` cho AC/DC 16/44.1, `96000 Hz / PCM 24-bit` cho Bon Jovi 24/96, và `192000 Hz / PCM 24-bit` cho Eagles 24/192 — không bị resample 48 kHz; tự tắt ReplayGain và hiển thị đúng trạng thái trên màn Đường ra âm thanh.)
- [ ] T-15 DOING Ma trận test: DAC, tai nghe dây, Bluetooth; emulator API 24, 29, 34, 37 và một tablet. (Đã xác minh: **USB DAC `EPZ TP35 Pro` + tai nghe `Truthear Pure`** ở 44.1/96/192 kHz trên Xiaomi 17T Pro API 37, 0 lỗi `NewApi`/`InlinedApi` cho minSdk 24 → compileSdk 37, dựng & kiểm tra preview Tablet `1024×768` + xoay ngang máy thật; còn thiếu test vật lý **Bluetooth** và boot emulator API 24/29/34 do PC chưa bật WHPX/AEHD.)

## M6: Tối ưu & đánh bóng trải nghiệm cốt lõi (v0.6.x)
- [x] T-16 DONE Chống quét lại mỗi lần mở app: kiểm tra `MediaStore.getVersion/getGeneration`, bỏ qua quét (< 5 ms) nếu không đổi, quét ngầm im lặng khi có thay đổi nhỏ, chỉ hiện tiến độ lúc quét lần đầu hoặc khi bấm Quét lại. (Đã xác minh trên Xiaomi 17T Pro: mở lạnh lần 2 đạt **778 ms**, không nháy thanh quét.)
- [x] T-17 DONE Tiêu đề album chuẩn trong chế độ Gộp album: giữ sort theo tên thư mục (tiền tố năm), hiển thị tên album sạch từ tag `ALBUM` (fallback cắt tiền tố năm) kèm năm ở dòng phụ. (Đã xác minh trên Xiaomi 17T Pro: `Ants From Up There` / `2022 · 10 bài | 58:51`, `Live at Bush Hall`, `Forever Howlong`, `Octopus`.)
- [x] T-18 DONE Vuốt xuống thu nhỏ Now Playing có animation mượt + chạm tên album / nút đi tới album để quay thẳng về album đang nghe. (Đã xác minh trên Xiaomi 17T Pro: bấm nút album trên *Think of Me With Kindness* nhảy thẳng về album `Octopus` kèm chip `↑ Prog`.)

## M7: Chế độ duyệt thư viện mở rộng (v0.7.x)
- [x] T-19 DONE Giữ chế độ Thư mục (Gộp album) làm mặc định, thêm chế độ duyệt: Tất cả bài hát, Album, Nghệ sĩ, Thể loại (migration Room `v1 → v2` thêm cột `genre`), Năm. (Pass `LibraryCategoryBuilderTest`, migration `v1 → v2` chạy sạch trên Xiaomi 17T Pro 3.537 bài.)

## M8: Hệ thống Lyrics đồng bộ (v0.8.x)
- [x] T-20 DONE Engine Lyrics 3 tầng (Word-level ELRC/YRC → Line-level LRC → Plain): đọc local `.lrc`/tag FLAC → cache Room (`lyrics`) → LRCLIB + tuỳ chọn NetEase YRC + tìm thủ công; có công tắc mạng trong Menu. (Pass `LyricsParserTest`; đã xác minh thực tế trên Xiaomi 17T Pro: *Gentle Giant – Think of Me With Kindness* tự tải & đồng bộ từng dòng từ LRCLIB và lưu cache offline.)

## M9: Thương hiệu & phát hành GitHub (v1.0.0)
- [x] T-21 DONE Tạo Adaptive App Icon, Banner, trang `README.md` (kèm ảnh chụp máy thật), cấu hình ký Release APK (`v1.0.0` + R8 = 3.92 MB), push lên `https://github.com/namtit2932k/nichee` và chuẩn bị phát hành Release.

## M10: Chỉnh sửa nội bộ & trải nghiệm nâng cao (v1.3.x – v1.4.x)
- [x] T-22 DONE Giao diện Đen chuẩn OLED + chuyển Theme (Sáng/Tối/Theo máy), tối giản nút Shuffle/Repeat, tối ưu ô Search 1 dòng & Lyrics (`v1.3.0` – `v1.3.1`).
- [x] T-23 DONE Chỉnh sửa tên Thư mục, thông tin Album/Bài hát nội bộ trong Room DB `v3` (chỉ đọc file gốc), trình chọn thư mục con 3 trạng thái, cố định vị trí cuộn & header khi Back (`v1.4.0` – `v1.4.2`, đã kiểm thử E2E đủ 5 kịch bản trên Xiaomi 17T Pro).
- [x] T-24 DONE Thanh sóng âm & thanh tiến độ Lyrics chạy mượt 60/120fps khoá pha mềm + tô màu theo từng pixel tại kim giữa + vuốt thoát Now Playing quay thẳng về màn hình trước đó (`v1.4.3`).
- [x] T-25 DONE Giao diện xoay ngang hoàn chỉnh toàn ứng dụng (`NavigationRail`, `BrowserHeader` 1 dòng, `MiniPlayerBar` gọn, `NowPlaying` & `Lyrics` cân đối không bẹp nút) + hiệu ứng chuyển bài & cột sóng âm co giãn chậm rãi mượt kiểu Poweramp (`v1.5.0` – `v1.5.2`).
- [x] T-26 DONE Tối ưu hiệu năng 120Hz toàn ứng dụng (`AsyncImage` downsample + cache bìa theo album, tách `positionState` 250 ms, 0 recompose khi cuộn `BrowserHeader` & trượt `HorizontalPager`, mở khoá max refresh rate) + bấm bài mở thẳng Now Playing không restart bài đang phát (`v1.5.3`).

## Sau v1
EQ (spike trước), driver USB riêng, waveform, playlist.

## Bugs
(chưa có)
