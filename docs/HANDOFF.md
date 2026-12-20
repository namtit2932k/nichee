# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (phát hành **`v1.7.4`** đánh bóng `M12`: sửa triệt để dải vuốt mép trái `DismissibleOverlaySheet` đè lên nút Sleep Timer ở góc trái trên `NowPlayingScreen`, thêm viên thuốc đếm ngược trực tiếp dùng số `tnum` trượt nở/thu gọn mượt ngay cạnh biểu tượng mặt trăng trên thanh trên Now Playing, và thiết kế lại toàn diện hộp thoại bánh xe `Custom` với nền tối sạch, dòng `Stops in ...`, dấu `:` giữa `Giờ : Phút : Giây`, viền chọn tinh tế và gradient mờ mép trên/dưới; phát hành **`v1.7.4`** trên GitHub với APK **`3.31 MB`**, **144/144 unit test pass**, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trực tiếp trên thiết bị thật)
- Trạng thái hiện tại:
  - `M0`–`M12` đã hoàn tất trọn vẹn (`v1.7.4`); GitHub Actions CI hoạt động tự động.
  - Room DB hiện ở **`v6`** (có schema xuất đầy đủ `5.json`, `6.json`), toàn bộ dữ liệu bền vững (`track_overrides`, `lyrics`, `playlist_tracks`) đều khóa theo `stableKey`.
- Việc tiếp theo khi quay lại (bắt đầu **`M13: Định dạng & Quản lý thư viện chuyên sâu — v1.8.x`** trong `docs/ROADMAP.md`):
  1. **`T-35` (`v1.8.0`):** Album 1 file FLAC + `.cue` (ưu tiên đọc `CUESHEET` nhúng trong tag FLAC trước, sau đó đọc file `.cue` cạnh file nhạc theo `B-02`/`D-12`; dùng `MediaItem.ClippingConfiguration` + album ReplayGain, không cắt file gốc).
  2. **`T-36` (`v1.8.1`):** Ảnh bìa thư mục (`cover.jpg` / `folder.jpg` / `front.png`, spike `contentResolver.loadThumbnail` trước trên máy thật).
  3. **`T-37` (`v1.8.2`):** Lịch sử & Thống kê nghe 100% offline (`Recently Played`, `Most Played`, `Recently Added`, khóa theo `stableKey`).
  4. **`T-38` (`v1.8.3`):** Sao lưu & Khôi phục JSON (`CreateDocument` / `OpenDocument`, schema version, 1 transaction nguyên tử).
- APK mới nhất đã phát hành:
  - Release ký riêng (đã cài trên thiết bị thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.7.4-release.apk` (`versionCode = 41`, `versionName = "1.7.4"`, `3.31 MB`).
  - Debug: `dist/nichee-v1.7.4-debug.apk`.
