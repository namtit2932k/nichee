# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (chốt kế hoạch M11.5–M14 vào `ROADMAP.md` & `DECISIONS.md` `D-11`, hoàn tất **`T-42` GitHub Actions CI** `.github/workflows/ci.yml` với run #1 xanh trên GitHub Actions `5m 50s` cho `testDebugUnitTest`, `lintDebug`, `lintVitalRelease`, `assembleRelease`)
- Trạng thái hiện tại:
  - Toàn bộ `M0`–`M11` và `T-42` (GitHub Actions CI) đã hoàn tất; bản phát hành mới nhất là **`v1.6.8`** (**114/114 unit test pass**, `lintDebug` & `lintVitalRelease` sạch lỗi, đã xác minh trực tiếp trên cả điện thoại lẫn máy tính bảng thật).
  - Các quyết định kỹ thuật trọng tâm cho `M11.5`–`M14` đã được chốt tại `docs/DECISIONS.md` (`D-11`): khóa bài ổn định `stableKey` không chứa `fileSize` (Room `v5` + `exportSchema = true` + `room-testing`), LRCLIB bật / NetEase tắt mặc định, Sleep Timer bỏ fade-out khi chế độ chất lượng gốc USB DAC đang hoạt động, Widget dùng `RemoteViews` thuần & bỏ Quick Settings Tile, và `T-40` ưu tiên spike `AudioSink` integer PCM 24/32-bit trước driver USB riêng.
  - Kiến trúc dùng chung chuẩn `ponytail` đã chuẩn hoá tại `docs/ARCHITECTURE.md`, `docs/WORKFLOW.md`, `docs/DECISIONS.md` và `.agents/rules/kotlin.md`.
- Việc tiếp theo khi quay lại (ưu tiên theo thứ tự `M11.5 → M14` trong `docs/ROADMAP.md`):
  1. **`T-44` (`v1.6.9`):** Sửa `B-01` (lỗi mạng lyrics không vào `negativeLookupIds`), `B-03` (chặn lặp recreate player khi integer fallback sang float), `B-04` (thu hẹp rule R8 `androidx.media3.**`).
  2. **`T-47` (`v1.6.9`):** Sửa `B-09` (kiểm tra cùng nghệ sĩ trong `mergeSameAlbumTagSiblings` + test âm), `B-10` (unit test canh gác cú pháp `values-vi/strings.xml`), `B-11` (trung tính hoá ghi chú thiết bị/vùng ROM trong KDoc & `CHANGELOG.md`).
  3. **`T-45` & `T-46` (`v1.6.10`):** Test máy thật `B-02` (sidecar `.lrc` trên Android 13+), `B-06`, `B-07` và chốt `B-05` (tắt mặc định NetEase + cập nhật `README.md`).
  4. **`T-43` (`v1.6.11`):** Khóa bài hát ổn định `stableKey` (Room `v5` + `exportSchema = true` + test migration) làm nền cho `M12` (`T-32` Playlist, `T-33` Sleep Timer, `T-34` Widget).
- APK mới nhất:
  - Release ký riêng (đã cài & kiểm chứng trên máy thật, phát hành `Latest` trên GitHub): `dist/nichee-v1.6.8-release.apk` (`versionCode = 33`, `versionName = "1.6.8"`).
  - Debug: `dist/nichee-v1.6.8-debug.apk`.
