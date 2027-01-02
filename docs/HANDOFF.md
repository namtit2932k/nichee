# Handoff (ghi đè mỗi session)
- Cập nhật: 2027-01-02, coder (nâng cấp hoàn thiện **`M17 / T-61`** lên **`v1.12.3`** (`versionCode = 60`, `3.48 MB`, `3,648,840 bytes`, SHA-256 `14a21e575259ddaea1afda2eedfe5117fba33cd5c848133b5c3b65f96d1c2da0`): viết lại Crossfade sang **Dual-Deck Promote-on-Crossfade** 50 Hz (20 ms) dùng đường cong smoothstep equal-power — bài cũ chạy liền mạch không seek/không chuyển `AudioTrack`, bài mới pre-roll sẵn từ `0:00` kèm `ShuffleOrder`, sửa dứt điểm lỗi hủy Crossfade ở khung đầu; thiết kế lại mục Crossfade trong `Settings` thành **công tắc bật/tắt + thanh trượt chia khấc & nút `−`/`+`** chống chạm nhầm khi cuộn dọc; `ktlintCheck` + `217/217` unit test + `lintDebug`/`lintVitalRelease` xanh, cài đè & khởi động nguội `147 ms` trên thiết bị thật API 37 với `0` crash)
- Trạng thái hiện tại:
  - **`M0`–`M17`** hoàn tất 100%; đang tiến hành **`M18 / T-62`** (Xuất báo cáo chẩn đoán cục bộ 100% offline).
- Việc tiếp theo:
  - **`M18 / T-62`**: triển khai tính năng **Xuất hộp chẩn đoán cục bộ 100% offline** (`.txt` qua SAF, tuyệt đối không ghi model máy, serial hay định danh cá nhân).
- APK mới nhất trong `dist/`: `dist/nichee-v1.12.3-release.apk` (`versionCode = 60`, `versionName = "1.12.3"`, `3.48 MB`). *(Bản phát hành công khai mới nhất trên GitHub Releases hiện là `v1.10.1`.)*
