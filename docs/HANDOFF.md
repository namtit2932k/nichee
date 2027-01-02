# Handoff (ghi đè mỗi session)
- Cập nhật: 2027-01-03, coder (phát hành bản vá ổn định **`v2.1.1`** (`versionCode = 66`, `3.53 MB`, `3,701,568 bytes`, SHA-256 `2586df77ccf84d105544a1b79b950e68d71ea4ee8ba59433f7713eb05d5f1ac7`): xóa hoàn toàn nhịp giật lùi `0:02 → 0:01` bằng `seekNonce` + PLL đơn điệu 2 dải trong `WaveformSeekBar`, chuyển dựng `MediaSource` khi pre-roll Crossfade sang `Dispatchers.Default`, đổi sang `pauseAtEndOfMediaItems = true` kèm lọc `reason` trong `focusLossWatcher` để không pause bài mới khi bài cũ hết file ở giây thứ ~7, xử lý toàn bộ edge case kéo/tua/bài ngắn/lỗi deck Crossfade và khôi phục vuốt ảnh bìa `CoverArtCarousel`; xác minh xanh **`ktlintCheck`**, **`242/242`** unit test JVM, `lintDebug` & `lintVitalRelease`, và 6/6 kịch bản tự động trên thiết bị thật API 37 @ 120 Hz đạt **`0.00%` janky (`0 / 2.082`)**, p90 `8 ms`, GPU p99 `4 ms`, `0` lỗi/cảnh báo logcat, `0` crash)
- Trạng thái hiện tại:
  - **Toàn bộ `M0`–`M19` hoàn tất 100%!** Bản **`v2.1.1`** đã cài và xác minh trên thiết bị thật.
- Việc tiếp theo:
  - Chờ phản hồi trải nghiệm nghe thực tế từ người dùng hoặc định hướng mốc tính năng kế tiếp.
- APK mới nhất trong `dist/`: `dist/nichee-v2.1.1-release.apk` (`versionCode = 66`, `versionName = "2.1.1"`, `3.53 MB`, SHA-256 `2586df77ccf84d105544a1b79b950e68d71ea4ee8ba59433f7713eb05d5f1ac7`).
