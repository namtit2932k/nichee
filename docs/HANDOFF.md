# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`T-47`**: sửa `B-09` kiểm tra cùng nghệ sĩ album khi gộp sibling, `B-10` unit test canh gác cú pháp `values-vi/strings.xml`, `B-11` trung tính hoá ghi chú ROM/thiết bị; đóng gói & phát hành **`v1.6.9`** trên GitHub với APK **`3.22 MB`**, **123/123 unit test pass**, `lintDebug` & `lintVitalRelease` sạch lỗi)
- Trạng thái hiện tại:
  - `M0`–`M11`, `T-42` (GitHub Actions CI), `T-44` (`B-01`, `B-03`, `B-04`) và `T-47` (`B-09`, `B-10`, `B-11`) đã hoàn tất và đóng gói ở **`v1.6.9`**.
  - Các quyết định kỹ thuật trọng tâm cho `M11.5`–`M14` nằm tại `docs/DECISIONS.md` (`D-11`).
- Việc tiếp theo khi quay lại (ưu tiên theo thứ tự `M11.5 → M14` trong `docs/ROADMAP.md`):
  1. **`T-45` & `T-46` (`v1.6.10`):** Test máy thật `B-02` (sidecar `.lrc` trên Android 13+), `B-06` (đổi preset/gapless khi bật EQ), `B-07` (DAC bit-perfect) và chốt `B-05` (tắt mặc định NetEase YRC + cập nhật `README.md` minh bạch dữ liệu gửi đi).
  2. **`T-43` (`v1.6.11`):** Khóa bài hát ổn định `stableKey` (Room `v5`, bật `exportSchema = true` + `testImplementation("androidx.room:room-testing")` cho test migration tự động) làm nền cho `M12`.
  3. **`M12` (`v1.7.x`):** `T-32` Playlist nội bộ (Room `v6`) + `.m3u/.m3u8`, `T-33` Sleep Timer, `T-34` Home Widget (`RemoteViews` thuần).
- APK mới nhất đã phát hành:
  - Release ký riêng (đã cài trên thiết bị thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.6.9-release.apk` (`versionCode = 34`, `versionName = "1.6.9"`, `3.22 MB`).
  - Debug: `dist/nichee-v1.6.9-debug.apk`.
