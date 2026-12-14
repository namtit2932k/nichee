# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-14, coder (hoàn tất **M11 Equalizer chuẩn Hi-Res** & phát hành **`v1.6.0`** trên GitHub, đã cài & kiểm chứng thực tế trên máy thật với 82/82 unit test pass)
- Trạng thái hiện tại:
  - Toàn bộ `M0`–`M11` hoàn tất:
    - Thư viện & trình phát: duyệt thư mục gộp album, 6 chế độ duyệt (giữ vị trí thanh chế độ duyệt + lưu riêng `Sort by` cho từng chế độ qua lần tắt/mở app + chuyển cảnh mượt về đầu trang), tìm kiếm không dấu, chọn nhiều (`Select`), chỉnh sửa metadata nội bộ chỉ-đọc (Room `v3`), Lyrics đồng bộ 3 tầng offline-first có tải ngầm thông minh sau `700 ms`, thanh sóng âm 120fps, ảnh bìa danh sách lớn `62–66dp`.
    - **Equalizer chuẩn Hi-Res (`M11`):** bộ lọc biquad 64-bit thuần Kotlin trong `EqualizerAudioSink` (`ForwardingAudioSink`) chạy đầy đủ trên `16/24/32-bit` và `PCM_FLOAT` (`44.1–192 kHz`), 100% bit-exact pass-through khi tắt EQ / để phẳng / bật USB-C DAC nguyên bản; giao diện thẻ đồng bộ Settings gồm đồ thị trực tiếp, 10 thanh kéo khấc `0.1 dB` có rung phản hồi + chạm số để nhập tay, Preamp, 8 preset sẵn + mục `Saved presets` lưu nguyên tử không nháy, và tab `AutoEQ` nhập `.txt` từ `autoeq.app`.
    - **Giao diện & Đa thiết bị:** 4 chủ đề (mặc định cài mới **`nichee (Orange)`**, `Dark`, `Light`, `System`) + song ngữ English (mặc định) / Tiếng Việt gọn trong thẻ `Display`; responsive đầy đủ điện thoại, xoay ngang và Tablet dọc/ngang.
    - **Âm thanh đa chuẩn:** USB-C DAC giữ tần số gốc trên Android 14+ (`44.1 / 96 / 192 kHz`); Bluetooth hoàn thiện (`MediaButtonReceiver`, `onPlaybackResumption()`, metadata AVRCP, tự tạm dừng/tuỳ chọn tự phát tiếp).
  - Kiến trúc dùng chung chuẩn `ponytail` đã chuẩn hoá tại `docs/ARCHITECTURE.md`, `docs/WORKFLOW.md`, `docs/DECISIONS.md` và `.agents/rules/kotlin.md`.
- Việc tiếp theo khi quay lại (ưu tiên theo thứ tự trong `docs/ROADMAP.md`):
  1. **M12 (`v1.7.x`):** Playlist nội bộ (Room DB `v4`) + đọc `.m3u/.m3u8` (`T-32`), Sleep Timer (`T-33`), Home Widget & Quick Settings Tile (`T-34`).
  2. **M13 (`v1.8.x`):** FLAC + `.cue` (`T-35`), ảnh bìa thư mục (`T-36`), Lịch sử nghe offline (`T-37`), Backup/Restore JSON (`T-38`).
  3. **M14 (`v1.9.x` – `v2.0`):** Android Auto & emulator API 24/29/34 (`T-39`), Spike USB DAC nâng cao (`T-40`), CI & UI Test (`T-41`).
- APK mới nhất:
  - Release ký riêng (đã cài lên máy thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.6.0-release.apk` (`versionCode = 25`, `versionName = "1.6.0"`).
  - Debug: `dist/nichee-v1.6.0-debug.apk`.
