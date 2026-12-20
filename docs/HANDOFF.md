# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`T-34`** và khép lại toàn bộ **`M12`**: Widget màn hình chính bằng `RemoteViews` thuần `NicheeMusicWidgetProvider` với ảnh bìa bo góc thu nhỏ <= `144×144 px` không giữ service khi idle, hỗ trợ Play/Pause/Prev/Next & khôi phục phiên gần nhất; đồng thời bổ sung thông báo + rung khi thêm bài vào playlist, tự đồng bộ nối bài mới vào hàng đợi playlist đang phát, thay *Hết album hiện tại* bằng *Tùy chỉnh thời gian (`1–480` phút)* và sửa bảng trượt `SleepTimerSheet` vuốt đóng mượt 1 nấc; phát hành **`v1.7.2`** trên GitHub với APK **`3.30 MB`**, **144/144 unit test pass**, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trực tiếp trên thiết bị thật)
- Trạng thái hiện tại:
  - `M0`–`M12` đã hoàn tất trọn vẹn (`v1.7.2`); GitHub Actions CI hoạt động tự động.
  - Room DB hiện ở **`v6`** (có schema xuất đầy đủ `5.json`, `6.json`), toàn bộ dữ liệu bền vững (`track_overrides`, `lyrics`, `playlist_tracks`) đều khóa theo `stableKey`.
- Việc tiếp theo khi quay lại (bắt đầu **`M13: Định dạng & Quản lý thư viện chuyên sâu — v1.8.x`** trong `docs/ROADMAP.md`, sau đợt dùng thực tế `M12` nếu có tinh chỉnh thêm):
  1. **`T-35` (`v1.8.0`):** Album 1 file FLAC + `.cue` (ưu tiên đọc `CUESHEET` nhúng trong tag FLAC trước, sau đó đọc file `.cue` cạnh file nhạc theo `B-02`/`D-12`; dùng `MediaItem.ClippingConfiguration` + album ReplayGain, không cắt file gốc).
  2. **`T-36` (`v1.8.1`):** Ảnh bìa thư mục (`cover.jpg` / `folder.jpg` / `front.png`, spike `contentResolver.loadThumbnail` trước trên máy thật).
  3. **`T-37` (`v1.8.2`):** Lịch sử & Thống kê nghe 100% offline (`Recently Played`, `Most Played`, `Recently Added`, khóa theo `stableKey`).
  4. **`T-38` (`v1.8.3`):** Sao lưu & Khôi phục JSON (`CreateDocument` / `OpenDocument`, schema version, 1 transaction nguyên tử).
- APK mới nhất đã phát hành:
  - Release ký riêng (đã cài trên thiết bị thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.7.2-release.apk` (`versionCode = 39`, `versionName = "1.7.2"`, `3.30 MB`).
  - Debug: `dist/nichee-v1.7.2-debug.apk`.
