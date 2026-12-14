# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-14, coder (hoàn tất **6 hạng mục Remediation Brief v2 (`T1 → T6`)**, xác minh thực tế với USB-C DAC + sửa 2 lỗi thực địa và phát hành **`v1.6.3`** trên GitHub với **107/107 unit test pass**, `lintDebug` & `lintVitalRelease` sạch lỗi)
- Trạng thái hiện tại:
  - Toàn bộ `M0`–`M11`, đợt kiểm toán tối ưu 17 hạng mục (`v1.6.1`) và 6 hạng mục gia cố lõi phát nhạc/EQ/USB-DAC (`v1.6.2`: `T1 → T6`) đã hoàn tất:
    - **EQ & AudioSink (`T1`, `T4`):** `EqualizerAudioSink` bảo toàn tuyệt đối định danh buffer delegate qua cả passthrough retry, EQ retry và `handleDiscontinuity()`; `EqualizerDspBank` giữ cố định slot filter (band `0 dB` = `IDENTITY`, không reset trạng thái band khác khi kéo qua `0 dB`); chuyển vào/ra bypass dùng crossfade dry↔wet ~5 ms không click kể cả gần full-scale và trở về 100% bit-exact sau ramp.
    - **USB-C DAC & ReplayGain (`T2`, `T3`):** `UsbMixerFormatSelector` chỉ gắn `BIT_PERFECT` khi nguồn 16-bit khớp đúng sample rate + candidate PCM 16-bit, giữ float output + `HIFI_NATIVE_RATE` cho nguồn 24/32-bit; `AudioOutputInfo.isOriginalQualityBypassActive()` là nguồn chân lý duy nhất (`bypassedByOriginalQuality`) cho EQ, ReplayGain và `EqualizerScreen`, tự áp lại ReplayGain ngay khi rút/cắm DAC. (Đề xuất riêng cho tương lai: đường xuất integer PCM 24/32-bit thực sự không qua `ToInt16PcmAudioProcessor` / float mantissa 24-bit.)
    - **Độ bền điều khiển & Service (`T5`, `T6`):** `PlaybackController` lưu 1 yêu cầu `playQueue()` mới nhất khi chưa kết nối xong `MediaController` và ưu tiên hơn session restore; `PlaybackService` tái tạo ExoPlayer bất đồng bộ qua `PlayerRecreateCoordinator` trên `MainLooper` có gộp yêu cầu và fallback về float mặc định.
    - **Điều hướng nhanh:** chạm lại chip Browse Mode cuộn mượt về đầu trang; trên Now Playing viên thuốc thông số chỉ hiển thị, còn tên Artist & Album là 2 vùng bấm responsive mở thẳng thư viện Artist / Album.
  - **Hotfix USB-C DAC thực địa (`v1.6.3`):** gán `player` trước khi `setMediaItems()` trong `restoreSnapshot()` + truyền `mediaItemOverride` từ `onMediaItemTransition()` để không bao giờ xoá nhầm `setPreferredMixerAttributes` khi bật/tắt công tắc chất lượng gốc giữa bài; đồng bộ điều kiện khoá nút `Volume leveling` trên `MenuAndAudioOutputScreen` theo `isOriginalQualityBypassActive()`.
  - Kiến trúc dùng chung chuẩn `ponytail` đã chuẩn hoá tại `docs/ARCHITECTURE.md`, `docs/WORKFLOW.md`, `docs/DECISIONS.md` và `.agents/rules/kotlin.md`.
- Việc tiếp theo khi quay lại (ưu tiên theo thứ tự trong `docs/ROADMAP.md`):
  1. **M12 (`v1.7.x`):** Playlist nội bộ (Room DB `v5`) + đọc `.m3u/.m3u8` (`T-32`), Sleep Timer (`T-33`), Home Widget & Quick Settings Tile (`T-34`).
  2. **M13 (`v1.8.x`):** FLAC + `.cue` (`T-35`), ảnh bìa thư mục (`T-36`), Lịch sử nghe offline (`T-37`), Backup/Restore JSON (`T-38`).
  3. **M14 (`v1.9.x` – `v2.0`):** Android Auto & emulator API 24/29/34 (`T-39`), Spike USB DAC PCM24/32 trực tiếp (`T-40`), CI & UI Test (`T-41`).
- APK mới nhất:
  - Release ký riêng (đã cài lên máy thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.6.3-release.apk` (`versionCode = 28`, `versionName = "1.6.3"`).
  - Debug: `dist/nichee-v1.6.3-debug.apk`.
