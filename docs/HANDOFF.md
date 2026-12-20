# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`T-44`**: sửa `B-01` không negative-cache lỗi mạng lyrics, `B-03` chốt fallback float + hạ USB mixer khi tạo player integer lỗi, `B-04` gỡ rule R8 Media3 thừa giúp giảm APK release `3.98 MB → 3.22 MB` (-774.5 KB); **120/120 unit test pass**, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh phát FLAC + MediaSession + phím media trực tiếp trên máy thật)
- Trạng thái hiện tại:
  - `M0`–`M11`, `T-42` (CI xanh trên GitHub Actions) và `T-44` (`B-01`, `B-03`, `B-04`) đã hoàn tất.
  - Chưa cắt release `v1.6.9` vì theo kế hoạch `v1.6.9` gồm `T-44` + `T-47`; sau khi xong `T-47` sẽ chạy `release-apk` và phát hành `nichee v1.6.9`.
  - Các quyết định kỹ thuật trọng tâm cho `M11.5`–`M14` nằm tại `docs/DECISIONS.md` (`D-11`).
- Việc tiếp theo khi quay lại (ưu tiên theo thứ tự `M11.5 → M14` trong `docs/ROADMAP.md`):
  1. **`T-47` (`v1.6.9`):** Sửa `B-09` (kiểm tra cùng nghệ sĩ trong `mergeSameAlbumTagSiblings` + test âm), `B-10` (unit test canh gác cú pháp `values-vi/strings.xml`), `B-11` (trung tính hoá ghi chú thiết bị/vùng ROM trong KDoc & `CHANGELOG.md`), sau đó đóng gói & phát hành **`nichee v1.6.9`**.
  2. **`T-45` & `T-46` (`v1.6.10`):** Test máy thật `B-02` (sidecar `.lrc` trên Android 13+), `B-06`, `B-07` và chốt `B-05` (tắt mặc định NetEase + cập nhật `README.md`).
  3. **`T-43` (`v1.6.11`):** Khóa bài hát ổn định `stableKey` (Room `v5` + `exportSchema = true` + test migration) làm nền cho `M12` (`T-32` Playlist, `T-33` Sleep Timer, `T-34` Widget).
- APK mới nhất đã phát hành:
  - Release ký riêng (GitHub `Latest`): `dist/nichee-v1.6.8-release.apk` (`versionCode = 33`, `versionName = "1.6.8"`).
  - Bản build thử `T-44` (R8 tối ưu): `3.22 MB` (sẽ phát hành chính thức cùng `T-47` ở `v1.6.9`).
