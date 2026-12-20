# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`T-40`** trong **`M14`**: spike kỹ thuật đường ra integer `PCM 24/32-bit` & USB qua kiểm tra bytecode Media3 `1.11.1` (`DefaultAudioSink.configure()` vs `AudioTrackAudioOutputProvider`), `c2.android.flac.decoder` và `dumpsys media.audio_flinger` thực tế; đã xuất kết luận & bản thiết kế **`D-14`** vào `docs/DECISIONS.md` chọn Phương án 1 custom `AudioSink` thuần Kotlin trên `AudioTrack` API 31+/34+ khi cần giải quyết `B-07`, loại bỏ tự viết USB Audio Class driver/NDK; không thay đổi code ứng dụng theo đúng phạm vi spike)
- Trạng thái hiện tại:
  - `M0`–`M13`, `T-39` và `T-40` (`M14`) đã hoàn tất; bản phát hành mới nhất là **`v1.9.0`** (`3.39 MB`, `172/172` unit test pass); GitHub Actions CI hoạt động tự động.
  - Room DB hiện ở **`v8`** (có schema xuất đầy đủ `5.json`–`8.json`), toàn bộ dữ liệu bền vững (`track_overrides`, `lyrics`, `playlist_tracks`, `play_history`) đều khóa theo `stableKey` và sao lưu/khôi phục trọn vẹn qua JSON offline.
- Việc tiếp theo khi quay lại (task cuối cùng của **`M14: Độ bền, Đa thiết bị & Tự động hoá kiểm thử`** trong `docs/ROADMAP.md`):
  1. **`T-41`:** **Compose UI Test** kiểm tra bố cục đa kích thước màn hình (điện thoại dọc/ngang, máy tính bảng) trên emulator theo yêu cầu/lịch, không chặn mỗi push CI.
- APK mới nhất đã phát hành:
  - Release ký riêng (đã cài trên thiết bị thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.9.0-release.apk` (`versionCode = 50`, `versionName = "1.9.0"`, `3.39 MB`).
  - Debug: `dist/nichee-v1.9.0-debug.apk`.
