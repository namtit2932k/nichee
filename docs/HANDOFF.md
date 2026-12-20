# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`T-41`** — chốt trọn toàn bộ lộ trình **`M0`–`M14`**: bổ sung bộ **Compose UI Test** đa kích thước `ResponsiveLayoutComposeTest` chỉ trong `androidTest`/`debug` (`D-15`, tăng `0 byte` cho APK release), phát hiện và sửa ngay lỗi ẩn nút `Lyrics` trên `NowPlayingScreen` khi chia đôi màn hình điện thoại; phát hành **`v1.9.1`** trên GitHub với APK **`3.39 MB`**, **`172/172` unit test + `7/7` Compose UI Test pass**, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trên cả emulator API 37 lẫn thiết bị thật)
- Trạng thái hiện tại:
  - **Toàn bộ `M0`–`M14` (`T-01`–`T-47`) đã hoàn tất 100%** ở **`v1.9.1`**; GitHub Actions CI hoạt động tự động.
  - Room DB hiện ở **`v8`** (schema `5.json`–`8.json`), dữ liệu bền vững khóa theo `stableKey`, sao lưu/khôi phục JSON offline, hỗ trợ Android Auto (`MediaLibraryService`), FLAC+CUE, ảnh bìa thư mục, EQ 64-bit, lịch sử nghe offline đồng bộ trực tiếp, hẹn giờ tắt nhạc & Widget màn hình chính.
- Backlog tuỳ chọn cho chu kỳ tiếp theo (`docs/ROADMAP.md` mục Backlog):
  1. Kiểm thử thực tế Android Auto trên màn hình xe hơi / Desktop Head Unit.
  2. Rà soát accessibility chuyên sâu (`contentDescription`, vùng chạm tối thiểu `48dp`, kiểm thử TalkBack).
  3. Baseline Profile tối ưu thời gian khởi động lạnh (hỏi duyệt dependency trước khi làm).
  4. Hộp chẩn đoán cục bộ xuất log lỗi 100% offline.
  5. Tách dần các file UI lớn (`EqualizerScreen`, `NowPlayingScreen`, `MenuAndAudioOutputScreen`) khi có task chạm tới.
- APK mới nhất đã phát hành:
  - Release ký riêng (đã cài trên thiết bị thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.9.1-release.apk` (`versionCode = 51`, `versionName = "1.9.1"`, `3.39 MB`).
  - Debug: `dist/nichee-v1.9.1-debug.apk`.
