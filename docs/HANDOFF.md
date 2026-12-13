# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-13, coder (phát hành **`v1.5.5`** — tối ưu responsive toàn ứng dụng cho mọi tỷ lệ màn hình `16:9` / `19.5:9` / `20:9` / chia đôi màn hình / xoay ngang / tablet qua `computeNowPlayingLayoutMetrics` + `NowPlayingResponsiveTest`, giới hạn cột nội dung `760dp` trên tablet, và chuyển trạng thái `Repeat / Shuffle` lên thanh tiêu đề trên cùng với `Crossfade` khóa tâm mượt không tốn diện tích dọc)
- Quy ước dùng chung đã ghi kỹ tại `docs/ARCHITECTURE.md`, `docs/WORKFLOW.md`, `docs/DECISIONS.md` và `.agents/rules/kotlin.md`.
- APK mới nhất:
  - Release ký riêng (đã cài lên máy thật & phát hành trên GitHub): `dist/nichee-v1.5.5-release.apk` (`versionCode = 23`, `versionName = "1.5.5"`).
  - Debug: `dist/nichee-v1.5.5-debug.apk`.
