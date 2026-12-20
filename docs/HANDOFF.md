# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`T-37`** trong **`M13`**: lịch sử & thống kê nghe 100% offline trên Room `v8` (`MIGRATION_7_8`, `8.json`, bảng `play_history` khóa theo `stableKey`, giao dịch an toàn từ API 24), `PlayHistoryTracker` thuần Kotlin trong `PlaybackService` tính đúng ngưỡng `min(30s, 50%)` không polling và không tính nhầm khi tua qua, mục duyệt **`History`** gồm thẻ thống kê gọn + 3 tab `Recently played` / `Most played` / `Recently added`, cùng nút **`Clear listening history`** có xác nhận trong `Settings → Misc` và trên thẻ thống kê; phát hành **`v1.8.2`** trên GitHub với APK **`3.34 MB`**, **163/163 unit test pass**, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trực tiếp nâng cấp cài đè Room `v7 → v8` & giao diện trên thiết bị thật)
- Trạng thái hiện tại:
  - `M0`–`M12` và `T-35`–`T-37` (`M13`) đã hoàn tất (`v1.8.2`); GitHub Actions CI hoạt động tự động.
  - Room DB hiện ở **`v8`** (có schema xuất đầy đủ `5.json`, `6.json`, `7.json`, `8.json`), toàn bộ dữ liệu bền vững (`track_overrides`, `lyrics`, `playlist_tracks`, `play_history`) đều khóa theo `stableKey` (hỗ trợ cả bài ảo `#cue:nn`).
- Việc tiếp theo khi quay lại (task cuối cùng của **`M13: Định dạng & Quản lý thư viện chuyên sâu — v1.8.x`** trong `docs/ROADMAP.md`):
  1. **`T-38` (`v1.8.3`):** Sao lưu & Khôi phục JSON (`CreateDocument` / `OpenDocument` không thêm quyền, chứa tên thư mục đổi, tag chỉnh sửa nội bộ, thư mục ẩn, playlist, lịch sử nghe, preset EQ, cài đặt chính; khóa theo `stableKey`, có schema version, bỏ qua trường lạ, nhập trong 1 transaction nguyên tử và không chứa thông tin thiết bị).
  2. Sau `M13` chuyển sang **`M14`** (`T-39` Android Auto & ma trận API, `T-40` Spike integer PCM 24/32-bit `AudioTrack`, `T-41` Compose UI Test).
- APK mới nhất đã phát hành:
  - Release ký riêng (đã cài trên thiết bị thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.8.2-release.apk` (`versionCode = 47`, `versionName = "1.8.2"`, `3.34 MB`).
  - Debug: `dist/nichee-v1.8.2-debug.apk`.
