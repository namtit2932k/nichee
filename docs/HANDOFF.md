# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`M15 / T-55`** và phát hành **`v1.10.0`** (`versionCode = 52`, `3.41 MB`, `3,571,752 bytes`, SHA-256 `d6da1c19f7876f664f0affe39e28cbb614f49764a292593b1b71ca644b960197`); đính chính số liệu sau review: `PlaybackService.kt` là `1.175 → 764` dòng, khởi động nguội `134.5 ms` ngang `v1.9.1` trong sai số với `TTFD = TTID`, và các mốc RAM giảm `23.5–34.3%` là kết quả 1 lượt đo)
- Trạng thái hiện tại:
  - **M0–M15 (`T-01`–`T-55`) đã hoàn tất 100%** ở **`v1.10.0`**.
  - Toàn bộ hạng mục bảo mật (`S-01`, `S-02`, `S-04`), hiệu năng (`H-01`–`H-05`, `H-07`, `H-08`), dọn mã chết & tái sử dụng (`A-01`–`A-04`), chuẩn hóa `ktlint` + CI gate (`D-16`), tách `PlaybackService` (`1.175 → 764` dòng) và kiểm thử (`194/194` unit test + `8/8` Compose UI Test) đã hoàn tất và phát hành công khai.
- Việc tiếp theo:
  - **Đóng băng & dùng thật `v1.10.0` vài ngày** trước khi mở `M16`: kiểm chứng thực tế `S-02` (Trợ lý Google, xe/Bluetooth, đồng hồ, thông báo) và trải nghiệm khôi phục hàng đợi cửa sổ `500` bài sau khi tắt hẳn app.
  - Sau đợt dùng thật mới mở **`M16`** (`S-03` phân biệt `stableKey` thẻ nhớ SD kèm migration Room `v8 → v9` nếu user cần).
- APK mới nhất trên GitHub Release: `dist/nichee-v1.10.0-release.apk` (`versionCode = 52`, `versionName = "1.10.0"`, `3.41 MB`).
