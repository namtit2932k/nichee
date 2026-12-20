# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`T-45`** & **`T-46`**: xác nhận thực tế đọc được sidecar `.lrc` trên Android API 37 chỉ với `READ_MEDIA_AUDIO` (`B-02`/`D-12`), sửa `B-06` với ramp preamp 5 ms + giữ nguyên `z1/z2` qua gapless `handleDiscontinuity()`, chuyển NetEase YRC sang tắt mặc định opt-in + bổ sung minh bạch quyền riêng tư trong `README.md` & `README.vi.md` (`B-05`); phát hành **`v1.6.10`** trên GitHub với APK **`3.22 MB`**, **125/125 unit test pass**, `lintDebug` & `lintVitalRelease` sạch lỗi)
- Trạng thái hiện tại:
  - `M0`–`M11` và 5/6 task của `M11.5` (`T-42`, `T-44`, `T-47`, `T-45`, `T-46`) đã hoàn tất; toàn bộ bug `B-01`–`B-11` đã xử lý xong (riêng `B-07` gom vào spike `T-40`).
  - Các quyết định kỹ thuật trọng tâm cho `M11.5`–`M14` nằm tại `docs/DECISIONS.md` (`D-11`, `D-12`).
- Việc tiếp theo khi quay lại (ưu tiên theo thứ tự `M11.5 → M14` trong `docs/ROADMAP.md`):
  1. **`T-43` (`v1.6.11` — task cuối của `M11.5`):** Khóa bài hát ổn định `stableKey = lowercase(normalizedRelativeFolderPath + "/" + fileName)` (Room `v5`, bật `exportSchema = true` + `testImplementation("androidx.room:room-testing")` cho test migration tự động) làm nền cho `M12`.
  2. **`M12` (`v1.7.x`):** `T-32` Playlist nội bộ (Room `v6`) + `.m3u/.m3u8`, `T-33` Sleep Timer, `T-34` Home Widget (`RemoteViews` thuần).
  3. **`M13` (`v1.8.x`):** `T-35` FLAC + `.cue`, `T-36` ảnh bìa thư mục, `T-37` lịch sử nghe offline, `T-38` backup/restore JSON.
- APK mới nhất đã phát hành:
  - Release ký riêng (đã cài trên thiết bị thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.6.10-release.apk` (`versionCode = 35`, `versionName = "1.6.10"`, `3.22 MB`).
  - Debug: `dist/nichee-v1.6.10-debug.apk`.
