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
- [ ] T-13 TODO Spike: in ra định dạng USB DAC và điện thoại hỗ trợ trên máy thật. NT: ghi kết quả vào DECISIONS, đề xuất làm hay không. (Đã tích hợp sẵn danh sách `getSupportedMixerAttributes` trong màn Menu & Đường ra âm thanh để đọc trực tiếp trên máy thật.)
- [ ] T-14 TODO Bit-perfect USB (nếu T-13 khả thi), màn thông tin đường ra. NT: `dumpsys media.audio_flinger` khớp sample rate của file 44.1 và 96 kHz. (Đã có sẵn màn thông tin đường ra + công tắc Bit-perfect Android 14+ mặc định tắt; chờ xác minh `audio_flinger` trên máy thật.)
- [ ] T-15 TODO Ma trận test: DAC, tai nghe dây, Bluetooth; emulator API 24, 29, 34, 37 và một tablet.

## Sau v1
EQ (spike trước), driver USB riêng, waveform, playlist.

## Bugs
(chưa có)
