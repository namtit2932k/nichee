# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-13, coder (hoàn tất phát hành **`v1.5.6`** trên GitHub & đã cài + kiểm chứng thực tế trên máy thật kèm tai nghe Bluetooth AAC/LDAC)
- Trạng thái hiện tại:
  - Toàn bộ `M0`–`M10` hoàn tất: duyệt thư mục gộp album, 6 chế độ duyệt, tìm kiếm không dấu, sắp xếp (`Sort by`), chọn nhiều (`Select`), chỉnh sửa metadata nội bộ chỉ-đọc (Room `v3`), Lyrics đồng bộ 3 tầng offline-first, thanh sóng âm 120fps, ảnh bìa danh sách lớn `62–66dp` thoáng chữ.
  - **Giao diện & Đa thiết bị:** 4 chủ đề (`nichee (Orange)` với gradient ánh sáng trầm 85/12/3, `Dark`, `Light`, `System`) + song ngữ English/Tiếng Việt gọn trong thẻ `Display` dùng bảng chọn trượt dễ mở rộng; responsive đầy đủ điện thoại, chia đôi màn hình, xoay ngang, Tablet dọc (bố cục dọc bìa lớn + lưới 2 cột + Bottom Bar tràn mép) và Tablet ngang (`NavigationRail` căn giữa + lưới 2 cột).
  - **Âm thanh đa chuẩn:** USB-C DAC giữ tần số gốc trên Android 14+ (`44.1 / 96 / 192 kHz`); **Bluetooth** hoàn thiện (`MediaButtonReceiver`, `onPlaybackResumption()` đánh thức nền, metadata AVRCP đầy đủ, `getAudioDevicesForAttributes`, tự tạm dừng tức thì khi ngắt kết nối, tuỳ chọn tự phát tiếp khi kết nối lại — đã xác minh thực tế cả AAC 44.1 kHz lẫn LDAC 32-bit/96 kHz với 0 underruns).
  - Kiến trúc dùng chung chuẩn `ponytail` đã chuẩn hoá tại `docs/ARCHITECTURE.md`, `docs/WORKFLOW.md`, `docs/DECISIONS.md` và `.agents/rules/kotlin.md`.
- Việc tiếp theo khi quay lại (ưu tiên theo thứ tự trong `docs/ROADMAP.md`):
  1. **M11 (`v1.6.x`):** Bắt đầu bằng **T-29 (Spike DSP trên đường float)** để mở khóa tab **Equalizer** (`T-30`, `T-31`).
  2. **M12 (`v1.7.x`):** Playlist nội bộ + đọc `.m3u` (`T-32`), Sleep Timer (`T-33`), Home Widget (`T-34`).
  3. **M13 (`v1.8.x`):** FLAC + `.cue` (`T-35`), ảnh bìa thư mục (`T-36`), Lịch sử nghe (`T-37`), Backup/Restore JSON (`T-38`).
  4. **M14 (`v1.9.x` – `v2.0`):** Android Auto & emulator API 24/29/34 (`T-39`), Spike USB DAC nâng cao (`T-40`), CI & UI Test (`T-41`).
- APK mới nhất:
  - Release ký riêng (đã cài lên máy thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.5.6-release.apk` (`versionCode = 24`, `versionName = "1.5.6"`).
  - Debug: `dist/nichee-v1.5.6-debug.apk`.
