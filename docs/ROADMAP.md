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
- [x] T-05 REVIEW Màn thư mục gốc, màn gộp album, màn album, nút ↑. NT: bấm Modern thấy ngay 3 album Black Country, New Road theo thứ tự 2022, 2023, 2025. (Đã kiểm chứng trên Xiaomi 17T Pro: mở gốc Music thấy đúng cây thư mục, vào Modern gộp album mượt, nhớ vị trí cuộn.)

## M3: Giao diện (v0.3.x)
- [x] T-06 DONE Header ảnh bìa + chip, danh sách, bottom bar. (Đã kiểm chứng trên Xiaomi 17T Pro, vá khoảng cách header thu gọn ở `v0.4.1`.)
- [x] T-07 DONE Mini player, Now Playing, dòng thông tin kỹ thuật. (Đã kiểm chứng trên Xiaomi 17T Pro: Mini Player, Now Playing, ảnh bìa nhúng và dòng `FLAC · 16 bit · 44.1 kHz · 792 kbps` hiển thị chính xác.)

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
