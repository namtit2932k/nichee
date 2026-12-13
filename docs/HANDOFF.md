# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-13, coder (phát hành **`v1.4.3`** — thanh sóng âm & Lyrics mượt 60/120fps khoá pha mềm + tô màu theo từng pixel tại kim giữa + vuốt thoát Now Playing quay về đúng chỗ cũ)
- Trạng thái: đã nâng cấp `WaveformSeekBar.kt` & `LyricsPanel.kt` với `advanceSmoothPlaybackPositionMs` (vòng lặp `withFrameNanos` liên tục không reset mỗi 250 ms, chỉ đọc state trong draw phase, `clipRect` tô dần từng pixel ngay tại kim giữa `centerX`) kèm unit test `WaveformClockTest.kt`; sửa `NowPlayingScreen.kt` + `NicheeApp.kt` để mọi thao tác đóng Now Playing chỉ đặt `isNowPlayingOpen = false`, quay nguyên về vị trí trước đó.
- APK mới nhất:
  - Release ký riêng (phát hành trên GitHub): `dist/nichee-v1.4.3-release.apk` (`versionCode = 17`, `versionName = "1.4.3"`).
  - Debug (cài & kiểm chứng trực tiếp trên Xiaomi 17T Pro): `dist/nichee-v1.4.3-debug.apk`.
