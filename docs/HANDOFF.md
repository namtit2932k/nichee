# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-13, coder (phát hành **`v1.3.1`** — kiểm chứng trên cả PC Emulator Android 17 WHPX lẫn **Xiaomi 17T Pro**)
- Trạng thái: pass 100% unit tests, `lintDebug` & `lintVitalRelease` 0 lỗi, đã cài & kiểm tra trực tiếp trên **Xiaomi 17T Pro (Android 17)** và **PC Emulator `nichee_api37`**.
- APK mới nhất:
  - Release ký riêng (phát hành trên GitHub): `dist/nichee-v1.3.1-release.apk` (`versionCode = 13`, `versionName = "1.3.1"`).
  - Debug (đã cài trên Xiaomi 17T Pro & Emulator): `dist/nichee-v1.3.1-debug.apk`.
- Tóm tắt thay đổi ở `v1.3.1`:
  - `NowPlayingScreen.kt`: tối giản 2 nút Shuffle & Repeat không nền tròn (tắt = xám mờ, bật = màu chính nổi bật + chấm nhỏ bên dưới + nhãn trạng thái tức thì khi bấm).
  - `SearchScreen.kt`, `LyricsPanel.kt`, `strings.xml`, `values-vi/strings.xml`: rút gọn placeholder và khoá 1 dòng (`maxLines = 1`, `Ellipsis`) chống rớt dòng trên màn nhỏ.
  - Môi trường PC đã bật **WHPX (`HypervisorPlatform`)**, chạy mượt máy ảo `nichee_api37` cho các vòng test UI nhanh về sau.
