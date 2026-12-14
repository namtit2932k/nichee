# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-14, coder (hoàn tất **Kiểm toán & tối ưu toàn diện 17 hạng mục** và phát hành **`v1.6.1`** trên GitHub, đã cài & kiểm chứng thực tế trên máy thật với 87/87 unit test pass, `0.43%` janky frames, p50 = `6 ms`, p90 = `8 ms`)
- Trạng thái hiện tại:
  - Toàn bộ `M0`–`M11` + đợt kiểm toán tối ưu toàn dự án (`v1.6.1`) đã hoàn tất:
    - **Dữ liệu & Lưu trữ:** Room DB `v4` (`MIGRATION_3_4`, chỉ mục phủ ghép `(relativeFolderPath, discNumber, trackNumber, fileName)` - D-10), tách `nichee_playback_state` DataStore riêng, `.distinctUntilChanged()` trên toàn bộ 15 flow, chia sẻ flow thư viện bằng `shareIn` chạy ngoài Main thread, Coil `EmbeddedCoverArtFetcher` đọc/ghi `DiskCache` thực tế + bucket `256 px` dùng chung.
    - **Thư viện & Tìm kiếm:** trạng thái điều hướng bất biến trong `BrowserViewModel`, tách selection & scan progress khỏi pipeline gom nhóm/sắp xếp, mọi thao tác `Sort by` luôn chuyển mượt về đầu trang, chỉ mục tìm kiếm không dấu dựng sẵn (`LibrarySearchIndex`) + debounce 120 ms, sửa trạng thái `PARTIAL` cho thư mục có bài lẻ trong `FolderExclusionHelper`.
    - **Phát nhạc & Equalizer (`M11`):** `EqualizerAudioSink` dùng `AtomicReference<Snapshot>` (0 cấp phát trên audio thread), hỗ trợ preamp AutoEQ tới `-20 dB`, đồ thị tần số dùng bảng lượng giác dựng sẵn, ghi DataStore tuần tự bằng `Mutex`, `AudioOutputInspector` cache tránh Binder IPC lặp khi chuyển bài, `PlaybackController` chỉ bật ticker 250 ms khi có subscriber.
    - **UI 120fps:** tách `collectAsStateWithLifecycle()` theo từng tab trong `NicheeApp`, `PlayingEqualizerBars` vẽ thuần Canvas, `DismissibleOverlaySheet` kéo đồng bộ 0 coroutine/frame, `ScrollingWaveformSeekBar` & `MiniPlayerProgressBar` vẽ thuần draw-phase, `LyricsPanel` chỉ recompose theo dòng/từ đang hát và tạm ngưng auto-scroll khi người dùng tự cuộn, khối metadata Now Playing cố định chiều cao không nhảy dòng.
    - **Giao diện & Đa thiết bị:** 4 chủ đề (mặc định **`nichee (Orange)`**, `Dark`, `Light`, `System`) + song ngữ English (mặc định) / Tiếng Việt; USB-C DAC & Bluetooth Hi-Res đầy đủ; responsive điện thoại, xoay ngang và Tablet.
  - Kiến trúc dùng chung chuẩn `ponytail` đã chuẩn hoá tại `docs/ARCHITECTURE.md`, `docs/WORKFLOW.md`, `docs/DECISIONS.md` và `.agents/rules/kotlin.md`.
- Việc tiếp theo khi quay lại (ưu tiên theo thứ tự trong `docs/ROADMAP.md`):
  1. **M12 (`v1.7.x`):** Playlist nội bộ (Room DB `v5`) + đọc `.m3u/.m3u8` (`T-32`), Sleep Timer (`T-33`), Home Widget & Quick Settings Tile (`T-34`).
  2. **M13 (`v1.8.x`):** FLAC + `.cue` (`T-35`), ảnh bìa thư mục (`T-36`), Lịch sử nghe offline (`T-37`), Backup/Restore JSON (`T-38`).
  3. **M14 (`v1.9.x` – `v2.0`):** Android Auto & emulator API 24/29/34 (`T-39`), Spike USB DAC nâng cao (`T-40`), CI & UI Test (`T-41`).
- APK mới nhất:
  - Release ký riêng (đã cài lên máy thật & phát hành `Latest` trên GitHub): `dist/nichee-v1.6.1-release.apk` (`versionCode = 26`, `versionName = "1.6.1"`).
  - Debug: `dist/nichee-v1.6.1-debug.apk`.
