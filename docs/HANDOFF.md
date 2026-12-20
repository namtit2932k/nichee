# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`T-32`** — task đầu tiên của **`M12`**: Playlist nội bộ trong Room `v6` (`MIGRATION_5_6`, `6.json`) khoá theo `stableKey`, chip duyệt `Playlists`, thêm từ nhấn giữ bài/album và chế độ `Select`, nhập `.m3u/.m3u8` chỉ đọc qua `ACTION_OPEN_DOCUMENT` có báo cáo bài thiếu, đánh dấu bài thiếu không crash; phát hành **`v1.7.0`** trên GitHub với APK **`3.27 MB`**, **134/134 unit test pass**, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trực tiếp nâng cấp `v5 → v6` và tạo/xoá playlist trên thiết bị thật)
- Trạng thái hiện tại:
  - `M0`–`M11.5` và `T-32` (`M12`) đã hoàn tất; GitHub Actions CI hoạt động tự động.
  - Room DB hiện ở **`v6`** (có schema xuất đầy đủ `5.json`, `6.json`), toàn bộ dữ liệu bền vững (`track_overrides`, `lyrics`, `playlist_tracks`) đều khóa theo `stableKey`.
- Việc tiếp theo khi quay lại (tiếp tục **`M12: Tiện ích nghe hàng ngày — v1.7.x`** trong `docs/ROADMAP.md`):
  1. **`T-33` (`v1.7.1`):** Hẹn giờ tắt nhạc (`Sleep Timer`) trong `PlaybackService` (`15/30/45/60 phút`, hết bài hiện tại, hết album hiện tại theo listener chuyển bài; fade-out 5 giây nhân đúng ReplayGain và khôi phục, tự bỏ fade-out khi USB DAC giữ chất lượng gốc theo `D-11`).
  2. **`T-34` (`v1.7.2`):** Widget màn hình chính bằng `RemoteViews` thuần (thu nhỏ ảnh bìa tránh giới hạn binder, Play/Pause/Prev/Next, không giữ service khi không phát; bỏ Quick Settings Tile theo `D-11`), sau đó dành 1 đợt dùng thực tế & tinh chỉnh.
  3. **`M13` (`v1.8.x`):** `T-35` FLAC + `.cue`, `T-36` ảnh bìa thư mục, `T-37` lịch sử nghe offline, `T-38` sao lưu/khôi phục JSON.
- APK mới nhất đã phát hành:
  - Release ký riêng (đã cài trên thiết bị thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.7.0-release.apk` (`versionCode = 37`, `versionName = "1.7.0"`, `3.27 MB`).
  - Debug: `dist/nichee-v1.7.0-debug.apk`.
