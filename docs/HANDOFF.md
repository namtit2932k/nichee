# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`T-33`** trong **`M12`**: Hẹn giờ tắt nhạc `Sleep Timer` chạy trực tiếp trong `PlaybackService` với `15 / 30 / 45 / 60 phút`, `End of current song`, `End of current album` theo `Player.Listener`; fade-out 5 giây nhân đúng ReplayGain & khôi phục ngay khi tạm dừng/huỷ, tự bỏ fade-out khi USB-C DAC đang giữ chất lượng gốc theo `D-11`; 2 điểm truy cập đồng bộ `NowPlayingScreen` top-left & `Settings → Misc` dùng chung `SleepTimerSheet`; phát hành **`v1.7.1`** trên GitHub với APK **`3.28 MB`**, **138/138 unit test pass**, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trực tiếp trên thiết bị thật)
- Trạng thái hiện tại:
  - `M0`–`M11.5`, `T-32` (`v1.7.0`), và `T-33` (`v1.7.1`) đã hoàn tất; GitHub Actions CI hoạt động tự động.
  - Room DB hiện ở **`v6`** (có schema xuất đầy đủ `5.json`, `6.json`), toàn bộ dữ liệu bền vững (`track_overrides`, `lyrics`, `playlist_tracks`) đều khóa theo `stableKey`.
- Việc tiếp theo khi quay lại (hoàn tất **`M12: Tiện ích nghe hàng ngày — v1.7.x`** trong `docs/ROADMAP.md`):
  1. **`T-34` (`v1.7.2`):** Widget màn hình chính bằng `RemoteViews` thuần (thu nhỏ ảnh bìa tránh giới hạn binder, tên bài/nghệ sĩ, Play/Pause/Prev/Next, không giữ service chạy khi không phát; bỏ Quick Settings Tile theo `D-11`), sau đó dành 1 đợt dùng thực tế & tinh chỉnh trước khi sang `M13`.
  2. **`M13` (`v1.8.x`):** `T-35` FLAC + `.cue`, `T-36` ảnh bìa thư mục, `T-37` lịch sử nghe offline, `T-38` sao lưu/khôi phục JSON.
- APK mới nhất đã phát hành:
  - Release ký riêng (đã cài trên thiết bị thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.7.1-release.apk` (`versionCode = 38`, `versionName = "1.7.1"`, `3.28 MB`).
  - Debug: `dist/nichee-v1.7.1-debug.apk`.
