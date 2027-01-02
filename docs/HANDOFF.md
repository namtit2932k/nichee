# Handoff (ghi đè mỗi session)
- Cập nhật: 2027-01-02, coder (hoàn tất **`M18 / T-62`** ở bản nội bộ **`v1.12.4`** (`versionCode = 61`, `3.50 MB`, `3,668,024 bytes`, SHA-256 `e6effbede7f1ff7e944121bf9faf8bc8e877ae8c9d2a7a586efe7b04bcd59922`): bổ sung tính năng **Xuất báo cáo chẩn đoán cục bộ 100% offline** ra `.txt` qua SAF (`DiagnosticsReportBuilder`, `DiagnosticsLogBuffer` 25 sự kiện tự che đường dẫn cá nhân, `DiagnosticsExportRepository`, gắn trong `Settings → Misc`), hoàn toàn không chứa model máy, serial, tên phần cứng Bluetooth/USB hay đường dẫn tệp cá nhân; `ktlintCheck` + `220/220` unit test + `lintDebug`/`lintVitalRelease` xanh, cài đè & khởi động nguội `132 ms` trên thiết bị thật API 37 với `0` crash)
- Trạng thái hiện tại:
  - **`M0`–`M17`** hoàn tất 100%; **`M18`:** `T-62` **DONE**, chỉ còn đúng tác vụ cuối **`T-63`** (làm mới bộ ảnh chụp `README` điện thoại + tablet ngang, kiểm thử hồi quy toàn diện gồm Compose UI Test + emulator API 24 + máy thật và phát hành **`v2.0.0`** trên GitHub Releases).
- Việc tiếp theo:
  - **`M18 / T-63`**: kiểm thử hồi quy toàn diện, cập nhật ảnh chụp `README` và phát hành chính thức **`v2.0.0`**.
- APK mới nhất trong `dist/`: `dist/nichee-v1.12.4-release.apk` (`versionCode = 61`, `versionName = "1.12.4"`, `3.50 MB`). *(Bản phát hành công khai mới nhất trên GitHub Releases hiện là `v1.10.1`.)*
