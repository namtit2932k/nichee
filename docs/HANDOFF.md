# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (phát hành **`v1.7.7`**: sửa dứt điểm lỗi nguồn lời chạy từng chữ `NetEase YRC` do endpoint `/api/search/get/web` bị mã hoá & `/api/song/lyric` cũ không trả `yrc` — chuyển sang `api/search/get` + `interface.music.163.com/api/song/lyric/v1`; bỏ mũi tên `^` ở nút `Lyrics` màn hình dọc và giữ nguyên ở màn xoay ngang; `145/145` unit test pass, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trực tiếp trên thiết bị thật đang cắm USB-C DAC + xác minh tìm ra kết quả `Word-synced` live trên máy & phát hành `Latest` trên GitHub)
- Trạng thái hiện tại:
  - `M0`–`M12` đã hoàn tất trọn vẹn (`v1.7.7`); GitHub Actions CI hoạt động tự động.
  - Room DB hiện ở **`v6`** (có schema xuất đầy đủ `5.json`, `6.json`), toàn bộ dữ liệu bền vững (`track_overrides`, `lyrics`, `playlist_tracks`) đều khóa theo `stableKey`.
- Việc tiếp theo khi quay lại (bắt đầu **`M13: Định dạng & Quản lý thư viện chuyên sâu — v1.8.x`** trong `docs/ROADMAP.md`):
  1. **`T-35` (`v1.8.0`):** Album 1 file FLAC + `.cue` (ưu tiên đọc `CUESHEET` nhúng trong tag FLAC trước, sau đó đọc file `.cue` cạnh file nhạc theo `B-02`/`D-12`; dùng `MediaItem.ClippingConfiguration` + album ReplayGain, không cắt file gốc).
  2. **`T-36` (`v1.8.1`):** Ảnh bìa thư mục (`cover.jpg` / `folder.jpg` / `front.png`, spike `contentResolver.loadThumbnail` trước trên máy thật).
  3. **`T-37` (`v1.8.2`):** Lịch sử & Thống kê nghe 100% offline (`Recently Played`, `Most Played`, `Recently Added`, khóa theo `stableKey`).
  4. **`T-38` (`v1.8.3`):** Sao lưu & Khôi phục JSON (`CreateDocument` / `OpenDocument`, schema version, 1 transaction nguyên tử).
- APK mới nhất đã phát hành:
  - Release ký riêng (đã cài trên thiết bị thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.7.7-release.apk` (`versionCode = 44`, `versionName = "1.7.7"`, `3.31 MB`).
  - Debug: `dist/nichee-v1.7.7-debug.apk`.
