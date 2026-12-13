# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-13, coder (phát hành **`v1.4.1`** — sửa dứt điểm lỗi giật/nhảy khung header 112dp và chữ chồng bóng khi vào/ra album)
- Trạng thái: pass 100% unit tests, `lintDebug` & `lintVitalRelease` 0 lỗi, đã cài & kiểm chứng trực tiếp từng khung hình chuyển cảnh trên **Xiaomi 17T Pro (Android 17)**.
- APK mới nhất:
  - Release ký riêng (phát hành trên GitHub): `dist/nichee-v1.4.1-release.apk` (`versionCode = 15`, `versionName = "1.4.1"`).
  - Debug (đã cài trên Xiaomi 17T Pro): `dist/nichee-v1.4.1-debug.apk`.
- Tóm tắt sửa lỗi ở `v1.4.1`:
  - `BrowserScreen.kt`: đưa toàn bộ `BrowserHeader`, `LibraryBrowseModeStrip` và `LazyColumn` (có nền đặc) vào bên trong từng trang của `AnimatedContent` với `LazyListState` và `headerOffsetState` độc lập theo `destinationKey`. Triệt tiêu hoàn toàn lỗi header co giãn đột ngột 112dp và bóng chữ chồng lên nhau khi mở album / vuốt Back.
