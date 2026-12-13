# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-13, coder (hoàn tất phát hành **`v1.5.5`** trên GitHub & đã cài lên máy thật — tạm dừng phát triển tại mốc ổn định này và chốt lộ trình tương lai `M11` → `M14` trong `docs/ROADMAP.md`)
- Trạng thái hiện tại:
  - Toàn bộ tính năng cốt lõi `M0`–`M10` hoàn tất: duyệt thư mục gộp album, 6 chế độ duyệt, tìm kiếm không dấu, sắp xếp (`Sort by`), chọn nhiều (`Select`), chỉnh sửa metadata nội bộ chỉ-đọc (Room `v3`), Lyrics đồng bộ 3 tầng offline-first, thanh sóng âm 120fps, giao diện OLED Dark/Light/System + English/Tiếng Việt, responsive mọi tỷ lệ màn hình & xoay ngang/tablet, đường ra USB-C DAC giữ tần số gốc trên Android 14+.
  - Kiến trúc dùng chung chuẩn `ponytail` đã được chuẩn hoá và ghi rõ tại `docs/ARCHITECTURE.md`, `docs/WORKFLOW.md`, `docs/DECISIONS.md` và `.agents/rules/kotlin.md`.
- Việc tiếp theo khi quay lại (ưu tiên theo thứ tự trong `docs/ROADMAP.md`):
  1. **M11 (`v1.6.x`):** Bắt đầu bằng **T-29 (Spike DSP trên đường float)** để mở khóa tab **Equalizer** (`T-30`, `T-31`).
  2. **M12 (`v1.7.x`):** Playlist nội bộ + đọc `.m3u` (`T-32`), Sleep Timer (`T-33`), Home Widget (`T-34`).
  3. **M13 (`v1.8.x`):** FLAC + `.cue` (`T-35`), ảnh bìa thư mục (`T-36`), Lịch sử nghe (`T-37`), Backup/Restore JSON (`T-38`).
  4. **M14 (`v1.9.x` – `v2.0`):** Ma trận Bluetooth / Android Auto / API 24–34 (`T-39`), Spike USB DAC nâng cao (`T-40`), CI & UI Test (`T-41`).
- APK mới nhất:
  - Release ký riêng (đã cài lên máy thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.5.5-release.apk` (`versionCode = 23`, `versionName = "1.5.5"`, `3.86 MB`).
  - Debug: `dist/nichee-v1.5.5-debug.apk`.
