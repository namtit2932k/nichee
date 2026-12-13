# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-13, coder (phát hành **`v1.3.0`** — nền đen OLED `#000000` + tuỳ chọn giao diện Tối/Sáng/Theo thiết bị, trạng thái Shuffle/Repeat nổi bật rõ ràng, thanh tiến độ gọn trong Lyrics, hiệu ứng nhảy nhẹ cho `^ Lyrics`)
- Trạng thái: pass 100% unit tests, `lintDebug` & `lintVitalRelease` 0 lỗi, build đủ `debug` + `release` APK (`versionCode = 12`, `versionName = "1.3.0"`). Chưa tự động cài đè lên điện thoại của user ở bản này (chờ user chọn cách test phù hợp — PC Emulator WHPX hoặc cài APK).
- APK mới nhất:
  - Release ký riêng (phát hành trên GitHub): `dist/nichee-v1.3.0-release.apk` (`versionCode = 12`, `versionName = "1.3.0"`).
  - Debug: `dist/nichee-v1.3.0-debug.apk`.
- Tóm tắt thay đổi ở `v1.3.0`:
  - `Color.kt`, `Theme.kt`, `colors.xml`, `MainActivity.kt`, `LibraryPreferences.kt`, `SettingsViewModel.kt`, `MenuAndAudioOutputScreen.kt`: thay toàn bộ tông nâu/be bằng **OLED Pure Black (`#000000`)**, thêm **Light theme** sắc nét và lựa chọn **Dark (OLED) / Light / System** trong Cài đặt kèm đổi màu system bar tự động.
  - `NowPlayingScreen.kt`: nâng cấp nút Shuffle & Repeat (`TransportModeButton` nền tương phản đảo màu + chấm chỉ báo + thanh phản hồi trạng thái 1.3s khi bấm); đổi gợi ý `^ Lyrics` sang `LyricsBounceHint` (bỏ ripple sáng cả thanh, tăng cỡ chữ/mũi tên, thêm animation nhảy nhẹ).
  - `LyricsPanel.kt`: bỏ màu nền nâu cứng để ăn theo theme OLED/Light; thay sóng âm ở đáy Lyrics sang `SlimLyricsProgressBar` mảnh gọn 60/120fps.
