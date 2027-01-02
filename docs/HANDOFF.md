# Handoff (ghi đè mỗi session)
- Cập nhật: 2027-01-02, coder (hoàn thiện bản **`v1.12.6`** (`versionCode = 63`, `3.50 MB`, `3,667,804 bytes`, SHA-256 `ce68e6aba5b1901c6d235d3660e0fd0099ea2a0a2a3705217079c554d09d17ba`): giữ nguyên số giây khi gạt tắt Crossfade (`crossfadeLastSeconds`), triệt tiêu khựng thanh sóng âm lúc preload và đầu bài mới bằng pre-roll `1` bài + ghép hàng đợi theo lát cắt `200` bài/`16 ms` + đường nhanh `O(1)` trong `PlaybackController` + giữ `effectivelyPlaying` ổn định qua khung `STATE_READY`, và cân bằng đường cong bất đối xứng `cos^1.6` / `sin^2.4` để bài kế tiếp vào êm hơn `9 dB` ở mốc `25%`; `ktlintCheck` + `222/222` unit test + `lintDebug`/`lintVitalRelease` xanh, cài đè & khởi động nguội `132 ms` trên thiết bị thật API 37 với `0` crash)
- Trạng thái hiện tại:
  - **`M0`–`M17`** hoàn tất 100%; **`M18`:** `T-62` **DONE**, đang triển khai tác vụ cuối **`T-63`** (full regression Compose UI Test + emulator API 24 + làm mới `README` & ảnh chụp + phát hành chính thức **`v2.0.0`**).
- Việc tiếp theo:
  - **`M18 / T-63`**: hoàn tất kiểm thử hồi quy toàn diện, cập nhật `README.md` / `README.vi.md` và phát hành **`v2.0.0`**.
- APK mới nhất trong `dist/`: `dist/nichee-v1.12.6-release.apk` (`versionCode = 63`, `versionName = "1.12.6"`, `3.50 MB`). *(Bản phát hành công khai mới nhất trên GitHub Releases hiện là `v1.10.1`.)*
