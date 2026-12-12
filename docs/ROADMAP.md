# Roadmap
Trạng thái: TODO / DOING / REVIEW / DONE. Mỗi milestone kết thúc bằng một APK.

## M0: Khung dự án (v0.0.x)
- [x] T-00 DONE Chạy skill `setup-env`. NT: `.\gradlew --version` và `adb devices` chạy được, thấy điện thoại.
- [x] T-01 REVIEW Tạo project, cấu trúc package, version catalog, keystore debug, `.gitignore`, git init. Nghiệm thu: APK cài được, mở ra màn trống đúng theme tối. (CHƯA TEST TRÊN MÁY THẬT: `adb install` bị `INSTALL_FAILED_USER_RESTRICTED`; đã xác minh bằng `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `android preview render`.)

## M1: Nghe được FLAC (v0.1.x)
- [x] T-02 REVIEW Xin quyền, quét MediaStore, lưu Room. NT: số bài trong Modern khớp với số file (tham chiếu 312). (CHƯA TEST TRÊN MÁY THẬT; đã pass unit test `PathNormalizerTest`, `FlacHeaderParserTest`, `lintDebug`, `assembleDebug`.)
- [x] T-03 REVIEW PlaybackService + MediaSession, float output, danh sách bài phẳng tạm thời. NT: phát FLAC 16 và 24-bit, điều khiển từ lockscreen, tắt màn hình 15 phút không ngắt. (CHƯA TEST TRÊN MÁY THẬT; đã pass `ReplayGainCalculatorTest`, `lintDebug`, `assembleDebug`.)

## M2: Duyệt thư mục (v0.2.x)
- [x] T-04 REVIEW `FolderAlbumGrouper` + unit test cho đủ 8 quy tắc trong PROJECT.md. (Pass `FolderAlbumGrouperTest` đủ 8 quy tắc + Tree mode + benchmark 10.000 bài.)
- [x] T-05 REVIEW Màn thư mục gốc, màn gộp album, màn album, nút ↑. NT: bấm Modern thấy ngay 3 album Black Country, New Road theo thứ tự 2022, 2023, 2025. (CHƯA TEST TRÊN MÁY THẬT; pass unit test, lint, build.)

## M3: Giao diện (v0.3.x)
- [x] T-06 REVIEW Header ảnh bìa + chip, danh sách, bottom bar. (CHƯA TEST TRÊN MÁY THẬT; pass lint & build.)
- [x] T-07 REVIEW Mini player, Now Playing, dòng thông tin kỹ thuật. (CHƯA TEST TRÊN MÁY THẬT; pass lint & build.)

## M4: Hoàn thiện v1 (v0.4.x)
- [x] T-08 REVIEW Queue, shuffle, repeat, nhớ vị trí. (CHƯA TEST TRÊN MÁY THẬT; pass lint & build.)
- [x] T-09 REVIEW Tìm kiếm. (CHƯA TEST TRÊN MÁY THẬT; pass `LibrarySearchEngineTest` + 10k benchmark, lint, build.)
- [x] T-10 REVIEW ReplayGain (track/album). (CHƯA TEST TRÊN MÁY THẬT; pass `ReplayGainCalculatorTest`, lint, build.)
- [ ] T-11 TODO Kiểm tra gapless và đường ra audio trên máy thật, ghi kết quả.
- [x] T-12 REVIEW Hiệu năng với thư viện lớn. (Đã có `LazyColumn` key ổn định, xử lý gộp/tìm kiếm trên `Dispatchers.Default`, Room cache mở tức thì, benchmark 10.000 bài trong `FolderAlbumGrouperTest` & `LibrarySearchEngineTest` pass; CHƯA TEST TRÊN MÁY THẬT.)

## M5: Đường ra âm thanh (v0.5.x)
- [ ] T-13 TODO Spike: in ra định dạng USB DAC và điện thoại hỗ trợ trên máy thật. NT: ghi kết quả vào DECISIONS, đề xuất làm hay không. (Đã tích hợp sẵn danh sách `getSupportedMixerAttributes` trong màn Menu & Đường ra âm thanh để đọc trực tiếp trên máy thật.)
- [ ] T-14 TODO Bit-perfect USB (nếu T-13 khả thi), màn thông tin đường ra. NT: `dumpsys media.audio_flinger` khớp sample rate của file 44.1 và 96 kHz. (Đã có sẵn màn thông tin đường ra + công tắc Bit-perfect Android 14+ mặc định tắt; chờ xác minh `audio_flinger` trên máy thật.)
- [ ] T-15 TODO Ma trận test: DAC, tai nghe dây, Bluetooth; emulator API 24, 29, 34, 37 và một tablet.

## Sau v1
EQ (spike trước), driver USB riêng, waveform, playlist.

## Bugs
(chưa có)
