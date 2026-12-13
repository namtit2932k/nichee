# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-13, coder (phát hành **`v1.5.4`** — đánh bóng UI/UX toàn diện: bỏ pill `nichee`, gộp `Select` gọn 1 hàng, highlight bài đang phát gọn sạch + 3 cột equalizer, thêm `Sort by` trong menu `⋮`, sửa tương phản Switch OLED, gộp nút `Rescan` cùng dòng `Music library`, thêm footer `sickyturtlez`, dời nhãn `Repeat/Shuffle` xuống dưới cụm nút phát; refactor toàn dự án gom thành phần dùng chung về `core/ui/` (`NicheeMotion`, `DismissibleOverlaySheet`, `NicheeComponents`, `MediaRows`) + `rememberSmoothPlaybackClock` & `AudioTextFormatter`; cập nhật README, chụp mới 5 ảnh OLED và xóa sạch thông tin thiết bị cá nhân / tên ứng dụng bên thứ ba khỏi toàn repo)
- Quy ước dùng chung đã ghi kỹ tại `docs/ARCHITECTURE.md`, `docs/WORKFLOW.md`, `docs/DECISIONS.md` và `.agents/rules/kotlin.md`.
- APK mới nhất:
  - Release ký riêng (đã cài lên máy thật & phát hành trên GitHub): `dist/nichee-v1.5.4-release.apk` (`versionCode = 22`, `versionName = "1.5.4"`).
  - Debug: `dist/nichee-v1.5.4-debug.apk`.
