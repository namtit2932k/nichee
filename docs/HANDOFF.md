# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`M15 / T-54`**: tách `PlaybackService.kt` từ `1.175 → 597` dòng sang 3 thành phần độc lập `PlaybackSleepTimerBridge`, `PlaybackHistoryBridge` và `PlaybackLibraryCallback`; thêm 7 unit test coroutine mới (`PlaybackSleepTimerBridgeTest`, `PlaybackHistoryBridgeTest`); `ktlintCheck`, `194/194` unit test, `lintDebug` & `lintVitalRelease` xanh, APK release giữ nguyên `3,571,752 bytes`, cài đè xác minh trực tiếp MediaSession trên thiết bị thật với `0` crash)
- Trạng thái hiện tại:
  - **M0–M14 (`T-01`–`T-47`) đã hoàn tất 100%** ở `v1.9.1`.
  - **Đang triển khai M15 (`T-48`–`T-55`):** `T-48` DONE, `T-49` DONE, `T-50` DONE, `T-51` DONE, `T-52` DONE, `T-53` DONE, **`T-54` DONE**.
- Việc tiếp theo (task cuối của `M15`):
  - **`T-55` (Đo lại tổng kết & Phát hành `v1.10.0`):** đo lại toàn bộ bảng Trước/Sau trên thiết bị thật API 37 vào `docs/PERF_BASELINE.md`, chạy `connectedDebugAndroidTest` (`8/8` Compose UI Test gồm `mediaRowsShareUniform66dpArtworkSize`) trên emulator rồi tắt sạch emulator, kiểm tra hồi quy máy thật, nâng phiên bản `versionCode = 52` / `versionName = "1.10.0"`, build & phát hành **`v1.10.0`** lên GitHub Releases.
- APK mới nhất trên GitHub Release: `dist/nichee-v1.9.1-release.apk` (`versionCode = 51`, `versionName = "1.9.1"`, `3.39 MB`).
