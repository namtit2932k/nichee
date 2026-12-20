# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (đánh bóng giao diện **`History`** & đồng bộ thời gian nghe trực tiếp ở **`v1.8.4`**: bỏ thẻ hero phía trên, bỏ viền thẻ thống kê sang nền gradient cam trầm, đồng bộ `Listening time` nhảy giây trực tiếp theo `Now Playing` qua `LiveListeningSession` không recompose danh sách bài, nới rộng khoảng cách quanh `Quick filters`, và đẩy chip `History` xuống cuối sau `Years`; phát hành **`v1.8.4`** trên GitHub với APK **`3.38 MB`**, **167/167 unit test pass**, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trực tiếp trên thiết bị thật)
- Trạng thái hiện tại:
  - **`M0`–`M13` đã hoàn tất 100%** (`v1.8.4`); GitHub Actions CI hoạt động tự động.
  - Room DB hiện ở **`v8`** (có schema xuất đầy đủ `5.json`–`8.json`), toàn bộ dữ liệu bền vững (`track_overrides`, `lyrics`, `playlist_tracks`, `play_history`) đều khóa theo `stableKey` và sao lưu/khôi phục trọn vẹn qua JSON offline.
- Việc tiếp theo khi quay lại (bắt đầu **`M14: Độ bền, Đa thiết bị & Tự động hoá kiểm thử — v1.9.x – v2.0`** trong `docs/ROADMAP.md`):
  1. **`T-39`:** Hoàn thiện ma trận tương thích (emulator API 24 / 29 / 34 và **Android Auto** — nâng `MediaSessionService` sang `MediaLibraryService`, kiểm thử trên Desktop Head Unit).
  2. **`T-40`:** Spike đường ra integer PCM 24/32-bit & USB (`D-11`): đánh giá custom `AudioSink` ghi thẳng `AudioTrack` (`ENCODING_PCM_24BIT_PACKED` / `ENCODING_PCM_32BIT`, API 31+) và xuất kết quả đo vào `docs/DECISIONS.md`.
  3. **`T-41`:** Compose UI Test đa kích thước màn hình trên emulator.
- APK mới nhất đã phát hành:
  - Release ký riêng (đã cài trên thiết bị thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.8.4-release.apk` (`versionCode = 49`, `versionName = "1.8.4"`, `3.38 MB`).
  - Debug: `dist/nichee-v1.8.4-debug.apk`.
