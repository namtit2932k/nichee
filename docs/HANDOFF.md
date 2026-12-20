# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`T-39`** trong **`M14`**: nâng cấp `PlaybackService` lên `MediaLibraryService` cho **Android Auto** với `automotive_app_desc.xml`, `MEDIA_PLAY_FROM_SEARCH`, cây duyệt thuần Kotlin `AndroidAutoLibraryTree` 4 mục `Recent · Folders · Albums · Playlists`, tìm kiếm offline bỏ dấu & tự mở rộng hàng đợi khi bấm bài; phát hành **`v1.9.0`** trên GitHub với APK **`3.39 MB`**, **172/172 unit test pass**, `lintDebug` & `lintVitalRelease` sạch lỗi, kiểm chứng chạy bản release 0 crash trên cả **emulator API 24 (`minSdk`)** (đã tắt emulator sau test) lẫn **thiết bị thật API 37**; chưa test trực tiếp trên xe / DHU)
- Trạng thái hiện tại:
  - `M0`–`M13` và `T-39` (`M14`) đã hoàn tất (`v1.9.0`); GitHub Actions CI hoạt động tự động.
  - Room DB hiện ở **`v8`** (có schema xuất đầy đủ `5.json`–`8.json`), toàn bộ dữ liệu bền vững (`track_overrides`, `lyrics`, `playlist_tracks`, `play_history`) đều khóa theo `stableKey` và sao lưu/khôi phục trọn vẹn qua JSON offline.
- Việc tiếp theo khi quay lại (tiếp tục **`M14: Độ bền, Đa thiết bị & Tự động hoá kiểm thử — v1.9.x – v2.0`** trong `docs/ROADMAP.md`):
  1. **`T-40`:** Spike đường ra integer PCM 24/32-bit & USB (`D-11`): ưu tiên đánh giá custom `AudioSink` ghi thẳng `AudioTrack` (`ENCODING_PCM_24BIT_PACKED` / `ENCODING_PCM_32BIT`, API 31+) trước; xuất báo cáo đo & kết luận kiến trúc vào `docs/DECISIONS.md` (không viết code sản phẩm trong spike).
  2. **`T-41`:** Compose UI Test kiểm tra bố cục đa kích thước màn hình trên emulator (chạy theo yêu cầu/lịch, không chặn mỗi push).
- APK mới nhất đã phát hành:
  - Release ký riêng (đã cài trên thiết bị thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.9.0-release.apk` (`versionCode = 50`, `versionName = "1.9.0"`, `3.39 MB`).
  - Debug: `dist/nichee-v1.9.0-debug.apk`.
