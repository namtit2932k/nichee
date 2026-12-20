# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`T-43`** — task cuối cùng của **`M11.5`**: thêm `Track.stableKey`, nâng cấp Room DB `v4 → v5` (`MIGRATION_4_5`) chuyển `track_overrides` & `lyrics` sang khóa chính `stableKey`, bật `exportSchema = true` (`5.json`), bổ sung `TrackStableKeyAndMigrationTest` + giả lập đổi MediaStore ID; phát hành **`v1.6.11`** trên GitHub với APK **`3.22 MB`**, **130/130 unit test pass**, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trực tiếp nâng cấp `v4 → v5` trên thiết bị thật không lỗi)
- Trạng thái hiện tại:
  - Toàn bộ **`M0`–`M11` và `M11.5`** (`T-42`, `T-43`, `T-44`, `T-45`, `T-46`, `T-47`) đã hoàn tất 100%; GitHub Actions CI xanh, toàn bộ bug `B-01`–`B-11` đã xử lý (riêng `B-07` gom vào spike `T-40`).
  - Nền tảng dữ liệu bền vững đã khoá chuẩn theo `stableKey` (`Room v5`, `app/schemas/.../5.json`), sẵn sàng xây tiếp `M12`–`M14` không lo vỡ dữ liệu khi đổi MediaStore ID.
- Việc tiếp theo khi quay lại (bắt đầu **`M12: Tiện ích nghe hàng ngày — v1.7.x`** trong `docs/ROADMAP.md`):
  1. **`T-32` (`v1.7.0`):** Playlist nội bộ (Room `v6`, tham chiếu bài bằng `stableKey`) + nhập `.m3u/.m3u8` qua `ACTION_OPEN_DOCUMENT` (chỉ đọc, đánh dấu bài thiếu rõ ràng).
  2. **`T-33` (`v1.7.1`):** Hẹn giờ tắt nhạc (`Sleep Timer`) trong `PlaybackService` (`15/30/45/60 phút`, hết bài, hết album; fade-out 5 giây nhân đúng ReplayGain, bỏ fade-out khi USB DAC giữ chất lượng gốc theo `D-11`).
  3. **`T-34` (`v1.7.2`):** Widget màn hình chính bằng `RemoteViews` thuần (bỏ Quick Settings Tile theo `D-11`), sau đó dành 1 đợt dùng thực tế & tinh chỉnh.
- APK mới nhất đã phát hành:
  - Release ký riêng (đã cài trên thiết bị thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.6.11-release.apk` (`versionCode = 36`, `versionName = "1.6.11"`, `3.22 MB`).
  - Debug: `dist/nichee-v1.6.11-debug.apk`.
