# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`T-35`** — task đầu tiên của **`M13`**: hỗ trợ Album 1 tệp FLAC + `.cue` trên Room `v7` (`MIGRATION_6_7`, `7.json`, thêm `sourceMediaId`/`clipStartMs`/`clipEndMs`), đọc ưu tiên Vorbis `CUESHEET` → sidecar `.cue` (`MediaStore.Files`, không thêm quyền) → FLAC binary block 5, bộ parser `CueSheetParser` thuần Kotlin (`INDEX 00/01`, Unicode, chống tách nhầm EAC multi-file), phát từng bài ảo bằng `MediaItem.ClippingConfiguration` + album ReplayGain không cắt file gốc; phát hành **`v1.8.0`** trên GitHub với APK **`3.31 MB`**, **151/151 unit test pass**, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trực tiếp nâng cấp cài đè Room `v6 → v7` & quét thư viện thực tế trên thiết bị thật)
- Trạng thái hiện tại:
  - `M0`–`M12` và `T-35` (`M13`) đã hoàn tất (`v1.8.0`); GitHub Actions CI hoạt động tự động.
  - Room DB hiện ở **`v7`** (có schema xuất đầy đủ `5.json`, `6.json`, `7.json`), toàn bộ dữ liệu bền vững (`track_overrides`, `lyrics`, `playlist_tracks`) đều khóa theo `stableKey` (hỗ trợ cả bài ảo `#cue:nn`).
- Việc tiếp theo khi quay lại (tiếp tục **`M13: Định dạng & Quản lý thư viện chuyên sâu — v1.8.x`** trong `docs/ROADMAP.md`):
  1. **`T-36` (`v1.8.1`):** Ảnh bìa thư mục (`cover.jpg` / `folder.jpg` / `front.png`, spike `contentResolver.loadThumbnail` trước trên máy thật; chỉ hỏi thêm `READ_MEDIA_IMAGES` nếu không đủ; cache bìa theo album giữ cuộn mượt 120fps).
  2. **`T-37` (`v1.8.2`):** Lịch sử & Thống kê nghe 100% offline (`Recently Played`, `Most Played`, `Recently Added`, khóa theo `stableKey`, ngưỡng 30 giây hoặc 50% bài, có nút xoá lịch sử).
  3. **`T-38` (`v1.8.3`):** Sao lưu & Khôi phục JSON (`CreateDocument` / `OpenDocument`, schema version, 1 transaction nguyên tử, không chứa thông tin thiết bị).
- APK mới nhất đã phát hành:
  - Release ký riêng (đã cài trên thiết bị thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.8.0-release.apk` (`versionCode = 45`, `versionName = "1.8.0"`, `3.31 MB`).
  - Debug: `dist/nichee-v1.8.0-debug.apk`.
