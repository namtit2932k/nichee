# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`M15 / T-52`** với 2 commit sạch riêng biệt: commit 1 xóa `237` dòng mã chết + 9 cặp chuỗi EN/VI thừa; commit 2 tạo `NicheeDimens` tinh gọn, đồng bộ `A-01` ảnh hàng `66 dp` + icon `26 dp` qua `MediaRowArtwork`, gộp `A-04` dialog/formatter, nâng Accessibility `48 dp` + `contentDescription`, thêm Compose UI test khóa `66 dp`; `187/187` unit test pass, `lintDebug` & `lintVitalRelease` 0 lỗi, chụp xác minh trực tiếp bản release trên thiết bị thật, `0` crash)
- Trạng thái hiện tại:
  - **M0–M14 (`T-01`–`T-47`) đã hoàn tất 100%** ở `v1.9.1`.
  - **Đang triển khai M15 (`T-48`–`T-55`):** `T-48` DONE, `T-49` DONE, `T-50` DONE, `T-51` DONE, **`T-52` DONE**.
- Việc tiếp theo (**⚠️ CẦN DUYỆT TRƯỚC**):
  - **`T-53` (Chuẩn hóa Format & CI):** cần user duyệt trước việc thêm `.editorconfig` + plugin Gradle `ktlint` (`org.jlleitschuh.gradle.ktlint`, chỉ ảnh hưởng build/CI, tăng `0 byte` cho APK release), 1 commit format thuần, thêm bước kiểm tra vào `.github/workflows/ci.yml` và bật cảnh báo `UnusedResources` của Android Lint.
  - Sau đó tuần tự: `T-54` (tách `PlaybackService` theo trách nhiệm) → `T-55` (đo lại toàn bộ baseline Trước/Sau, chạy `connectedDebugAndroidTest` 8/8 trên emulator, checklist máy thật & phát hành **`v1.10.0`**).
- APK mới nhất trên GitHub Release: `dist/nichee-v1.9.1-release.apk` (`versionCode = 51`, `versionName = "1.9.1"`, `3.39 MB`).
