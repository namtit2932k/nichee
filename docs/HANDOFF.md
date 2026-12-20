# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`T-36`** trong **`M13`**: hỗ trợ ảnh bìa thư mục theo chuỗi 3 tầng chỉ đọc không xin thêm quyền `READ_MEDIA_IMAGES` (`D-13`: ảnh nhúng → `ContentResolver.loadThumbnail` API 29+ → `FolderCoverMatcher` thuần Kotlin ưu tiên `cover.*` → `folder.*` → `front.*` → `album*.*` → `*_cover.*`, hỗ trợ thư mục cha cho album nhiều đĩa `CD1`/`DISC 01`, loại tệp ẩn/`.thumbnails`, tự thu gọn tối đa `768 px` lưu Coil `DiskCache` theo album + cache LRU thư mục giữ 120fps, đồng bộ `WidgetArtworkLoader` và tự làm mới negative cache khi Quét lại thư viện); phát hành **`v1.8.1`** trên GitHub với APK **`3.31 MB`**, **157/157 unit test pass**, 0 warning, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trực tiếp trên thiết bị thật)
- Trạng thái hiện tại:
  - `M0`–`M12`, `T-35` và `T-36` (`M13`) đã hoàn tất (`v1.8.1`); GitHub Actions CI hoạt động tự động.
  - Room DB hiện ở **`v7`** (có schema xuất đầy đủ `5.json`, `6.json`, `7.json`), toàn bộ dữ liệu bền vững (`track_overrides`, `lyrics`, `playlist_tracks`) đều khóa theo `stableKey` (hỗ trợ cả bài ảo `#cue:nn`).
- Việc tiếp theo khi quay lại (tiếp tục **`M13: Định dạng & Quản lý thư viện chuyên sâu — v1.8.x`** trong `docs/ROADMAP.md`):
  1. **`T-37` (`v1.8.2`):** Lịch sử & Thống kê nghe 100% offline (`Recently Played`, `Most Played`, `Recently Added`, khóa theo `stableKey`, ngưỡng 30 giây hoặc 50% bài, có nút xoá lịch sử).
  2. **`T-38` (`v1.8.3`):** Sao lưu & Khôi phục JSON (`CreateDocument` / `OpenDocument`, schema version, 1 transaction nguyên tử, không chứa thông tin thiết bị).
- APK mới nhất đã phát hành:
  - Release ký riêng (đã cài trên thiết bị thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.8.1-release.apk` (`versionCode = 46`, `versionName = "1.8.1"`, `3.31 MB`).
  - Debug: `dist/nichee-v1.8.1-debug.apk`.
