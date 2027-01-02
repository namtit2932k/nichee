# Changelog
## v2.1.1 (2027-01-03)
- **Khắc phục triệt để giật lùi thanh sóng âm, sửa vuốt ảnh bìa Now Playing & cứng hóa toàn bộ edge case Crossfade:**
  - **Xóa sạch 3 nhịp khựng thanh tiến độ / sóng âm khi chuyển bài & Crossfade:** thêm `seekNonce` trong `PlaybackController` phân biệt rõ tua tay/tua ngoài với độ trễ khởi động `AudioTrack`, áp dụng PLL đơn điệu 2 dải trong `WaveformSeekBar` (`±8%` cho jitter nhẹ dưới `120 ms`, tối đa `-40%/+25%` cho độ trễ AudioTrack) để tuyệt đối không còn giật lùi `0:02 → 0:01`; chuyển việc dựng `DefaultMediaSourceFactory.createMediaSource()` cho queue trước/sau khi pre-roll sang `Dispatchers.Default` (off-Main); thay `outgoingPlayer.removeMediaItems(...)` bằng `outgoingPlayer.pauseAtEndOfMediaItems = true` (`O(1)` trên Main thread và tránh phát trùng khi bật Shuffle).
  - **Sửa lỗi dừng bài mới ở giây thứ ~7 khi Crossfade 8s:** lọc chặt `shouldForwardOutgoingPauseToActivePlayer` trong `PlaybackService` để `focusLossWatcher` chỉ pause bài mới khi thực sự mất audio focus (`AUDIO_FOCUS_LOSS`) hoặc rút tai nghe (`AUDIO_BECOMING_NOISY`), bỏ qua hoàn toàn `PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM` khi deck bài cũ chạy hết file.
  - **Xử lý toàn diện các edge case Crossfade (`CrossfadeEngine` & `PlaybackCrossfadeBridge`):** giữ tay kéo thanh sóng sát mốc kích hoạt (`userScrubbingFlow`) sẽ tạm hoãn promote để không cướp bài dưới ngón tay; tua tay vào thẳng cửa sổ cuối (`remaining ≤ crossfadeMs`) sẽ tạm tắt crossfade cho đoạn đuôi để nghe trọn outro (tự bật lại nếu tua ngược ra trước cửa sổ); debounce `350 ms` khi tua tay nhiều lần; tua tay giữa lúc đang crossfade sẽ hủy ngay deck cũ và trả âm lượng bài mới về `100%`; giới hạn độ chồng tiếng theo thời lượng bài kế tiếp (`< 6s` tự bỏ qua, bài ngắn giới hạn `1/3`); kiểm tra khớp `mediaId` bài hiện tại/kế tiếp sau khi dựng nguồn nền; hủy ngay khi deck lỗi (`hasFailed()`) và đồng bộ tức thì khi bật/tắt hẹn giờ `Hết bài hiện tại`.
  - **Khôi phục cử chỉ vuốt ảnh bìa Next/Prev ở Now Playing (`CoverArtCarousel`):** gỡ `isDragging` khỏi key của `LaunchedEffect` đồng bộ bài hát (dùng cờ `pendingSyncAfterDrag` chỉ đồng bộ lại khi thực sự có đổi bài ngoài lúc đang giữ tay) để nhấc tay sau khi vuốt luôn chuyển bài mượt mà.
  - **Kiểm chứng thực tế & tự động `v2.1.1`:** `ktlintCheck` xanh 100%, **`242/242`** unit test JVM pass (+6 test mới phủ PLL AudioTrack lag, `seekNonce`, `focusLossWatcher` reason filter và toàn bộ edge case seek/scrub Crossfade), `lintDebug` & `lintVitalRelease` 0 lỗi; chạy tự động 6/6 kịch bản trực tiếp trên thiết bị thật API 37 @ 120 Hz (`vuốt ảnh bìa`, `crossfade 8s qua mốc 7–12s`, `tua vào đuôi 8s`, `giữ tay kéo xuyên mốc kích hoạt`, `tua giữa lúc crossfade`, `pause/resume giữa lúc crossfade`) đạt **`0.00%` janky (`0 / 2.082`)**, p50 `6 ms`, p90 `8 ms`, p99 `9 ms`, GPU p99 `4 ms`, **`0` lỗi/cảnh báo logcat** và **`0` crash**; APK release **`3.53 MB`** (`3,701,568 bytes`, SHA-256 `2586df77ccf84d105544a1b79b950e68d71ea4ee8ba59433f7713eb05d5f1ac7`).

## v2.1.0 (2027-01-02)
- **Hoàn tất đợt Audit & Tối ưu toàn diện `M19` (`T-64` → `T-67`) — Hiệu năng, Bộ nhớ, Thuật toán, Bảo mật & Trải nghiệm mượt tuyệt đối:**
  - **Xóa triệt để khựng thanh tiến độ / sóng âm khi bài cũ vừa kết thúc (`T-64`):** giải phóng deck Crossfade cũ bất đồng bộ sau `250 ms` thay vì chặn Main thread `40–250 ms`; gắn `trackId` vào `PlaybackPositionState`, xóa sạch vị trí đuôi bài cũ ngay khi chuyển bài ở `STATE_READY`, thêm vùng đệm `700 ms` đầu bài chống giật lùi khi `AudioTrack` khởi động, khóa `morphBaseIdx` trong suốt `760 ms` chuyển dạng sóng và không restart vòng lặp vsync theo `trackId`.
  - **DSP 64-bit, Crossfade & Bảo mật (`T-64`):** thay toàn bộ phép tính `sin`/`cos`/`pow` mỗi mẫu âm thanh bằng bảng **LUT 257 điểm nội suy tuyến tính** (0 hàm lượng giác trên audio thread), scale lại tiến độ Crossfade khi đổi sample rate & nhảy ngay về `1.0` khi tua tay (`flush`); bỏ qua các band EQ `0 dB` qua `activeBandMask`; vá lỗ hổng **chèn URI trực tiếp** từ controller ngoài trong `PlaybackLibraryCallback` + cache tìm kiếm Android Auto `10s`; giữ `ShuffleOrder` khi tái tạo USB DAC; lưu thao tác nút điều khiển lúc đang kết nối lại (`pendingTransportAction`) và tránh race `queueEpoch`.
  - **UI 120–185 Hz, Bộ đệm ảnh bìa & Accessibility (`T-65`):** chuyển `animateColorAsState` của **Album ambient glow** sang đọc thuần trong `drawBehind` (**0 recompose** suốt `520 ms` trên `NowPlaying` & `Lyrics`); nén ảnh bìa FLAC `> 256 KB` xuống `≤ 1024 px` JPEG 90 trước khi ghi Coil `DiskCache` (chặn văng cache 64 MB, giảm mạnh RAM), nâng trần giải mã `TrackArtwork` lên `1024 px` cho tablet sắc nét, gắn `coverCacheKey` cho `FolderRow` & ưu tiên đọc Coil disk cache cho Widget; loại bỏ sort thừa 3× trong `BrowserViewModel`; tiền tính `AlphabetIndex` ngoài Main thread (`O(27)` khi đổi số cột); khởi tạo lười chỉ mục Tìm kiếm & cây thư mục Settings; đẩy giải quyết danh sách 20k bài khỏi Main thread; sửa split-screen dọc, `HorizontalBalanceSlider`, `EqualizerViewModel`, `CoverArtCarousel`, `WordSyncedLyricLine`, bổ sung TalkBack `semantics` & vùng chạm `44–48 dp`.
  - **CSDL, Scanner, Lyrics mạng & Sao lưu (`T-66`):** sửa vòng lặp quét lại vô hạn cho FLAC CUE nhúng & EAC multi-file `.cue`; tự động re-key thẻ nhớ SD khi nâng cấp từ Room `v8 → v9` trong `@Transaction` (`CURRENT_METADATA_SCHEMA_VERSION = 4`); khớp `.m3u` trên thẻ nhớ SD; giới hạn `.lrc` cục bộ `512 KB` + lọc volume + ngắt `HttpURLConnection` khi hủy coroutine + khử trùng lặp request Lyrics đồng thời + bỏ `/api/get` khi thiếu nghệ sĩ; xuất JSON Backup dạng nén gọn trong 1 `withTransaction` (`32 MB`); `COUNT(*)` cho Diagnostics, đọc 1 lần DataStore, chuẩn hóa `Locale.ROOT` & dọn mã thừa.
  - **Kiểm chứng & Số đo thực tế `v2.1.0` (`T-67`):** `ktlintCheck` xanh 100%, **`236/236`** unit test JVM pass, **`9/9`** Compose UI Test đa kích thước pass trên emulator API 37, xác minh cài đặt & chạy sạch `0` crash trên emulator **Android 7.0 (`minSdk 24`)**, `lintDebug` (`0` `UnusedResources`) & `lintVitalRelease` 0 lỗi; đo thực tế thiết bị thật API 37 @ 120 Hz (`3.550` bài) giảm RAM sau cuộn **`267.5 → 178.0 MB` (`-33.5%`, Graphics `-49.8%`, Native `-48.9%`)**, **`0.00%` janky** (`0 / 1.440`), p90 **`6 ms`**, GPU p99 **`3 ms`**, khởi động nguội `130 ms` và **`0` crash**; APK release **`3.51 MB`** (`3,685,184 bytes`, SHA-256 `99d1bbb07a257570a25539955be6fb7a519bfbb50d9be353df86f5eb8e4a5948`).

## v2.0.0 (2027-01-02)
- **Phát hành cột mốc lớn `v2.0.0` (hoàn tất toàn bộ `M16` → `M18`):**
  - **Nền tảng dữ liệu Room `v9` & Tiện ích nghe hàng ngày (`M16`):** hỗ trợ đa bộ nhớ / thẻ nhớ SD (`volumeName`-scoped `stableKey` giữ nguyên khóa cũ cho bộ nhớ trong), bảng **Yêu thích (`Favorites` ❤️)** đồng bộ toàn ứng dụng + Android Auto + sao lưu JSON, **Hàng đợi linh hoạt (`Play next` / `Add to queue`)** cho bài hát/album/thư mục/playlist, **thanh cuộn nhanh `A–Z` 120 fps** (bỏ dấu tiếng Việt, thích nghi lưới nhiều cột tablet & màn hình ngang gọn) và **Cân bằng kênh L/R + Âm thanh Mono 64-bit** trực tiếp trong `EqualizerAudioSink` (tự bypass bit-exact khi bật chế độ chất lượng gốc USB-C DAC).
  - **Thẩm mỹ & Crossfade 64-bit (`M17`):** **Ánh nền bìa album (`Album ambient glow`)** thuần Kotlin lấy mẫu `36×36` từ cache Coil không nháy màu nền, bộ chủ đề mở rộng (**`Blue`**, **`Green`**, **`Dynamic`** đồng bộ màu hình nền Android 12+), và **Crossfade Dual-Deck 64-bit (`1–8s`)** chạy từng mẫu trực tiếp trên audio thread với đường cong dịu bất đối xứng (`cos^1.6` / `sin^2.4`), pre-roll cắt lát không khựng thanh sóng âm, cụm chỉnh số `−  Xs  +` gọn cố định và tự bypass trên USB-C DAC.
  - **Chẩn đoán cục bộ & Hoàn thiện Portfolio (`M18`):** bổ sung **Xuất báo cáo chẩn đoán cục bộ 100% offline** (`.txt` qua SAF kèm ring buffer 25 sự kiện tự che đường dẫn cá nhân, không chứa model máy/serial) và cập nhật toàn diện `README.md` / `README.vi.md`.
  - **Kiểm chứng hồi quy toàn diện `v2.0.0`:** `ktlintCheck` xanh 100%, **`222/222`** unit test JVM pass, **`9/9`** Compose UI Test đa kích thước pass trên emulator API 37 (điện thoại dọc, chia đôi màn hình, ngang kèm thanh `A–Z`, máy tính bảng), xác minh cài đặt & chạy sạch bản release `0` crash trên emulator **Android 7.0 (`minSdk 24`)**, `lintDebug` (`0` `UnusedResources`) & `lintVitalRelease` 0 lỗi, APK release **`3.50 MB`** (`3,667,808 bytes`, SHA-256 `df92bb7521f4a295448a84a775dde5bdba2a559aa45e2aa32dae2a21d39cc767`), cài đè & khởi động nguội **`122 ms`** trên thiết bị thật API 37 với **`0` crash**.

## v1.12.6 (2027-01-02)
- **Tinh chỉnh Crossfade mượt tuyệt đối (không khựng waveform, nhớ mức giây khi tắt & cân bằng âm lượng bài mới):**
  - **Giữ nguyên số giây khi gạt tắt Crossfade:** bổ sung `crossfadeLastSeconds` từ DataStore lên `SettingsUiState` để khi gạt tắt, cụm số `−  Xs  +` bị làm mờ vẫn giữ đúng thời lượng người dùng vừa chọn thay vì nhảy về `4s`.
  - **Xóa khựng thanh sóng âm (`WaveformSeekBar`) lúc preload & đầu bài mới:** tách `prepareIncomingCrossfadeDeck` thành pre-roll `1` bài duy nhất trước (`< 2 ms` trên Main thread) rồi ghép phần hàng đợi còn lại theo từng lát cắt `200` bài cách nhau `16 ms` (`PRE_ROLL_MS = 1.200 ms`); thêm đường nhanh `O(1)` trong `PlaybackController.syncFromController` khi hàng đợi không đổi, giữ `effectivelyPlaying` ổn định qua khung `STATE_READY` khởi tạo `AudioTrack` và bỏ IPC audio route thừa khi không dùng USB DAC.
  - **Đường cong bất đối xứng dịu tai (`cos^1.6` / `sin^2.4`):** giữ bài kế tiếp êm hơn `9 dB` ở mốc `25%` (`-20 dB`) và `3.1 dB` ở điểm giữa (`-7.2 dB`) để đoạn mở đầu bài mới không lấn át đoạn kết bài cũ, rồi nổi lên tự nhiên khi bài cũ tan dần.
  - **Kiểm chứng:** `ktlintCheck` xanh 100%, `222/222` unit test pass, `lintDebug` & `lintVitalRelease` 0 lỗi, APK release `3.50 MB` (`3,667,804 bytes`, SHA-256 `ce68e6aba5b1901c6d235d3660e0fd0099ea2a0a2a3705217079c554d09d17ba`), cài đè và khởi động nguội `132 ms` trên thiết bị thật API 37 với **`0` crash**.

## v1.12.5 (2027-01-02)
- **Tối ưu Crossfade audio-thread 64-bit & hoàn thiện UX/Responsive toàn ứng dụng trước mốc `v2.0.0`:**
  - **Crossfade 64-bit từng mẫu trên audio thread (`EqualizerAudioSink` & `CrossfadeRampController`):** xử lý ramp hòa tiếng trực tiếp từng khung PCM 64-bit (44.1–192 kHz) ngay trong `EqualizerAudioSink` (tự chạy cả khi tắt EQ và tự bypass 100% bit-exact khi USB-C DAC bật chất lượng gốc), miễn nhiễm hoàn toàn với giật Main thread/UI/GC. Sửa dứt điểm lỗi phát chồng bài B ở 0.6s cuối bằng cách cắt sạch queue phía sau trên `outgoingPlayer`, giữ nguyên audio focus suốt pha hòa tiếng (chỉ bàn giao khi deck cũ đã im lặng về `0`) và dùng đường cong tâm âm học dịu `cos^1.35 / sin^1.35` (`-4.1 dB` điểm giữa, không dội âm lượng).
  - **Giao diện Crossfade Mẫu C & chữ `Settings` gọn rõ:** thay thanh kéo bằng cụm pill thống nhất **`−  4s  +`** kèm chú thích **`Max 8 seconds` / `Tối đa 8 giây`**, luôn hiển thị cố định và chỉ làm mờ/vô hiệu hóa khi gạt tắt (không nhảy chiều cao); rút gọn chú thích `Backup & restore`, `Export diagnostics` (cho phép hiển thị tối đa 2 dòng trên `SettingsPickerRow` để không bị cắt `...`), gọn lại chú thích `Extra word-by-word lyrics` và đổi tên chủ đề Android 12+ thành **`Dynamic`**.
  - **Xóa nháy màu theme khi mở `NowPlaying` bật `Album ambient glow`:** pre-warm sẵn cache màu bìa 36×36 từ gốc ứng dụng ngay khi đổi bài, đọc đồng bộ ở khung đầu (`peekCachedAlbumAmbientAccentArgb`) và giữ nền trung tính thay vì nháy màu theme nếu bìa mới đang giải mã.
  - **Sửa lỗi hiển thị thanh cuộn nhanh `A–Z` ở màn hình xoay ngang:** `AlphabetFastScroller` tự tính số nhãn vừa khít chiều cao thực tế (`selectDisplayedIndices`) nên không còn tràn hay chồng chữ ở màn hình ngang (trong khi thao tác kéo vẫn trượt đủ toàn bộ 27 mục `#..Z`), đồng thời tăng đệm lề phải danh sách lên `22 dp` và bổ sung test Compose UI `browserAlphabetFastScrollerRendersCleanlyInPhoneLandscape`.
  - **Kiểm chứng:** `ktlintCheck` xanh 100%, `222/222` unit test pass (+2 test mới phủ audio-thread `CrossfadeRampController` & `selectDisplayedIndices`), `compileDebugAndroidTestKotlin` xanh, `lintDebug` (`0` cảnh báo `UnusedResources`) & `lintVitalRelease` 0 lỗi, APK release `3.50 MB` (`3,667,804 bytes`, SHA-256 `7e4445835ee6abde4edeea4df8416b7f570f62a3c5a383c45716b1e52e260701`), cài đè và chạy sạch trên thiết bị thật API 37 với **`0` crash**.

## v1.12.4 (2027-01-02)
- **Hoàn tất `M18 / T-62` — Xuất báo cáo chẩn đoán cục bộ 100% offline (`.txt` qua SAF):**
  - **Báo cáo chẩn đoán sạch quyền riêng tư (`DiagnosticsReportBuilder` & `DiagnosticsExportRepository`):** xuất trực tiếp tệp `nichee-diagnostics-YYYYMMDD-HHmm.txt` qua Android SAF (`CreateDocument`) ngay trong `Settings → Misc` (không xin thêm quyền, không gửi dữ liệu ra ngoài). Báo cáo tổng hợp phiên bản app, Android API level, trạng thái đường ra âm thanh / USB DAC mixer, cấu hình EQ 64-bit / Balance / Mono / ReplayGain / Crossfade và số lượng thư viện — **tuyệt đối không ghi model thiết bị, hãng sản xuất, số serial, tên phần cứng Bluetooth/USB hay tên tệp nhạc cá nhân**.
  - **Bộ đệm vòng 25 sự kiện lỗi (`DiagnosticsLogBuffer`):** tự động ghi lại các lỗi đọc metadata FLAC/Media3, lỗi USB mixer, lỗi phát nhạc hoặc fallback Crossfade trong phiên làm việc kèm bộ lọc Regex tự động che mọi đường dẫn `/storage/`, `/sdcard/`, `content://` và `file://`.
  - **Kiểm chứng:** `ktlintCheck` xanh 100%, `220/220` unit test pass (+3 test mới trong `DiagnosticsReportBuilderTest` phủ định dạng báo cáo, khẳng định không rò thông tin thiết bị/đường dẫn và giới hạn 25 mục của ring buffer), `lintDebug` & `lintVitalRelease` 0 lỗi, APK release `3.50 MB` (`3,668,024 bytes`, SHA-256 `e6effbede7f1ff7e944121bf9faf8bc8e877ae8c9d2a7a586efe7b04bcd59922`), cài đè và khởi động nguội `132 ms` trên thiết bị thật API 37 với **`0` crash**.

## v1.12.3 (2027-01-02)
- **Nâng cấp toàn diện `M17 / T-61` — Kiến trúc Crossfade Dual-Deck siêu mượt & Giao diện Crossfade mới trong `Settings`:**
  - **Sửa triệt để lỗi chuyển bài đột ngột & nâng lên Dual-Deck Promote-on-Crossfade:** sửa nguyên nhân `seekToNextMediaItem()` phát `DISCONTINUITY_REASON_SEEK` làm hủy Crossfade ngay ở khung đầu, đồng thời bỏ cơ chế seek deck phụ sang **Dual-Deck thực thụ** (`PlaybackCrossfadeBridge` + `PlaybackService`): pre-roll sẵn bài kế tiếp từ `0:00` ở âm lượng `0` trước `900 ms` (sao chép đúng `ShuffleOrder` hiện tại), tới đúng mốc hòa tiếng thì thăng hạng deck mới thành `mediaSession.player` trong khi bài cũ tiếp tục chạy liền mạch trên chính `AudioTrack` hiện tại không hề bị seek hay chuyển luồng âm thanh, tan dần và giải phóng ngay sau khi kết thúc (0 tốn RAM khi nghỉ).
  - **Đường cong Smoothstep Equal-Power `50 Hz` (`20 ms`):** áp dụng cubic smoothstep `u = p²(3 − 2p)` trước góc equal-power (`out² + in² = 1`) với đạo hàm bằng 0 ở cả hai đầu, điều bước bằng đồng hồ đơn điệu mỗi `20 ms` khớp chu kỳ mix của AudioFlinger cho cảm giác hòa bài êm ái và ổn định âm lượng tuyệt đối.
  - **Thiết kế lại mục Crossfade trong `Settings`:** thay dải chip `Off/1s..8s` bằng **công tắc bật/tắt** (tự nhớ thời lượng đã chọn lần trước, mặc định `4s`), mở mượt phần chỉnh thời lượng gồm **nhãn pill nổi bật**, **nút `−` / `+`** và **thanh trượt chia 8 khấc `CrossfadeDurationSlider`** có hiệu ứng phát sáng, rung nhẹ và lọc hướng vuốt `touchSlop` chống chạm nhầm khi cuộn dọc.
  - **Kiểm chứng:** `ktlintCheck` xanh 100%, `217/217` unit test pass (+1 test bảo vệ khoảnh khắc khởi chạy `AudioTrack` ban đầu & kiểm chứng đủ 200 bước `20 ms` của Dual-Deck), `lintDebug` (`0` cảnh báo `UnusedResources`) & `lintVitalRelease` 0 lỗi, APK release `3.48 MB` (`3,648,840 bytes`, SHA-256 `14a21e575259ddaea1afda2eedfe5117fba33cd5c848133b5c3b65f96d1c2da0`), cài đè và khởi động nguội `147 ms` trên thiết bị thật API 37 với **`0` crash**.

## v1.12.2 (2027-01-02)
- **Hoàn tất `M17 / T-61` (khép lại toàn bộ `M17`) — Crossfade chuyển bài mượt (`0–8s`) & tinh chỉnh UX `Settings`:**
  - **Crossfade đường cong equal-power (`0–8s`, mặc định `Off`):** thêm `CrossfadeEngine` thuần Kotlin (tự động giới hạn chồng tiếng tối đa `1/3` thời lượng với bài ngắn và bỏ qua bài `< 6s`, giữ tổng công suất ổn định `out² + in² = 1`) cùng `PlaybackCrossfadeBridge` khởi tạo deck fade-out phụ chỉ trong đúng cửa sổ chuyển bài `1–8s` (`PlayerFactory.createFadeOutPlayer`), giữ nguyên `ExoPlayer` chính gắn `MediaSession` (không gián đoạn Bluetooth/AVRCP/Widget, không tốn RAM khi nghỉ). Tự động vô hiệu hóa khi **chất lượng gốc USB-C DAC** hoạt động, khi bật **Repeat One** hoặc **Sleep Timer hết bài**, và tự hủy sạch khi tạm dừng/tua tay; lưu DataStore + sao lưu/khôi phục JSON tương thích ngược, hiển thị dải chip ngang `Off / 1s..8s` trong `Settings` ngay dưới `Volume leveling`.
  - **Tinh chỉnh UX theo phản hồi người dùng:** rút gọn tên 2 chủ đề mới thành `Blue` / `Green` (`Xanh dương` / `Xanh lá`) cho gọn mắt; cập nhật cử chỉ kéo của `HorizontalBalanceSlider` yêu cầu trượt ngang rõ ràng vượt `touchSlop` (nhường ngay cử chỉ cuộn dọc) để khi cuộn màn `Settings` không bị chạm nhầm làm lệch cân bằng kênh.
  - **Kiểm chứng:** `ktlintCheck` xanh 100%, `216/216` unit test pass (+6 test mới trong `CrossfadeEngineAndBridgeTest` và kiểm tra round-trip/tương thích ngược `crossfadeSeconds` trong `BackupPayloadCodecTest`), `lintDebug` & `lintVitalRelease` 0 lỗi, APK release `3.48 MB` (`3,646,316 bytes`, SHA-256 `b7c6a3322de810e433435f05049f8e0bb227c36f0a582811f6b70631eb223a5c`), cài đè và khởi động nguội `140 ms` trên thiết bị thật API 37 với **`0` crash**. *(Lưu ý: cần thử nghe thực tế bằng tai để kiểm chứng cảm giác chuyển bài khi bật Crossfade `3–5s` và khi cắm USB-C DAC.)*

## v1.12.1 (2027-01-02)
- **Hoàn tất `M17 / T-60` — Bộ sưu tập chủ đề mở rộng & tinh chỉnh `Album ambient glow` / `Settings`:**
  - **3 chủ đề mới trong `ThemePickerSheet`:** bổ sung **`Midnight Blue`** (`Xanh nửa đêm`, nền hải quân OLED + nhấn sapphire + glow/gradient riêng), **`Forest Green`** (`Rừng đêm`, nền lục thẫm OLED + nhấn ngọc lục bảo + glow/gradient riêng) và **`Material You`** (`dynamicDarkColorScheme`/`dynamicLightColorScheme` tự đồng bộ màu hình nền trên Android 12+ với swatch xem trước sống, tự fallback an toàn khi khôi phục sao lưu trên Android 7–11).
  - **Nâng cấp `Album ambient glow` & sắp xếp `Settings`:** tăng độ bão hòa, độ sáng an toàn và bán kính tỏa của ánh nền ảnh bìa trên `NowPlayingScreen` & `LyricsPanel` cho cảm giác đắm chìm rõ rệt hơn mà vẫn giữ tương phản chữ; đẩy mục **`Cân bằng kênh & Mono`** lên ngay trên mục `Lời bài hát` trong `Settings` để gom trọn nhóm điều khiển âm thanh liền mạch.
  - **Kiểm chứng:** `ktlintCheck` xanh 100%, `210/210` unit test pass (cập nhật biên độ test trong `AlbumAmbientColorExtractorTest` & round-trip `MIDNIGHT_BLUE` trong `BackupPayloadCodecTest`), `lintDebug` & `lintVitalRelease` 0 lỗi, APK release `3.48 MB` (`3,644,268 bytes`, SHA-256 `7cc979ce7627e37b06cb3e5bf4481078c4de1e22a74a4ee6f0d879876cf6af11`), cài đè và chụp kiểm chứng trực quan ánh nền mới trên thiết bị thật API 37 với **`0` crash**.

## v1.12.0 (2027-01-02)
- **Hoàn tất `M17 / T-59` — Màu nền thích ứng từ ảnh bìa (`Dynamic Ambient Color`) & tinh chỉnh UX:**
  - **Dynamic Ambient Color thuần Kotlin (không thêm thư viện ngoài):** thêm `AlbumAmbientColorExtractor` dùng histogram sắc độ 24 nhóm theo độ bão hòa & sáng từ mẫu `36×36 px` lấy thẳng từ cache Coil hiện có (LRU `128` mục, `0` đọc file trùng lặp, tự giữ nền gốc cho bìa đen trắng, tự định hình độ sáng/bão hòa an toàn cho cả nền tối lẫn nền sáng). Chuyển màu mượt `520 ms` trong `drawWithCache` trên cả **`NowPlayingScreen`** và **`LyricsPanel`**, có công tắc **`Ánh nền theo ảnh bìa`** (`Album ambient glow`) trong `Settings → Display & language` (lưu DataStore & sao lưu/khôi phục JSON).
  - **Tinh chỉnh bố cục theo phản hồi sử dụng:** dời biểu tượng trái tim yêu thích lên nằm gọn ngay cạnh tên bài hát trong `TrackRow`; chuyển thẻ **`Cân bằng kênh & Mono`** (`Channel balance & Mono`) từ màn Equalizer xuống vị trí dưới cùng của màn `Settings`.
  - **Kiểm chứng:** `ktlintCheck` xanh 100%, `210/210` unit test pass (+3 test mới trong `AlbumAmbientColorExtractorTest` phủ trích xuất màu nổi bật, fallback bìa đen trắng và giới hạn độ sáng/bão hoà cho nền tối/sáng + kiểm tra JSON backup), `lintDebug` & `lintVitalRelease` 0 lỗi, APK release `3.45 MB` (`3,615,788 bytes`, SHA-256 `7e185245b5f46abb97090a610148dec4670f0c402935a2317f97fe915f516454`), cài đè và chụp kiểm chứng trực quan ánh nền thích ứng trên thiết bị thật API 37 với **`0` crash**.

## v1.11.2 (2027-01-02)
- **Hoàn tất `M16 / T-58` (khép lại toàn bộ `M16`) — `A–Z` Fast Scroller, `L/R Balance` / `Mono` & biểu tượng yêu thích trên danh sách:**
  - **`A–Z` Fast Scroller mượt 120fps:** thêm `AlphabetIndexBuilder` (chuẩn hóa bỏ dấu tiếng Việt gồm `Đ`/`đ`, tự ánh xạ chỉ số hàng cho cả danh sách 1 cột trên điện thoại và lưới nhiều cột trên tablet, giữ đúng thứ tự A–Z / Z–A) và `AlphabetFastScroller` (highlight chữ cái đang xem qua `derivedStateOf`, bong bóng chữ nổi định vị hoàn toàn trong `graphicsLayer` không gây recompose, rung nhẹ khi đổi chữ) cho **`All tracks`**, **`Albums`** và **`Artists`** (`≥ 20` hàng, tự ẩn khi sắp xếp theo năm/thời lượng).
  - **`L/R Balance` & `Mono` downmix trong DSP 64-bit:** xử lý trực tiếp trên khung stereo trong `EqualizerDspBank` / `EqualizerAudioSink` không cấp phát bộ nhớ (Mono gộp `0.5 × (L + R)` không clip, Balance suy giảm kênh sạch không quá biên độ, ramp mượt `5 ms` khi kéo thanh hoặc bật/tắt Mono); hoạt động độc lập cả khi công tắc EQ 10 dải đang tắt và **tự động bypass 100% bit-exact** khi USB-C DAC bật chất lượng gốc; lưu bền vững trong DataStore & sao lưu/khôi phục JSON kèm thẻ **`Cân bằng kênh & Mono`** (`Channel balance & Mono`) có khấc rung 5% và chạm nhãn về giữa trên `EqualizerScreen`.
  - **Biểu tượng yêu thích trong Thư viện & Tìm kiếm:** hiển thị icon trái tim nhỏ bên phải `TrackRow` cho mọi bài hát đã đánh dấu yêu thích trên tất cả danh sách Library (`Folders`, `Albums`, `All tracks`, `Favorites`, `Playlists`, `History`) và `Search`.
  - **Kiểm chứng:** `ktlintCheck` xanh 100%, `207/207` unit test pass (+3 test mới trong `AlphabetIndexBuilderTest` và `EqualizerAudioSinkTest` phủ Mono / L-R Balance / USB DAC bit-exact bypass + kiểm tra backup JSON), `lintDebug` & `lintVitalRelease` 0 lỗi, APK release `3.45 MB` (`3,614,648 bytes`, SHA-256 `e41302016e26cc820aaf98be5c6031226462992b1da12b78fbc27fa7aad7446c`), cài đè xác minh trực tiếp trên thiết bị thật API 37 với **`0` crash**.

## v1.11.1 (2027-01-02)
- **Hoàn tất `M16 / T-57` — `Play Next` / `Add to Queue` & Giao diện `Favorites` ❤️:**
  - **Hàng đợi linh hoạt (`Play next` & `Add to queue`):** bổ sung `enqueuePlayNext` (chèn ngay sau bài đang phát) và `enqueueAtEnd` (nối cuối hàng đợi không ngắt bài đang phát, tự phát ngay nếu hàng đợi trống) trong `PlaybackController` với chuỗi coroutine tuần tự tránh race; gắn đầy đủ vào menu nhấn giữ của **bài hát, album, thư mục và playlist** kèm thông báo pill phản hồi và rung nhẹ.
  - **`Favorites` ❤️ toàn ứng dụng:** thêm nút trái tim có hiệu ứng nảy lò xo trên thanh trên của `NowPlayingScreen` (cạnh nút Queue, không chiếm chiều cao dọc) kèm thông báo trạng thái mượt; thêm chip duyệt **`Favorites`** (`Yêu thích`) ngay vị trí thứ 2 trong Thư viện với phạm vi sắp xếp độc lập (`LibrarySortScope.FAVORITES`, mặc định mới thích nhất lên đầu, cô lập bằng `flatMapLatest` giữ 0 lần nhóm lại ở các tab khác) và tuỳ chọn bật/tắt yêu thích ngay trong menu nhấn giữ bài hát; hiển thị số lượng bài yêu thích trong tóm tắt Sao lưu/Khôi phục JSON.
  - **Android Auto:** thêm mục gốc **`Favorites`** (`auto:favorites`, thứ tự mới thích nhất lên đầu, tự bỏ qua bài thiếu tệp và mở rộng trọn hàng đợi khi chạm phát).
  - **Kiểm chứng:** `ktlintCheck` xanh 100%, `204/204` unit test pass (+4 test mới cho `enqueuePlayNext`/`enqueueAtEnd`, `BrowserContentAssembler` Favorites và `AndroidAutoLibraryTree` Favorites), `lintDebug` & `lintVitalRelease` 0 lỗi, APK release `3.43 MB` (`3,594,160 bytes`, SHA-256 `febfa26107bf50bf02e099d22b76260bc656aca2c9efdcbda6f0badd3ff6f5e3`), cài đè và chụp kiểm chứng trực quan cả `Library` lẫn `NowPlaying` trên thiết bị thật API 37 với khởi động nguội `120 ms` và **`0` crash** *(Android Auto chưa kiểm thử trực tiếp trên DHU/xe)*.

## v1.11.0 (2027-01-02)
- **Hoàn tất `M16 / T-56` — Migration Room `v8 → v9` (`S-03` đa bộ nhớ & nền tảng dữ liệu `Favorites`, `D-17`):**
  - **`S-03` phân biệt `stableKey` theo volume lưu trữ:** thêm cột `volumeName` vào bảng `tracks` (`TrackEntity`, `Track`, `TrackCacheSnapshot`, `MIGRATION_8_9`), đọc `MediaStore.Audio.Media.VOLUME_NAME` (API 29+) hoặc tách volume từ `DATA` (API 24–28). Bộ nhớ trong chính giữ nguyên 100% khóa cũ (`"folder/file"`) để không làm mất dữ liệu `track_overrides`, `lyrics`, `playlists`, `play_history` hay kích hoạt quét lại; thẻ nhớ SD gắn ngoài được gắn tiền tố `vol:<id>://` (kế thừa sang bài ảo CUE `#cue:nn`), đồng thời cô lập truy vấn sidecar `.cue` theo `(volumeName, relativeFolderPath)`.
  - **Nền tảng dữ liệu `Favorites` (`favorite_tracks`):** thêm bảng `favorite_tracks(stableKey, addedAtMs)` kèm chỉ mục `index_favorite_tracks_addedAtMs`, `FavoriteDao`, `FavoritesRepository` (tuần tự hóa ghi bằng `Mutex`) và đấu nối vào `AppContainer`, xuất schema Room `9.json`.
  - **Sao lưu & khôi phục JSON (`BackupPayloadCodec` & `BackupRestoreRepository`):** bổ sung mảng `"favorites"` tuỳ chọn trong `schemaVersion = 1` (tương thích ngược 100% với file backup cũ chưa có `"favorites"`), ghi/khôi phục nguyên tử trong cùng SQLite transaction.
  - **Kiểm chứng:** `ktlintCheck` xanh 100%, `200/200` unit test pass (+6 test mới phủ `S-03` đa volume/legacy API 24–28/CUE, `MIGRATION_8_9`, schema `9.json`, `FavoritesRepository` và round-trip/tương thích ngược JSON backup), `lintDebug` & `lintVitalRelease` 0 lỗi, APK release `3.42 MB` (`3,588,128 bytes`, SHA-256 `9d515f47a2f283bf30c2bd591d5e45d36066442c59cf8bda44d0430ee4e403cc`), cài đè xác minh nâng cấp trực tiếp Room `v8 → v9` (`v1.10.1 → v1.11.0`) trên thiết bị thật API 37 với khởi động nguội `145 ms` và **`0` crash**. *(Lưu ý: trường hợp có thẻ nhớ SD gắn ngoài mới được xác minh bằng unit test vì thiết bị test không có khe cắm thẻ nhớ.)*

## v1.10.1 (2026-12-27)
- **Thiết kế lại toàn diện giao diện Responsive cho máy tính bảng (giữ nguyên 100% bố cục điện thoại `< 600 dp`):**
  - **Thư viện, Album Grid Card & Header:** bổ sung thẻ ảnh bìa vuông lớn `AlbumGridCard` (**4 cột dọc / 5–6 cột ngang** trên tablet), tự chia **2–3 cột** cho `Folders`/`Artists`/`Genres`/`Years`/`Playlists`, **2 cột** cho `All tracks` màn ngang, căn giữa danh sách chi tiết & `History` (`max 880 dp`), và tăng độ phân giải giải mã nền `BrowserHeader` lên `1024 px` trên tablet để loại bỏ vỡ hạt.
  - **Thanh điều hướng & MiniPlayer nổi:** gom gọn 4 tab thanh đáy vào giữa (`max 560 dp`) trên tablet dọc; `MiniPlayerBar` chuyển sang dạng thanh nổi căn giữa (`max 680 dp`) kèm thêm nút **Previous** trên tablet.
  - **Now Playing & Lyrics 2 cột:** khóa `HorizontalPager` vừa đúng khung ảnh bìa dọc (sửa dứt điểm lỗi lòi nửa ảnh bìa bài kế tiếp bên phải), căn giữa cặp `Ảnh bìa | Điều khiển` màn ngang (`max 1120 dp`), căn giữa cột lời bài hát màn dọc (`max 700 dp`) và bổ sung bố cục **Lyrics 2 cột song song** trên tablet ngang (trái: ảnh bìa + tiêu đề + thanh tua + Play; phải: lời bài hát lớn).
  - **Settings, Equalizer & Search:** sửa triệt để lỗi thứ tự modifier `.widthIn(max).fillMaxWidth()` trên cả 5 màn hình lớn; chuyển **Settings màn ngang** (`≥ 1040 dp`) sang **lưới 2 cột thẻ cân đối**; đổi nhãn `"Phone speaker"` → `"Device speaker"` (`"Loa thiết bị"`).
- **Cập nhật toàn diện `README.md` & `README.vi.md` (chuẩn Portfolio):** cập nhật đủ toàn bộ tính năng mới nhất (Playlists/`.m3u`, `.cue`, Sleep Timer, Widget, Folder Cover Art, History, JSON Backup, Android Auto, Tablet UI) và bổ sung mục **Engineering & Architecture** trình bày chi tiết giải pháp DSP 64-bit, USB-C DAC, 120 Hz zero-recomposition, bảo mật và số liệu benchmark thực tế.
- **Kiểm chứng:** `ktlintCheck` xanh 100%, `194/194` unit test pass, `8/8` Compose UI Test pass trên emulator API 37 (kèm kiểm chứng `AlbumGridCard` trên viewport `1024×768 dp`), `lintDebug` & `lintVitalRelease` 0 lỗi, APK release `3.41 MB` (`3,571,744 bytes`, SHA-256 `9e7f0a8153791c2f80eefabddf4259bf4e59eece8316c209144faeb549fc4e03`), cài đè và chụp kiểm chứng trực tiếp 11 màn hình (6 dọc + 5 ngang) trên máy tính bảng thật với **`0` crash**.

## v1.10.0 (2026-12-20)
- **Hoàn tất toàn bộ `M15` (`T-48` → `T-55`) — Đợt Audit hiệu năng, bảo mật & chuẩn hóa mã nguồn toàn dự án:**
  - **Tổng kết số đo Trước (`v1.9.1`) → Sau (`v1.10.0`) trên thiết bị thật API 37 @ 120 Hz (`3.550` bài) & JVM (`20.000` bài):**
    - **Bộ nhớ RAM (`meminfo`, 1 lượt đo mỗi mốc):** đỉnh khi cuộn Folders + Albums `269.9 → 177.3 MB` (`-92.6 MB` / `-34.3%`); mức ổn định `219.3 → 166.8 MB` (`-52.5 MB` / `-23.9%`); cuộn `All tracks` `255.7 → 195.6 MB` (`-60.1 MB` / `-23.5%`, Graphics `-35.6%`).
    - **Độ mượt cuộn 120 Hz (`gfxinfo`):** `Albums` cache ấm đạt **`0.00%` janky** (`0 / 3.886`, legacy giảm `1.32% → 0.57%`, GPU p99 `6 → 4 ms`), `All tracks` đạt **`0.00%` janky** (`0 / 4.252`), `0` Missed Vsync và `0` Slow bitmap uploads.
    - **Khởi động & dung lượng:** Cold start trung vị **`134.5 ms`** (ngang `v1.9.1` trong sai số đo) với **`TTFD = TTID`** (vẽ đủ thư viện ngay khung đầu), Warm start **`45.0 ms`**; APK release **`3.41 MB`** (`3,571,752 bytes`, chỉ `+14 KB` / `+0.39%`, SHA-256 `d6da1c19f7876f664f0affe39e28cbb614f49764a292593b1b71ca644b960197`).
    - **Pipeline 20.000 bài (JVM):** `autoAlbumOpen` **`-82.3%`** (`8.44 → 1.49 ms`), `autoSearch` **`-58.5%`**, `searchCold` **`-53.3%`**, `searchBuildIndex` **`-32.4%`**.
  - **Kiểm chứng phát hành:** `ktlintCheck` xanh 100%, `194/194` unit test pass, `8/8` Compose UI Test pass trên emulator API 37 (gồm test khóa kích thước ảnh hàng `66 dp`), `lintDebug` (`0` cảnh báo `UnusedResources`) & `lintVitalRelease` 0 lỗi, xác minh trực tiếp bản release trên thiết bị thật (`0` crash).
- **Hoàn tất `M15 / T-54` (Tách `PlaybackService` có chọn lọc theo trách nhiệm):**
  - Tách `PlaybackService.kt` (`1.175 → 764` dòng) thành 3 thành phần độc lập rõ ranh giới: `PlaybackSleepTimerBridge` (vòng lặp đếm ngược không đánh thức, fade-out 5 giây, bypass USB DAC và dừng cuối bài), `PlaybackHistoryBridge` (mốc 15 giây, flush khi tạm dừng và đồng bộ live listening session) và `PlaybackLibraryCallback` (toàn bộ `MediaLibrarySession.Callback`, kiểm soát quyền `S-02` và duyệt/tìm kiếm Android Auto).
  - Bổ sung 7 unit test coroutine mới (`PlaybackSleepTimerBridgeTest` + `PlaybackHistoryBridgeTest`) phủ chặt vòng lặp hẹn giờ, bypass DAC, hủy giữa chừng fade, dừng cuối bài, mốc 15 giây và Repeat One.
  - **Kiểm chứng:** `ktlintCheck` xanh 100%, `194/194` unit test pass, `lintDebug` & `lintVitalRelease` 0 lỗi, APK release giữ nguyên **`3,571,752 bytes`** (tăng `0 byte`), xác minh trực tiếp MediaSession hoạt động sạch trên thiết bị thật (`0` crash).
- **Hoàn tất `M15 / T-53` (Chuẩn hóa Format `.editorconfig` + `ktlint`, Lint `UnusedResources` & CI Gate, `D-16`):**
  - Thêm `.editorconfig` chuẩn hóa Kotlin/Compose (4 spaces, LF, `max_line_length = 120`, `ktlint_code_style = android_studio`, cho phép trailing comma & tên `@Composable` PascalCase, cấm wildcard import), tích hợp `org.jlleitschuh.gradle.ktlint` (`15.0.1`), bật cảnh báo `UnusedResources` của Android Lint và bổ sung `ktlintCheck` vào GitHub Actions CI (`9c7a1f9`).
  - Áp dụng **1 commit format thuần** (`97a1ba6`) trên toàn bộ source/test không thay đổi logic, đồng thời sửa lỗi lệch thụt lề tồn đọng trong `BrowserScreen.kt`.
  - **Kiểm chứng:** `ktlintCheck` xanh 100%, `187/187` unit test pass, `lintDebug` (`0` cảnh báo `UnusedResources`) & `lintVitalRelease` 0 lỗi, `assembleRelease` giữ nguyên **`3,571,752 bytes`** (tăng `0 byte`).
- **Hoàn tất `M15 / T-52` (Dọn mã chết, `NicheeDimens`, Tái sử dụng `A-01`–`A-04` & Accessibility):**
  - **Dọn mã chết:** xóa **`237` dòng mã chết** đã xác minh (`BrowserNavigationHistory`, `FolderViewMode`/`folderViewModes`/`toggleFolderViewMode`/`canToggleViewMode`/`currentFolderViewMode`, `BrowserViewModel.rescanLibrary`, `SettingsViewModel.toggleFolderIncluded`/`clearExcludedFolders`/`setRootFolder`, `onSelectRootFolder`, `Track.toEntity`, `LyricsDao.deleteByStableKey`, `AudioOutputInfo.bitPerfectActive`) và **9 cặp chuỗi EN/VI không còn dùng**.
  - **Tái sử dụng & Design Tokens (`A-01`–`A-04`):** tạo `NicheeDimens` tinh gọn và component nguồn duy nhất `MediaRowArtwork` đồng bộ ảnh hàng **`66 dp`**, icon dự phòng **`26 dp`**, bo **`10 dp`**, khoảng cách **`14 dp`** cho `AlbumRow`, `FolderRow` (bỏ `Box` bọc thừa), `TrackRow`, `CategoryGroupRow` và `PlaylistRow`; gộp `ActionMenuRow` vào `ActionDialogRow`, dùng chung `ClearListeningHistoryDialog` trong Settings, và gộp `formatDb`/`formatCompactDb`.
  - **Accessibility & Kiểm chứng:** thêm `contentDescription` (`cd_expand_folder`/`cd_collapse_folder`) và nâng vùng chạm lên `48 dp` cho nút mở rộng thư mục, các nút di chuyển/xóa trong `QueueSheet`, nút xóa lịch sử nghe và tăng vùng chạm nút xóa chip preset EQ; thêm test `mediaRowsShareUniform66dpArtworkSize` trong `ResponsiveLayoutComposeTest`; `187/187` unit test pass, `lintDebug` & `lintVitalRelease` 0 lỗi, chụp xác minh trực tiếp hàng `66 dp` trên thiết bị thật (`0` crash, APK giảm nhẹ `2.3 KB`).
- **Hoàn tất `M15 / T-51` (Pin tắt màn hình `H-05`/`H-08`, Bộ nhớ UI `H-04` & `ReportDrawnWhen` `H-07`):**
  - **Pin khi tắt màn hình (`H-05` & `H-08`):** bọc `repeatOnLifecycle(Lifecycle.State.STARTED)` cho `WaveformSeekBar`, `MiniPlayerProgressBar`, `LiveListeningTimeColumn` và helper gộp `rememberSleepTimerRemainingMs` (chấm dứt `14.400` lần đánh thức Binder IPC/giờ và tick `1s` khi tắt màn hình); cô lập `SleepTimerSettingsRow` khỏi top-level Settings; sửa `PlaybackService` hẹn giờ ngủ ngủ thẳng tới cửa sổ fade `5s` thay vì đánh thức mỗi `1s`.
  - **Bộ nhớ ảnh bìa, cache UI & TTFD (`H-04` & `H-07`):** sửa `PlaylistRow` truyền `size = 62.dp` (tránh giải mã `900×900 px`, giảm **12.4×** RAM bitmap), hạ backdrop `BrowserHeader` về `512 px`, chuyển gradient `HistoryStatsRowCard` vào `drawWithCache` theo tỷ lệ màn hình, `remember` fade brush trong `SleepTimerSheet`, `remember` `playableIndexByEntryId` và giới hạn tối đa `24` mục cache cuộn trong `BrowserScreen`; thêm `ReportDrawnWhen` trong `LibraryTabHost`.
  - **Kiểm chứng:** `188/188` unit test pass, `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh trực tiếp bản release trên thiết bị thật API 37 đo **`Fully drawn` (TTFD) `119–143 ms`** (trung vị **`122 ms`**, xác nhận không cần Baseline Profile), **`0` crash**.
- **Hoàn tất `M15 / T-50` (Tối ưu Data & Pipeline `H-01`–`H-03` theo số đo):**
  - **`H-01` (`BrowserViewModel` & `BrowserContentAssembler`):** tách nhánh `historyFlow`/`playlistsFlow` khỏi `contentFlow` bằng `flatMapLatest` (giảm về **`0`** lần nhóm/sắp xếp lại thư viện mỗi 15 giây nghe khi ở các tab khác), trích xuất `BrowserContentAssembler` thuần Kotlin (giảm `BrowserViewModel` ~490 dòng), tự dọn `optimisticSortModes` khi DataStore đồng bộ, đẩy `openAlbumForTrack` khỏi Main thread và rút gọn chọn nhiều thư mục từ `O(K·N)` về `O(N)`.
  - **`H-02` & `H-03` (Room Transactions, Snapshot & Android Auto):** gom toàn bộ ghi/xóa của `MediaStoreScanner` vào 1 `@Transaction` duy nhất (`TrackDao.applyScanChanges`, giảm ~20 lần phát lại bảng `tracks` ở 20k bài về **`1`**), bọc `@Transaction` cho thao tác nhiều bước của `PlaylistDao` & `MetadataOverrideDao`; giới hạn cửa sổ lưu `queueTrackIds` tối đa `500` bài quanh vị trí đang phát (`~200 KB → ≤ 3 KB`); bổ sung đường nhanh không cấp phát cho `PathNormalizer`, ASCII fast-path + thoát sớm cho `LibrarySearchEngine`, lọc trước thư mục cho `AndroidAutoLibraryTree.findAlbumById`, fast-path `auto:root` bỏ qua 6 query DB và hủy `catalogJob` cũ trong `PlaybackController`.
  - **Số đo Trước/Sau (`20.000` bài JVM):** `autoAlbumOpen` `8.44 → 1.49 ms` (**`-82.3%`**), `autoSearch` `18.64 → 7.73 ms` (**`-58.5%`**), `searchCold` `18.20 → 8.50 ms` (**`-53.3%`**), `searchBuildIndex` `18.93 → 12.79 ms` (**`-32.4%`**). `188/188` unit test pass, `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh cài đè bản release trên thiết bị thật.
- **Hoàn tất `M15 / T-49` (Bảo mật `S-01`/`S-02`, `.m3u` `S-04` & đóng toàn bộ nhóm `Must Fix`):**
  - **Bảo mật (`S-01` & `S-02`):** tách 3 hành động điều khiển widget (`ACTION_PLAY_PAUSE`, `ACTION_NEXT`, `ACTION_PREV`) sang `NicheeWidgetActionReceiver` (`android:exported="false"`), giữ `NicheeMusicWidgetProvider` chỉ nhận `APPWIDGET_UPDATE`; bổ sung `MediaCallerAccessPolicy` trên `PlaybackService` khóa duyệt cây thư viện, chặn lệnh widget nội bộ và chặn truyền trực tiếp URI ngoài vào `ExoPlayer` đối với ứng dụng thứ ba không tin cậy trong khi giữ nguyên điều khiển phát cơ bản cho hệ thống & Android Auto.
  - **An toàn dữ liệu, Lyrics, CUE & M3U (`S-04`):** bắt buộc khớp `"app": "nichee"` và chống tràn số `schemaVersion` khi khôi phục JSON, khôi phục đủ dải AutoEQ (`-20..12 dB`, `10–24.000 Hz`) & chuẩn hóa đường dẫn sao lưu; sửa lỗi NetEase trả `"lyric": null` bị lưu thành chuỗi `"null"`, lọc thư mục `.lrc` trên Android 7–9 & bỏ qua bài CUE, giữ nguyên từ đầu tiên trước thẻ `<mm:ss.xx>` trong ELRC; hỗ trợ `.m3u` mã hóa UTF-8/UTF-16/Windows-1252 và giữ nguyên dấu `+` / tiền tố `File://`; tuần tự hóa ghi/xóa lịch sử nghe bằng `Mutex`; tự dọn bài ảo `.cue` ma khi `.cue` bị xóa hoặc bấm Rescan; không nuốt `CancellationException`.
  - **Playback, Widget & Giao diện:** sửa lỗi thanh kéo lời bài hát đứng số thời gian (`SlimLyricsTimeRow`), sửa `CoverArtCarousel` giữ `pages` cũ sau khi thêm bài vào hàng đợi, hỗ trợ dải `-20.0..+12.0 dB` cho thanh kéo & hộp thoại nhập Preamp AutoEQ; thêm `EqualizerSinkController.updateConfigIfUninitialized` tránh mất cấu hình EQ khi khởi động lạnh cùng USB DAC; sửa thứ tự khởi tạo `controllerListener`, xử lý `onDisconnected` và tự unbind `MediaController` khi ở nền & tạm dừng; tuần tự hóa render widget kèm timeout `8s`; sửa `AndroidAutoLibraryTree.getItem()` cho nút thư mục & lọc thư mục ẩn khi khôi phục phát lại.
  - **Kiểm chứng:** `184/184` unit test pass (+11 test hồi quy mới gồm `MediaCallerAccessPolicyTest`), `lintDebug` & `lintVitalRelease` 0 lỗi, `assembleRelease` (`3.39 MB`) cài đè và chạy sạch không crash trên thiết bị thật *(chưa kiểm thử Android Auto DHU)*.
- **Hoàn tất `M15 / T-48` (Baseline hiệu năng & `ponytail-audit` toàn dự án, chỉ đọc — không thay đổi mã sản phẩm):**
  - Đo hiệu năng thực tế bản release `v1.9.1` trên thiết bị thật API 37 @ 120 Hz (`3.550` bài: khởi động nguội `124.5 ms`, ấm `42.5 ms`, cuộn `Folders` `0.05%` / `Albums` `0.03%–0.04%` / `All tracks` `0.00%` janky, PSS `121.2 → 219.3–255.7 MB`, APK `3.39 MB`).
  - Thêm bộ micro-benchmark thuần Kotlin `PerformanceBaselineBenchmarkTest` cho mốc `3.500` và `20.000` bài; xuất báo cáo Compose Compiler stability (`0` composable restartable không thể skip, `100%` lambda memoize → bác bỏ giả thuyết `H-06`).
  - Ghi nhận toàn bộ bảng số liệu và sổ lỗi `ponytail-audit` theo thứ tự ưu tiên vào `docs/PERF_BASELINE.md` và cập nhật lộ trình `M15 (T-48 → T-55)` vào `docs/ROADMAP.md`.

## v1.9.1 (2026-12-20)
- **Bộ kiểm thử giao diện Compose UI Test đa kích thước (`M14 / T-41`, `D-15` — hoàn tất toàn bộ `M14`):**
  - Thêm bộ `ResponsiveLayoutComposeTest` (`androidTestImplementation`, tăng `0 byte` cho APK release) kiểm tra tự động `NowPlayingScreen`, `BrowserScreen` (`History` + `Albums`) và `MenuAndAudioOutputScreen` trên cả 4 kích thước màn hình chuẩn bằng `DeviceConfigurationOverride.ForcedSize`: Điện thoại dọc (`390×844 dp`), Chia đôi màn hình (`390×420 dp`), Điện thoại xoay ngang (`844×390 dp`) và Máy tính bảng (`1024×768 dp`).
- **Sửa lỗi nút `Lyrics` bị ẩn khi chia đôi màn hình điện thoại trên `NowPlayingScreen`:**
  - Được phát hiện trực tiếp bởi bộ Compose UI Test mới: khi màn hình thấp (`< 500 dp`) nhưng hẹp (`< 600 dp`, chế độ chia đôi màn hình), điều kiện `!isCompactHeight` trước đây ẩn mất nút `Lyrics` ở đáy trong khi nhánh ngang `isWide` không chạy. Đã sửa sang điều kiện `!isWideCompact` để nút `Lyrics` luôn hiển thị gọn gàng trên mọi tỷ lệ màn hình.
- **Kiểm chứng:** `172/172` unit test + `7/7` Compose UI Test chạy xanh trực tiếp trên emulator API 37 (đã tắt sạch emulator sau khi test), `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh cài đè bản release `v1.9.1` (`3.39 MB`, `3,557,744 bytes` — tăng `0 byte`) trên thiết bị thật với 0 lỗi `AndroidRuntime`.

## v1.9.0 (2026-12-20)
- **Hỗ trợ Android Auto (`MediaLibraryService`) & kiểm chứng ma trận tương thích (`M14 / T-39`):**
  - Nâng cấp `PlaybackService` từ `MediaSessionService` lên `MediaLibraryService` (`MediaLibrarySession.Callback`), khai báo đầy đủ `automotive_app_desc.xml` (`com.google.android.gms.car.application`) và intent-filter `MediaLibraryService` + `MEDIA_PLAY_FROM_SEARCH` đạt chuẩn lint chính thức của Android Auto.
  - Xây dựng cây duyệt thuần Kotlin `AndroidAutoLibraryTree` với 4 mục gốc chuẩn xe hơi: **`Recent`** (ưu tiên lịch sử nghe gần đây, fallback mới thêm), **`Folders`** (giữ trọn tên thư mục đổi và duyệt đệ quy), **`Albums`** (gợi ý lưới) và **`Playlists`** (bỏ qua an toàn bài thiếu tệp).
  - Hỗ trợ tìm kiếm offline bằng giọng nói/bàn phím bỏ dấu tiếng Việt & Unicode (`onSearch` / `onGetSearchResult` qua `LibrarySearchEngine`), phân trang an toàn và tự mở rộng toàn bộ hàng đợi album/playlist/thư mục khi chọn bài (`onSetMediaItems`), đồng thời đi thẳng không tốn chi phí với các lệnh phát từ giao diện điện thoại.
- **Kiểm chứng:** 172/172 unit test đạt (thêm `AndroidAutoLibraryTreeTest` phủ 4 mục gốc, fallback Recent, tên thư mục đổi, mở rộng hàng đợi album/playlist/thư mục, tìm kiếm bỏ dấu và phân trang biên), `lintDebug` & `lintVitalRelease` 0 lỗi (đạt kiểm tra `MissingIntentFilterForMediaSearch`), xác minh cài đè & chạy mượt bản release `v1.9.0` (`3.39 MB`) trên **cả emulator Android 7.0 (API 24 `minSdk`, SQLite 3.9, 0 crash)** lẫn **thiết bị thật Android 17 (API 37, xác nhận đăng ký `MediaLibraryService` & `MEDIA_PLAY_FROM_SEARCH`, 0 crash)**. *(Lưu ý: chưa kiểm thử giao diện trực tiếp trên màn hình xe / Desktop Head Unit.)*

## v1.8.4 (2026-12-20)
- **Đánh bóng giao diện `Lịch sử` (`History`) & đồng bộ thời gian nghe trực tiếp:**
  - Gỡ bỏ thẻ tiêu đề trên cùng để màn `History` gọn thoáng hơn; bỏ viền khung quanh thẻ thống kê `Plays · Tracks · Listening time` và chuyển sang nền **gradient cam trầm tan dần sang đen** mượt mắt.
  - Đồng bộ **`Listening time` nhảy giây trực tiếp theo bài đang phát (`Now Playing`)** qua luồng trạng thái nhẹ `LiveListeningSession` (tự dừng ngay khi tạm dừng, chuyển tiếp mượt không giật khi ghi vào Room và chỉ recompose đúng 1 nhãn số).
  - Nới rộng khoảng thở giữa thẻ thống kê, tiêu đề `Quick filters`, 3 viên lọc và danh sách bài bên dưới cho bố cục cân đối hơn.
  - Đẩy chip duyệt **`History`** xuống vị trí cuối cùng của dải chế độ duyệt (ngay sau `Years`).
- **Kiểm chứng:** 167/167 unit test đạt (thêm test `liveSessionSnapshot` kiểm tra đồng bộ thời gian nghe trực tiếp & reset liền mạch sau khi commit trong `PlayHistoryAndStatsTest`), `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh trực tiếp trên thiết bị thật (chip `History` sau `Years`, thẻ thống kê gradient không viền, đồng hồ `Listening time` nhảy thực tế `0:00 → 0:05` đồng bộ khi phát nhạc, 0 lỗi `AndroidRuntime`, APK release `3.38 MB`).

## v1.8.3 (2026-12-20)
- **Sao lưu & Khôi phục JSON 100% offline (`M13 / T-38` — hoàn tất toàn bộ `M13`):**
  - Thêm bộ mã hoá/giải mã JSON RFC 8259 thuần Kotlin (`MinimalJson`, `BackupPayloadCodec`) không thêm dependency ngoài, khóa mọi tham chiếu bài hát theo `stableKey` (hỗ trợ cả bài ảo `.cue`), có `schemaVersion = 1`, bỏ qua trường lạ cho tương thích tiến và **tuyệt đối không ghi bất kỳ thông tin thiết bị nào** vào tệp sao lưu.
  - Lưu trữ đầy đủ: tên thư mục đã đổi (`folder_aliases`), chỉnh sửa tag nội bộ (`track_overrides`), thư mục ẩn, thư mục gốc, toàn bộ Playlist, Lịch sử & lượt nghe, cấu hình & preset EQ tự lưu, cùng các cài đặt chính của ứng dụng.
  - Sử dụng `CreateDocument` / `OpenDocument` chuẩn Android (không xin thêm quyền), xuất tệp `nichee-backup-YYYY-MM-DD.json` và khôi phục toàn bộ bảng Room trong **1 transaction nguyên tử duy nhất** kèm đồng bộ live vào Equalizer DSP; đặt gọn trong **`Cài đặt → Khác → Sao lưu & khôi phục`** (`Settings → Misc → Backup & restore`) có hộp thoại xác nhận trước khi ghi đè.
- **Nâng cấp giao diện mục `Lịch sử` (`History`) tri ân hành trình nghe & tối ưu ngưỡng 15 giây:**
  - Thiết kế lại phần đầu mục `History` với thẻ hero **"Hành trình nghe nhạc"** (`Your listening journey`) có đĩa than phát sáng ánh cam vẽ hoàn toàn bằng Compose `Canvas` (0 KB tài nguyên ảnh), thẻ thống kê 3 cột có icon cam & vạch ngăn mảnh (`Lượt nghe` / `Bài đã nghe` / `Thời gian nghe`), và dải `Bộ lọc nhanh` dạng viên thuốc nổi bật vừa khít 1 hàng.
  - Giảm ngưỡng ghi nhận lượt nghe mặc định trong `PlayHistoryTracker` từ 30 giây xuống **15 giây** (hoặc 50% với bài ngắn), và cập nhật thông điệp trạng thái trống ngắn gọn hài hước (`Too quiet in here.` / `Ở đây yên ắng quá.` và `Nothing on loop yet.` / `Chưa có bài tủ nào cả.`).
- **Kiểm chứng:** 166/166 unit test đạt (thêm `BackupPayloadCodecTest` phủ round-trip Unicode/CUE/EQ, kiểm tra bỏ qua trường lạ, từ chối JSON hỏng/`schemaVersion` không hợp lệ và khẳng định 0 trường định danh thiết bị; cập nhật `PlayHistoryAndStatsTest` ngưỡng 15 giây), `lintDebug` & `lintVitalRelease` 0 lỗi, chụp xác minh trực tiếp giao diện `History` mới và bảng `Backup & restore` trên thiết bị thật với 0 lỗi `AndroidRuntime` (APK release `3.38 MB`).

## v1.8.2 (2026-12-20)
- **Lịch sử & Thống kê nghe 100% offline (`M13 / T-37`, Room `v8`):**
  - Thêm bảng `play_history` trong Room `v8` (`MIGRATION_7_8`, xuất schema `8.json`, có chỉ mục `lastPlayedAtMs` và `(playCount, lastPlayedAtMs)`) khóa theo `stableKey` để giữ trọn lượt nghe kể cả khi MediaStore đổi ID hoặc khi nghe các bài ảo `.cue` (`#cue:nn`), hoàn toàn offline trên thiết bị.
  - Thêm máy trạng thái `PlayHistoryTracker` thuần Kotlin chạy trong `PlaybackService` bằng bộ hẹn giờ một lần (không polling tiêu pin): chỉ tính lượt phát khi thời gian nghe thực tế đạt `min(30 giây, 50% thời lượng bài)` — tua nhanh qua bài không bao giờ bị tính nhầm, tạm dừng/phát tiếp được cộng dồn chính xác và lặp lại bài tự đặt lại cho lượt mới.
  - Thêm mục duyệt **`Lịch sử`** (`History`) trên thanh chế độ thư viện gồm thẻ thống kê gọn (tổng lượt nghe, số bài đã nghe, tổng thời gian nghe) và 3 tab lọc **`Nghe gần đây`** (`Recently played`), **`Nghe nhiều`** (`Most played`, kèm huy hiệu số lượt phát) và **`Mới thêm`** (`Recently added`).
  - Thêm nút **`Xóa lịch sử nghe`** (`Clear listening history`) kèm hộp thoại xác nhận trong `Cài đặt → Khác` (`Settings → Misc`) và ngay trên thẻ thống kê của mục `Lịch sử` (tuyệt đối không đụng vào tệp nhạc gốc hay playlist).
- **Kiểm chứng:** 163/163 unit test đạt (thêm `PlayHistoryAndStatsTest` phủ ngưỡng 30s/50%, chống tính nhầm khi tua/bỏ qua, cộng dồn tạm dừng/phát tiếp, lặp bài, giữ trạng thái khi recreate player, xếp hạng `Recently Played`/`Most Played`/`Recently Added` theo `stableKey` và kiểm chứng schema Room `8.json`), `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh trực tiếp nâng cấp cài đè Room `v7 → v8`, giao diện `History` và `Settings → Misc` trên thiết bị thật với 0 lỗi `AndroidRuntime` (APK release `3.34 MB`).

## v1.8.1 (2026-12-20)
- **Hỗ trợ Ảnh bìa thư mục (`M13 / T-36`, `D-13`, không xin thêm quyền):**
  - Mở rộng `EmbeddedCoverArtFetcher` thành chuỗi tải ảnh bìa chỉ đọc 3 tầng: (1) ảnh nhúng trong tệp nhạc (`MediaMetadataRetriever`), (2) ảnh bìa thư mục qua `ContentResolver.loadThumbnail` (API 29+, chạy trong `MediaProvider` không cần thêm quyền `READ_MEDIA_IMAGES`), và (3) bộ khớp tên `FolderCoverMatcher` thuần Kotlin (`cover.*` → `folder.*` → `front.*` → `album*.*` → `artwork/jacket.*` → `*_cover.*`/`*_front.*` → ảnh duy nhất hợp lệ, luôn loại trừ tệp ẩn và thư mục `.thumbnails`).
  - Hỗ trợ tự động tìm ảnh bìa ở thư mục album cha cho các album nhiều đĩa (`CD1`, `DISC 01`, `Disc 2`, ...) dựa trên quy tắc gộp đĩa sẵn có.
  - Tự động thu gọn ảnh bìa thư mục dung lượng lớn (tối đa `768 px`, JPEG chất lượng 90) và lưu vào Coil `DiskCache` theo khóa chung của album kèm bộ nhớ đệm LRU theo thư mục, giữ cuộn danh sách mượt 120fps; bấm *Quét lại thư viện* tự làm mới bộ nhớ đệm để nhận ngay ảnh bìa mới thêm.
  - Bổ sung fallback `loadThumbnail` (`<= 144×144 px`) trong `WidgetArtworkLoader` giúp Widget màn hình chính hiển thị được ảnh bìa thư mục cho album không có ảnh nhúng.
- **Kiểm chứng:** 157/157 unit test đạt (thêm `FolderCoverMatcherTest` phủ thứ tự ưu tiên tên ảnh, tie-break định dạng, loại bỏ tệp ẩn/`.thumbnails` và suy luận thư mục cha cho album nhiều đĩa), 0 cảnh báo biên dịch, `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh trực tiếp cài đặt và cuộn mượt thư viện thực tế 3.531 bài trên thiết bị thật với 0 lỗi `AndroidRuntime` (APK release `3.31 MB`).

## v1.8.0 (2026-12-20)
- **Hỗ trợ Album 1 tệp FLAC + `.cue` (`M13 / T-35`, Room `v7`):**
  - Thêm bộ phân tích `CueSheetParser` thuần Kotlin hỗ trợ đọc theo thứ tự ưu tiên: thẻ `CUESHEET` nhúng trong Vorbis Comment của tệp FLAC, tệp `.cue` đặt cạnh tệp nhạc qua `MediaStore.Files` (không xin thêm quyền mới), và khối nhị phân `METADATA_BLOCK_CUESHEET` (block type 5, RFC 9639) của FLAC.
  - Hỗ trợ đầy đủ mốc khung CD `MM:SS:FF` (75 khung/giây), `INDEX 00` (pregap) & `INDEX 01`, nhiều khối `FILE` (bao gồm cả `.cue` kiểu EAC multi-file không tách nhầm tệp lẻ), khớp tên không phân biệt đuôi (`.wav` ↔ `.flac`), giải mã Unicode an toàn (UTF-8 có/không BOM, UTF-16LE/BE, fallback Windows-1252).
  - Mở rộng album 1 tệp thành các bài ảo trong Room `v7` (`MIGRATION_6_7`, xuất schema `7.json`, thêm cột `sourceMediaId`, `clipStartMs`, `clipEndMs`) với `id` âm xác định và `stableKey` riêng dạng `#cue:01`, kế thừa trọn vẹn ảnh bìa, thông số Hi-Res và **album ReplayGain**; **tuyệt đối không cắt hay sửa tệp nhạc gốc**.
  - Phát mượt từng bài ảo bằng `MediaItem.ClippingConfiguration` của Media3 cho phép tua đúng mốc từ `0:00` và chuyển bài liền mạch (gapless) giữa các track trong cùng tệp ảnh FLAC, đồng thời tương thích đầy đủ với Playlist, Lyrics cache và chỉnh sửa thông tin nội bộ.
- **Kiểm chứng:** 151/151 unit test đạt (thêm `CueSheetParserAndVirtualTrackTest` phủ `INDEX 00/01`, Unicode UTF-8/UTF-16, EAC multi-file, FLAC Vorbis + binary block 5, mở rộng bài ảo + schema Room `7.json`), `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh trực tiếp nâng cấp cài đè Room `v6 → v7` và quét lại toàn bộ 3.531 bài (có sẵn nhiều `.cue` EAC multi-file) trên thiết bị thật với `0` lỗi SQLite/Room (APK release `3.31 MB`).

## v1.7.7 (2026-12-20)
- **Khôi phục tìm lời chạy từng chữ (`Word-synced` / `NetEase YRC`):**
  - Sửa lỗi nguồn tìm lời mở rộng NetEase không trả kết quả: chuyển endpoint tìm kiếm từ `/api/search/get/web` (đã bị mã hoá) sang `https://music.163.com/api/search/get` và endpoint tải lời sang `https://interface.music.163.com/api/song/lyric/v1?...&yv=0` kèm header `User-Agent` chuẩn.
  - Khi bật tuỳ chọn *Mở rộng tìm lời chạy từng chữ* trong Cài đặt, ứng dụng tự ưu tiên tải lời `Word-synced` (`NetEase YRC`) cho bài mới và hiển thị ngay trên cùng trong hộp thoại Tìm lời thủ công (các bài cũ đã lưu cache `Line-synced` chỉ cần bấm nút tải lại `↻` trong màn Lời bài hát để nâng cấp lên `Word-synced`).
- **Tối giản nút `Lyrics` trên màn hình dọc:** bỏ biểu tượng mũi tên `^` ở màn hình dọc để chỉ hiện chữ **`Lyrics`** căn giữa tuyệt đối dưới nút Phát; vẫn giữ nguyên `^ Lyrics` trên màn hình xoay ngang.
- **Kiểm chứng:** 145/145 unit test đạt (thêm test canh gác endpoint NetEase & luồng nâng cấp `Line-synced → Word-synced` trong `LyricsRepositoryTest`), `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh trực tiếp trên thiết bị thật đang cắm USB-C DAC (xác nhận đầu ra `PCM 24-bit @ 48 kHz`, EQ tự động bypass giữ âm thanh nguyên bản, điều khiển widget phát/tạm dừng mượt qua DAC, và tìm thấy thực tế kết quả `Word-synced` trên màn hình Tìm lời, 0 lỗi `AndroidRuntime`, APK release `3.31 MB`).

## v1.7.6 (2026-12-20)
- **Chuẩn hoá bố cục `Custom` Sleep Timer ở cả màn hình dọc và xoay ngang:**
  - Sửa thứ tự modifier `widthIn(max).fillMaxWidth()` để hộp thoại không bao giờ phình tràn ngang khi xoay màn hình; tự động chuyển bánh xe sang **3 dòng (`44dp`/dòng)** ở màn hình thấp/xoay ngang giúp `00 : 20 : 00` luôn căn giữa chuẩn 0px lệch trong khung chọn.
  - Tăng chiều cao và khoảng thở giữa tiêu đề `Custom` và khu vực bánh xe 5 dòng (`50dp`/dòng) ở màn hình dọc cho bố cục thoáng và sang hơn.
- **Cân đối lại màn hình Đang phát (`Now Playing`) & căn tâm chuẩn nút `Lyrics`:**
  - Gỡ bỏ vạch kéo ngang trên cùng của màn hình Đang phát để đẩy toàn bộ bố cục lên thoáng hơn, bổ sung khoảng trống cân đối giữa nút Phát và cụm `Lyrics` ở đáy.
  - Xếp dọc mũi tên `^` ngay phía trên chữ `Lyrics` giúp cả cụm đối xứng thẳng hàng tuyệt đối theo trục giữa của nút Phát.
- **Kiểm chứng:** 144/144 unit test đạt, `lintDebug` & `lintVitalRelease` 0 lỗi, chụp xác minh trực tiếp cả 3 trạng thái (Now Playing dọc, Custom dọc và Custom xoay ngang) trên thiết bị thật, 0 lỗi `AndroidRuntime`, APK release `3.31 MB`.

## v1.7.5 (2026-12-20)
- **Tối giản nút đếm ngược Hẹn giờ trên màn hình Đang phát (`Now Playing`):** bỏ nền viên thuốc màu cam quanh đồng hồ đếm ngược, giữ biểu tượng mặt trăng và thời gian đếm ngược trượt mượt trên nền trong suốt gọn sạch đồng điệu với thanh tiêu đề.
- **Kiểm chứng:** 144/144 unit test đạt, `lintDebug` & `lintVitalRelease` 0 lỗi, đã cài đặt bản release `3.31 MB` lên thiết bị thật.

## v1.7.4 (2026-12-20)
- **Sửa triệt để nút Hẹn giờ tắt nhạc trên màn hình Đang phát (`Now Playing`):**
  - Chừa khoảng trống vùng đầu (`112dp`) cho dải vuốt mép trái của `DismissibleOverlaySheet` để không bao giờ che và nuốt thao tác chạm ở góc trái trên màn hình Đang phát, đồng thời nâng chiều cao thanh trên lên `48dp` cho vùng bấm rộng chuẩn.
- **Hiển thị đếm ngược trượt mượt ngay cạnh nút Hẹn giờ trên `Now Playing`:**
  - Khi bật hẹn giờ, biểu tượng mặt trăng tự nở mượt thành viên thuốc màu cam dịu hiển thị đồng hồ đếm ngược trực tiếp bằng số cố định độ rộng (`tnum`, không rung giật theo giây) hoặc nhãn `1 bài` (`1 song`), và tự trượt thu gọn mượt về lại biểu tượng mặt trăng khi hết giờ hoặc huỷ hẹn giờ.
- **Đánh bóng toàn diện hộp thoại bánh xe `Custom` (`Tùy chỉnh`):**
  - Tinh chỉnh nền tối sâu không bị đục màu, viền mảnh sắc nét, thêm dòng tóm tắt động **`Tắt sau ...`** (`Stops in ...`) ngay dưới tiêu đề, nút xác nhận `✓` trong vòng tròn nhấn cam, dấu `:` ngăn cách 3 cột `Giờ : Phút : Giây`, khung chọn kính mờ viền cam nhẹ và dải mờ gradient trên/dưới giúp số cuộn tan mượt vào nền.
- **Kiểm chứng:** 144/144 unit test đạt, `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh trực tiếp trên thiết bị thật (bấm trúng 100% ở mép cực trái nút Sleep Timer, chụp kiểm tra giao diện bánh xe `Custom` mới và viên thuốc đếm ngược `19:59` trên Now Playing, 0 lỗi `AndroidRuntime`, APK release `3.31 MB`).

## v1.7.3 (2026-12-20)
- **Bộ chọn bánh xe 3 cột `Giờ : Phút : Giây` có khấc rung cho Hẹn giờ tắt nhạc:**
  - Rút gọn nhãn mục và tiêu đề hộp thoại thành **`Custom`** (**`Tùy chỉnh`**).
  - Nâng cấp hộp thoại tùy chỉnh thời gian sang dạng **bánh xe cuộn vòng vô tận 3 cột (`Hours / Minutes / Seconds` — `Giờ / Phút / Giây`)** mượt 120fps với hiệu ứng mờ dần & thu nhỏ theo chiều sâu, tự hít đúng từng dòng và phát **khấc rung nhẹ (`HapticFeedbackType.TextHandleMove`)** mỗi lần cuộn qua một nấc (tôn trọng công tắc Haptic trong Cài đặt).
  - Nâng độ chính xác bộ đếm `SleepTimerEngine` & `SleepTimerController` xuống từng giây (`00:00:01` đến `23:59:59`).
- **Đánh bóng Widget màn hình chính (`RemoteViews`):**
  - Gỡ bỏ hoàn toàn khung viền ngoài; thay bằng nền **gradient tối kết hợp vầng sáng cam ấm (`layer-list` linear + radial)** hài hoà với giao diện `nichee`.
  - Thêm hiệu ứng gợn sóng tròn (**`ripple`**) rõ nét khi bấm các nút **Prev**, **Next** và nút **Play/Pause** nền cam gradient.
- **Kiểm chứng:** 144/144 unit test đạt (cập nhật `SleepTimerEngineTest` cho chuyển đổi `HH:MM:SS` và phân biệt preset vs custom theo giây), `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh trực tiếp hộp thoại bánh xe 3 cột `Custom` và đếm ngược live trên thiết bị thật (0 lỗi `AndroidRuntime`, APK release `3.30 MB`).

## v1.7.2 (2026-12-20)
- **Widget màn hình chính (`M12 / T-34`, hoàn tất `M12`):**
  - Thêm widget màn hình chính xây dựng bằng `RemoteViews` thuần (`NicheeMusicWidgetProvider`, `4×1` co giãn linh hoạt, tông nền tối + điểm nhấn cam đặc trưng của `nichee`), hiển thị ảnh bìa bo góc, tên bài, nghệ sĩ và 3 nút điều khiển **Bài trước / Phát-Tạm dừng / Bài tiếp theo**; chạm vào ảnh bìa/tiêu đề mở thẳng màn hình Đang phát.
  - Thu nhỏ ảnh bìa nhúng tối đa `144×144 px` trên nền `Dispatchers.IO` (`WidgetArtworkPolicy` + `LruCache`) để luôn giữ dung lượng giao dịch binder ở mức ~80 KB (tránh tuyệt đối `TransactionTooLargeException` với ảnh bìa FLAC độ phân giải cao).
  - Lưu trạng thái gọn trong `WidgetStateStore` và **không khởi chạy hay giữ `PlaybackService` nền khi không phát nhạc**; chỉ kết nối `MediaController` ngắn hạn khi người dùng bấm trực tiếp nút điều khiển trên widget (hỗ trợ cả khởi phát lại phiên nghe gần nhất sau khi app bị đóng).
- **Tinh chỉnh trải nghiệm Playlist & Hẹn giờ tắt nhạc:**
  - **Thông báo thêm vào playlist:** hiển thị viên thông báo nổi có hiệu ứng mượt kèm phản hồi rung nhẹ (`Đã thêm vào ...` / `Đã thêm N bài vào ...` / `Đã tạo "..." (N bài)`) ngay khi thêm bài/album vào playlist.
  - **Đồng bộ hàng đợi playlist trực tiếp:** khi đang phát một playlist và thêm bài mới vào đúng playlist đó, các bài mới tự nối vào cuối hàng đợi đang phát mà không khởi động lại bài hiện tại, giúp bấm Next sang ngay bài vừa thêm.
  - **Hẹn giờ tắt nhạc (`Sleep Timer`):** thay mục *Hết album hiện tại* bằng **Tùy chỉnh thời gian (`Custom time…`)** cho phép nhập trực tiếp số phút (`1–480` phút), đồng thời đặt `skipPartiallyExpanded = true` và gỡ cuộn xung đột để bảng trượt mở trọn vẹn 7 dòng và vuốt đóng dứt khoát trong 1 thao tác.
- **Kiểm chứng:** 144/144 unit test đạt (thêm `WidgetArtworkPolicyTest`, 2 test đồng bộ hàng đợi playlist trong `PlaybackControllerTest` và test kiểm tra nhập số phút tùy chỉnh trong `SleepTimerEngineTest`), `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh trực tiếp trên thiết bị thật (đăng ký `NicheeMusicWidgetProvider` với hệ thống, bảng Sleep Timer 7 dòng + hộp thoại tùy chỉnh 25 phút đếm ngược live, 0 lỗi `AndroidRuntime`, APK release `3.30 MB`).

## v1.7.1 (2026-12-20)
- **Hẹn giờ tắt nhạc (`Sleep Timer`, `M12 / T-33`):**
  - Chạy hoàn toàn trong `PlaybackService` (tiếp tục đếm chính xác kể cả khi tắt màn hình hoặc đóng giao diện ứng dụng) với đủ các chế độ: **15 / 30 / 45 / 60 phút**, **Hết bài hiện tại (`End of current song`)**, và **Hết album hiện tại (`End of current album`)** kích hoạt theo sự kiện chuyển bài tự nhiên của `Player.Listener` (bỏ qua tua/chuyển bài thủ công).
  - Giảm âm lượng mượt trong 5 giây cuối (`fade-out`) nhân đúng với hệ số ReplayGain hiện hành và khôi phục lại ngay mức âm lượng gốc sau khi tạm dừng hoặc huỷ hẹn giờ; tự động **bỏ qua fade-out số** (tạm dừng sạch tại đúng thời điểm hết giờ) khi chế độ giữ chất lượng gốc USB-C DAC đang hoạt động (`D-11`).
  - Bổ sung 2 điểm truy cập đồng bộ dùng chung `SleepTimerSheet`: biểu tượng mặt trăng ở góc trái thanh trên màn hình **Đang phát (`Now Playing`)** (đổi màu cam khi đang chạy) và dòng **Hẹn giờ tắt nhạc (`Sleep timer`)** trong **Cài đặt → Khác (`Misc`)** hiển thị đếm ngược theo từng giây.
- **Kiểm chứng:** 138/138 unit test đạt (thêm `SleepTimerEngineTest` với đồng hồ giả kiểm tra đếm ngược, fade-out nhân ReplayGain, bypass USB DAC, chuyển bài/album tự động vs thủ công), `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh trực tiếp trên thiết bị thật (đếm ngược live trong `PlaybackService`, trạng thái active & reset, 0 lỗi `AndroidRuntime`, APK release `3.28 MB`).

## v1.7.0 (2026-12-20)
- **Playlist nội bộ & nhập tệp `.m3u/.m3u8` (`M12 / T-32`, Room `v6`):**
  - Thêm chế độ duyệt **`Playlists` (`Playlist`)** ngay cạnh `Folders` với đầy đủ thao tác tạo mới, đổi tên, xoá playlist và sắp xếp theo tên/thời lượng/số bài.
  - Lưu playlist trong bảng `playlists` và `playlist_tracks` (Room `v5 → v6`, `MIGRATION_5_6`, xuất schema `6.json`), tham chiếu bài hát hoàn toàn bằng `stableKey` để không mất bài khi MediaStore đổi ID.
  - Thêm bài vào playlist từ mọi nơi trong Thư viện: nhấn giữ bài hát/album (`Add to playlist` / `Edit info`) hoặc từ chế độ **`Select`** (`[×] N selected` → nút thêm vào playlist, có thể tạo playlist mới ngay trong hộp thoại); trong chi tiết playlist hỗ trợ bỏ bài lẻ hoặc bỏ nhiều bài cùng lúc.
  - Nhập `.m3u` / `.m3u8` chỉ đọc qua trình chọn tệp hệ thống (`ACTION_OPEN_DOCUMENT`, không xin thêm quyền), hỗ trợ cả đường dẫn tương đối lẫn tuyệt đối (Android/PC, UTF-8 BOM, `#EXTINF`, `file://`), tự hiển thị hộp thoại báo cáo số bài khớp và **liệt kê rõ từng bài không tìm thấy** (không bỏ qua im lặng).
  - Xử lý an toàn khi tệp nhạc bị xoá ngoài app: bài thiếu được đánh dấu nổi bật với nhãn `"File missing from library"` và nút gỡ nhanh, không crash; nút `Play` / `Shuffle` tự bỏ qua bài thiếu và phát mượt các bài còn lại.
- **Kiểm chứng:** 134/134 unit test đạt (thêm `M3uPlaylistParserTest` và `PlaylistAssemblerAndMigrationTest`), `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh trực tiếp nâng cấp cài đè Room `v5 → v6` và luồng tạo/xoá playlist trên thiết bị thật (APK release `3.27 MB`).

## v1.6.11 (2026-12-20)
- **Khóa bài hát ổn định `stableKey` & nâng cấp Room DB `v4 → v5` (`T-43`, `D-11`):**
  - Bổ sung trường `stableKey = lowercase(normalizedRelativeFolderPath + "/" + fileName)` (không phụ thuộc MediaStore ID dễ thay đổi và không đưa `fileSize` để chỉnh sửa tag/ảnh bìa ngoài app không làm mất liên kết) trên `Track` và bảng `tracks` kèm chỉ mục `index_tracks_stableKey`.
  - Di trú toàn bộ bảng dữ liệu bền vững (`track_overrides` và cache `lyrics`) từ khóa `trackId` sang khóa chính `stableKey` trong `MIGRATION_4_5` (backfill bằng Kotlin để giữ chính xác chữ thường Unicode đầy đủ như tiếng Việt/tiếng Nhật, an toàn không mất dữ liệu và bỏ qua gọn các dòng mồ côi cũ).
  - Bật `exportSchema = true` (xuất lược đồ Room `app/schemas/.../5.json`) và tuần tự hoá `kspDebugKotlin → kspReleaseKotlin` để CI không bao giờ tranh ghi file schema khi chạy song song.
  - Hoàn tất trọn vẹn cột mốc nền tảng **`M11.5`**, sẵn sàng làm nền cho `M12` (Playlist, Sleep Timer, Widget) và `M13` (Lịch sử nghe, Backup/Restore JSON).
- **Kiểm chứng:** 130/130 unit test đạt (thêm `TrackStableKeyAndMigrationTest` kiểm tra chuẩn hoá Unicode, `MIGRATION_4_5`, schema `5.json` và giả lập đổi MediaStore ID cho cả `MetadataOverrideApplier` lẫn `LyricsRepository`), `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh trực tiếp nâng cấp cài đè Room `v4 → v5` trên thư viện lớn thiết bị thật (0 lỗi SQLite/Room, giữ trọn 3.531 bài).

## v1.6.10 (2026-12-20)
- **Mượt hoá Equalizer khi đổi preset/preamp & chuyển bài gapless (`B-06`):**
  - Thêm ramp tuyến tính ~5 ms cho mức `Preamp` trong `EqualizerDspBank` khi đổi preset hoặc kéo preamp lúc đang phát nhạc, loại bỏ tiếng click do nhảy bậc biên độ.
  - Giữ nguyên trạng thái bộ lọc biquad `z1/z2` qua `EqualizerAudioSink.handleDiscontinuity()` để chuyển bài liền mạch (gapless) cùng định dạng khi bật EQ luôn liền pha không bị khựng âm thanh.
- **Minh bạch quyền riêng tư & tuỳ chọn nguồn Lyrics (`B-05`):**
  - Chuyển nguồn lời bài hát mở rộng **NetEase** sang trạng thái **tắt mặc định (opt-in)** trên cài đặt mới (vẫn giữ **LRCLIB** bật mặc định và tôn trọng lựa chọn đã lưu của người dùng cũ).
  - Bổ sung mục mô tả rõ dữ liệu gửi đi khi bật tìm lời online (`tên bài`, `nghệ sĩ`, `album`, `thời lượng`) và cách tắt hoàn toàn để dùng 100% offline trong `README.md` và `README.vi.md`.
- **Kiểm chứng thực tế `T-45` (`B-02`, `B-07`, `D-12`):**
  - Xác nhận trực tiếp trên thiết bị Android mới nhất (API 37) rằng chỉ với quyền `READ_MEDIA_AUDIO`, ứng dụng đọc được trực tiếp tệp `.lrc` đặt cạnh tệp nhạc gốc qua `MediaStore.Files` kể cả khi tắt tìm lời online.
  - Ghi nhận kết quả và phân luồng `B-07` vào spike `T-40` trong `docs/DECISIONS.md` (`D-12`).
- **Kiểm chứng:** 125/125 unit test đạt (thêm 2 test đo biên độ bước nhảy gapless & preamp ramp trong `EqualizerAudioSinkTest`), `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh nâng cấp thực tế bản release `3.22 MB` trên thiết bị thật.

## v1.6.9 (2026-12-20)
- **Tối ưu R8 & giảm mạnh dung lượng APK (`B-04`):**
  - Gỡ rule giữ rộng `-keep class androidx.media3.** { *; }` trong `proguard-rules.pro` để sử dụng trực tiếp consumer ProGuard rules chính thức của Media3 `1.11.1`, giảm kích thước APK release từ **`3.98 MB` xuống `3.22 MB`** (nhẹ hơn **`774.5 KB`** ~19%).
- **Nâng độ tin cậy Lyrics & động cơ phát nhạc (`B-01`, `B-03`):**
  - **`B-01` (Lyrics khi mất mạng):** Phân biệt rõ lỗi mạng/timeout (`408`/`429`/`5xx`/lỗi kết nối) với phản hồi không tìm thấy từ máy chủ; không đưa bài bị lỗi mạng vào `negativeLookupIds` để tự thử tải lại ngay khi có mạng.
  - **`B-03` (Chặn lặp recreate ExoPlayer):** Khi khởi tạo player integer PCM gặp lỗi và fallback sang float, tự chốt trạng thái fallback, hạ USB mixer về `HIFI_NATIVE_RATE` hoặc `SYSTEM_DEFAULT` và hiển thị đúng trạng thái thực tế trên màn Đường ra âm thanh cho tới khi rút DAC hoặc tắt/bật lại công tắc.
- **Gia cố bộ gộp album, kiểm thử i18n & dọn ghi chú (`B-09`, `B-10`, `B-11`):**
  - **`B-09`:** Bổ sung kiểm tra cùng nghệ sĩ album trong `FolderAlbumGrouper.mergeSameAlbumTagSiblings()` để ngăn gộp nhầm các album khác nghệ sĩ nhưng trùng tag tên chung (như `Greatest Hits`), vẫn gộp chuẩn hộp nhiều đĩa cùng nghệ sĩ / `Various Artists`.
  - **`B-10`:** Thêm unit test đọc trực tiếp `values-vi/strings.xml` để chặn sớm các cú pháp XML chưa được bộ fallback locale hỗ trợ (`plurals`, `string-array`, thẻ lồng, `\uXXXX`).
  - **`B-11`:** Trung tính hoá toàn bộ ghi chú vùng ROM và loại thiết bị trong KDoc & changelog.
- **Hạ tầng CI (`T-42`):** Bổ sung GitHub Actions workflow `.github/workflows/ci.yml` tự động chạy `testDebugUnitTest`, `lintDebug`, `lintVitalRelease` và `assembleRelease` trên mỗi push/PR.
- **Kiểm chứng:** 123/123 unit test đạt, `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh trực tiếp cài đè bản release R8 `3.22 MB`, phát FLAC, MediaSession và phím media (`PLAY / NEXT / PREV / PAUSE`) trên thiết bị thật.

## v1.6.8 (2026-12-20)
- **Khắc phục phản hồi rung (Haptic feedback) trên các thiết bị motor rung tiêu chuẩn:**
  - Chuyển thao tác chạm nút (`Play`, `Shuffle`) sang `HapticFeedbackConstants.VIRTUAL_KEY` (`performNicheeHapticClick`) và nấc kéo liên tục (thanh sóng âm `WaveformSeekBar`, thanh gạt `Equalizer`) sang `SEGMENT_FREQUENT_TICK` trên API 34+ / `KEYBOARD_TAP` trên API cũ hơn (`performNicheeHapticTick`), thay cho `TextHandleMove` vốn bị bỏ qua hoàn toàn trên các thiết bị có motor rung cơ bản không hỗ trợ effect/primitive nâng cao.
  - Vẫn tôn trọng tuyệt đối công tắc `Haptic feedback` trong mục `Misc` của Cài đặt.
- **Khắc phục chuyển đổi ngôn ngữ Tiếng Việt trên các bản ROM giới hạn locale khu vực:**
  - Bổ sung cơ chế tự phát hiện khi `Resources` gốc của hệ thống ghi đè locale đã chọn (ví dụ ép `vi` về locale khu vực mặc định của ROM), tự động nạp bảng chuỗi `i18n/strings_vi.xml` được sinh trực tiếp từ `values-vi/strings.xml` ngay lúc build (1 nguồn chân lý duy nhất) qua `LocalizedOverrideResources` gắn vào `LocalResources` của Compose.
  - Chuyển đổi `English ↔ Tiếng Việt` phản hồi tức thì không cần tái tạo Activity, không nháy màn hình và giữ nguyên toàn bộ `ActivityResultRegistryOwner`.
- **Sửa lỗi gộp album nhiều đĩa nằm trực tiếp dưới thư mục thể loại:**
  - Hạ ngưỡng độ sâu đường dẫn tương đối trong `FolderAlbumGrouper.mergeSameAlbumTagSiblings()` từ `>= 3` xuống `>= 2` tầng con, giúp các bộ album nhiều đĩa (như `Genre/Album Box/Disc 1` & `Disc 2` có cùng thẻ Album) được gộp gọn thành 1 album duy nhất thay vì tách làm 2 khi duyệt trong thư mục cha.
- **Kiểm chứng:** 114/114 unit test đạt (thêm `FolderAlbumGrouperTest` và `AppLocaleManagerTest`), `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trực tiếp cả 3 bản sửa lỗi (rung thực tế từ `vibrator_manager`, chuyển đổi `Tiếng Việt ↔ English` tức thì, gộp đủ 1 album nhiều đĩa) trên thiết bị Android thật.

## v1.6.7 (2026-12-14)
- **Bổ sung mục `Misc` (`Khác`) ở dưới cùng trong Cài đặt:**
  - **Gộp thư mục con theo album (`Group subfolders by album`):** bật/tắt việc gộp trực tiếp album bên trong thư mục con (chỉ áp dụng cho chế độ duyệt `Folders`, tắt để duyệt theo đúng cây thư mục gốc — thay thế gọn gàng cho tuỳ chọn trước đây trong menu 3 chấm).
  - **Phản hồi rung (`Haptic feedback`):** công tắc bật/tắt toàn bộ phản hồi rung trên toàn ứng dụng (`LocalHapticFeedback` + `LocalHapticFeedbackEnabled`), bao gồm nút `Play` / `Shuffle` trên Browser Header, kéo thanh sóng âm `WaveformSeekBar`, nhấn giữ mục thư viện và thanh gạt `Equalizer`.
  - **Kiểm chứng:** 112/112 unit test đạt, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trực tiếp chuyển đổi `Group subfolders by album` (ON ↔ OFF) và giao diện mục `Misc` trên máy thật.

## v1.6.6 (2026-12-14)
- **Hoàn thiện thanh sóng âm khi kéo tua (`WaveformSeekBar`):**
  - Sửa lỗi thời gian hiện tại bị đứng yên trong lúc kéo bằng cách truyền trực tiếp `scrubFractionState: State<Float>` vào `WaveformTimeRow` (cập nhật liên tục từng giây theo ngón tay ở 60/120fps, 0 recompose lên `Canvas`).
  - Bỏ viền cam quanh pill thời gian đang kéo, giữ nền tối tinh gọn cùng số trắng thẳng hàng (`tnum`).
  - **Kiểm chứng:** 112/112 unit test đạt, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh thực tế qua ảnh chụp liên tiếp ngay giữa thao tác kéo trên máy thật (`0:57 → 1:11 → 1:48`).

## v1.6.5 (2026-12-14)
- **Tinh gọn Browser Header, tách riêng Sort trong Album & nâng cấp tương tác:**
  - Bỏ nút menu 3 chấm (`⋮`), bỏ `Rescan library` và bỏ nút kính lúp tìm kiếm trên `BrowserHeader`, thay bằng nhãn chữ hướng sắp xếp nhỏ gọn không khung (`Default`, `Name ↓`, `Year ↑`, `Duration ↓`, `Tracks ↓`...) ngay cạnh `Select` để bấm mở bộ chọn Sort nhanh hơn.
  - Tách riêng phạm vi lưu kiểu sắp xếp cho chi tiết Album (`LibrarySortScope.ALBUM_DETAIL`) độc lập hoàn toàn với chế độ duyệt `Albums` (và các chế độ khác), giúp mở album từ danh sách hoặc từ Now Playing không còn bị dính kiểu sort của danh sách Album.
  - Làm mượt chuyển đổi chiều cao header & ảnh bìa nền khi chuyển giữa các chip Browse Mode đang ở đầu trang và đang cuộn sâu (trượt êm 300 ms thay vì nháy mất banner).
  - Tăng độ rõ nét phản hồi bấm cho các nút tròn (`Play`, `Shuffle` trên Browser Header) với hiệu ứng nhún lò xo, lóe sáng và rung nhẹ xúc giác.
- **Tối giản mục `Music library` trong Cài đặt & thêm nút `Save` xác nhận:**
  - Bỏ chữ `Music folders` lặp ở hàng ngoài (hiển thị trực tiếp `Music · 2 hidden · 3531 tracks`) và bỏ dòng phụ `Music folder` thừa trong bảng chọn thư mục.
  - Đổi nút `Done` thành **`Save`**: mọi thay đổi chọn thư mục gốc / ẩn thư mục con chỉ được lưu khi bấm `Save`, đóng bảng sẽ huỷ nháp an toàn.
- **Hiệu ứng tập trung & mốc thời gian nổi bật khi kéo thanh sóng âm (`Now Playing`):**
  - Khi kéo tua trên `ScrollingWaveformSeekBar`, bìa đĩa, thông tin bài hát và hàng nút phát tự dịu nhẹ để tập trung vào sóng âm đang mở rộng sáng hơn cùng kim giữa nổi bật, kèm 2 mốc thời gian hiện tại / tổng thời lượng phóng lớn sắc nét dạng số thẳng hàng (`tnum`).
- **Kiểm chứng:** 112/112 unit test đạt (thêm `LibrarySortScopeTest`), `lintDebug` & `lintVitalRelease` sạch lỗi, đã cài và kiểm tra trực tiếp từng hạng mục kèm ảnh chụp màn hình trên máy thật.

## v1.6.4 (2026-12-14)
- **Chuẩn hoá cử chỉ bấm nhanh 2 lần (Double-Tap) cho Thư viện (`DoubleTapTracker` dùng chung):**
  - **Chip Browse Mode đang chọn:** chỉ cuộn mượt danh sách lên đầu trang kèm mở rộng header khi **bấm nhanh 2 lần** (`<= 350 ms`), bấm 1 lần sẽ giữ nguyên vị trí tránh cuộn nhầm.
  - **Nút `Library` (Bottom Bar & NavigationRail):** khi đang ở tab `Library`, bấm nhanh 2 lần sẽ quay thẳng về chế độ duyệt **`Folders`** gốc, kéo dải chip về `Folders` và cuộn mượt lên trên cùng (bấm 1 lần không làm thay đổi màn hình hiện tại).
  - **Kiểm chứng:** 110/110 unit test đạt (thêm `DoubleTapTrackerTest`), `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trực tiếp bấm 1 lần vs bấm nhanh 2 lần trên máy thật.

## v1.6.3 (2026-12-14)
- **Sửa 2 lỗi thực tế phát hiện khi kiểm thử trực tiếp với USB-C DAC:**
  - **Giữ nguyên khoá chất lượng gốc USB-C DAC sau khi tắt/bật lại công tắc:** gán tham chiếu `player` mới trước khi nạp lại hàng đợi và truyền trực tiếp `mediaItem` khi chuyển bài trong `PlaybackService`, ngăn callback đồng bộ đọc `sampleRate = 0` và vô tình xoá `setPreferredMixerAttributes` ngay sau khi tái tạo `ExoPlayer`.
  - **Đồng bộ mở khoá nút Volume leveling trên loa ngoài & Bluetooth:** chuyển điều kiện khoá chip `Volume leveling` trong Cài đặt sang dùng chung `AudioOutputInfo.isOriginalQualityBypassActive()` để người dùng vẫn chọn được ReplayGain trên loa/Bluetooth ngay cả khi công tắc chất lượng gốc USB-C DAC đang bật sẵn.
  - **Kiểm chứng:** 107/107 unit test đạt, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trực tiếp trên USB-C DAC ở cả 16-bit/44.1 kHz lẫn 24-bit/96 kHz (HAL `AUDIO_FORMAT_PCM_24_BIT_PACKED` @ `96000 Hz`, 0 underruns, bật/tắt EQ và công tắc chất lượng gốc mượt không rớt trạng thái).

## v1.6.2 (2026-12-14)
- **Gia cố độ tin cậy động cơ phát nhạc, EQ DSP & USB-C DAC (6 hạng mục kiểm định sâu `T1 → T6`):**
  - **Sửa lỗi dừng phát khi bật EQ đúng lúc buffer passthrough đang retry (`T1`):** lưu đúng tham chiếu buffer delegate trên cả đường passthrough lẫn đường EQ, và không xoá buffer chờ trong `handleDiscontinuity()` để luôn tuân thủ bất biến `DefaultAudioSink` của Media3 1.11.1.
  - **Chặn hạ độ phân giải nguồn 24/32-bit trên USB-C DAC (`T2`):** chỉ bật `BIT_PERFECT` (tắt float output) khi nguồn là `16-bit`, biết rõ tần số lấy mẫu khớp tuyệt đối và DAC hỗ trợ candidate `PCM 16-bit` bit-perfect; giữ nguyên float output + chọn mixer `HIFI_NATIVE_RATE` khớp đúng sample rate cho nguồn 24/32-bit, đồng thời bổ sung log `AudioTrackConfig` thực tế.
  - **Sửa ReplayGain bị tắt oan trên loa & Bluetooth (`T3`):** gom chung 1 hàm quyết định `AudioOutputInfo.isOriginalQualityBypassActive()` (đổi tên `bypassedByOriginalQuality`) cho EQ, ReplayGain và giao diện Equalizer; tự áp lại ReplayGain ngay khi rút/cắm USB DAC hoặc đổi đường ra âm thanh.
  - **Khử tiếng click khi chỉnh EQ lúc đang phát (`T4`):** cố định slot bộ lọc trong `EqualizerDspBank` (band `0 dB` = `IDENTITY`, không còn dịch slot hay reset trạng thái `z1/z2` của các band khác khi kéo qua `0 dB`) và thêm ramp crossfade dry↔wet ~5 ms trong `EqualizerAudioSink` khi bật/tắt EQ hoặc kéo band cuối về `0 dB` (vẫn trả về 100% bit-exact ngay sau ramp và giữ nguyên quy tắc retry `T1`).
  - **Không mất lệnh phát khi mở app lạnh (`T5`):** `PlaybackController` lưu 1 yêu cầu `playQueue()` mới nhất nếu chạm bài trước khi `MediaController` kết nối xong, ưu tiên hơn session restore và huỷ sạch kèm log khi kết nối thất bại.
  - **Tái tạo ExoPlayer an toàn (`T6`):** dời `recreatePlayerWithFloatMode()` ra khỏi callback `Player.Listener` qua `MainLooper` (`PlayerRecreateCoordinator`), gộp các yêu cầu trùng, thử lại một lần với float mặc định nếu tạo player lỗi và không bao giờ để lại player đã giải phóng.
- **Tiện ích điều hướng nhanh cho Thư viện & Đang phát:**
  - Chạm lại / bấm 2 lần vào chip **Browse Mode** (`Folders`, `All tracks`, `Albums`, `Artists`, `Genres`, `Years`) để cuộn mượt danh sách đang duyệt về đầu trang kèm hiệu ứng mở rộng header.
  - Trên **Now Playing**, viên thuốc thông số kỹ thuật chỉ hiển thị (không còn nhảy sang Cài đặt khi chạm), đồng thời tách **Artist** và **Album** thành 2 liên kết lớn dễ chạm, tự căn responsive giúp nhảy thẳng tới thư viện Nghệ sĩ hoặc Album tương ứng.
  - **Kiểm chứng:** 107/107 unit test đạt, `lintDebug` & `lintVitalRelease` sạch lỗi.

## v1.6.1 (2026-12-14)
- **Kiểm toán & tối ưu toàn diện hiệu năng, bộ nhớ và độ mượt 120fps (17 hạng mục trên toàn bộ mã nguồn):**
  - **Bộ nhớ đệm ảnh bìa & dữ liệu:** hoàn thiện đọc/ghi `DiskCache` thực tế trong `EmbeddedCoverArtFetcher` (giới hạn 3 luồng `MediaMetadataRetriever` song song, gộp bucket giải mã thumbnail `256 px` dùng chung toàn app và LRU cache theo từng `trackUri`); tách snapshot phát nhạc ra DataStore riêng `nichee_playback_state` + thêm `.distinctUntilChanged()` cho toàn bộ 15 flow cấu hình; chia sẻ `LibraryRepository` flows qua `shareIn` chạy ngoài Main thread và nâng cấp Room DB `v3 → v4` (`MIGRATION_3_4`) với chỉ mục phủ ghép `(relativeFolderPath, discNumber, trackNumber, fileName)` (D-10).
  - **Động cơ phát nhạc & chuyển bài mượt tuyệt đối:** dời tạo `MediaItem`/đồng bộ danh mục sang `Dispatchers.Default`, cache thiết bị đầu ra trong `AudioOutputInspector` để loại bỏ Binder IPC lặp trên Main thread khi bấm Next/Prev, nâng cấp `EqualizerAudioSink` sang `AtomicReference<Snapshot>` (0 cấp phát trên audio thread) và cho phép preamp AutoEQ âm xuống `-20 dB`, tự giải phóng player cũ trước khi tạo player mới khi đổi chế độ float, chỉ chạy đồng hồ 250 ms khi thực sự có người quan sát, và luôn lưu vị trí cuối trên `appScope` khi `onDestroy()`.
  - **Giao diện 120fps & cô lập Recomposition:** tách `collectAsStateWithLifecycle()` theo từng tab tại `NicheeApp` (loại bỏ rò rỉ `BrowserViewModel` khi đổi ngôn ngữ), tắt hoạt ảnh ngầm dưới các lớp phủ che kín (`PlayingEqualizerBars` vẽ trực tiếp trên Canvas, `WaveformSeekBar` & `MiniPlayerProgressBar` cập nhật hoàn toàn ở draw phase, `LyricsPanel` chỉ recompose khi đổi dòng/từ và tạm dừng auto-scroll khi người dùng tự cuộn), đồng bộ trạng thái kéo ở `DismissibleOverlaySheet` (0 coroutine/frame, shape bo góc dựng sẵn), cố định chiều cao khối metadata Now Playing không còn nhảy dòng, chuyển lò xo trượt bìa tự nhiên (`CoverGlideSpec`/`CoverFlingSnapSpring`) và nhảy tức thì khi đổi xa > 1 bài.
  - **Sửa các lỗi tiềm ẩn ở Browser, Search, Equalizer & Lyrics:** trạng thái điều hướng bất biến + tách selection/scan khỏi luồng gom nhóm, mọi thao tác `Sort by` luôn chuyển mượt về đầu trang, sửa lọc album cấp 3 trong danh mục Artist/Genre/Year và truyền đủ `overriddenTrackIds`, dựng sẵn chỉ mục tìm kiếm không dấu + debounce 120 ms, sửa trạng thái `PARTIAL` cho thư mục có bài lẻ, đọc tệp AutoEQ trên IO (giới hạn 256 KB) với bảng lượng giác dựng sẵn cho đồ thị EQ và serialize ghi DataStore bằng `Mutex`, chặn phát lại forced-refresh lyrics ngoài ý muốn và thêm cache âm ngắn hạn trong phiên.
  - **Kiểm chứng:** 87/87 unit test đạt, `lintDebug` & `lintVitalRelease` sạch lỗi, xác minh trực tiếp trên máy thật với thư viện lớn (`0.43%` janky frames, p50 = `6 ms`, p90 = `8 ms`, nâng cấp Room `v3 → v4` an toàn 100%).

## v1.6.0 (2026-12-14)
- **Equalizer chuẩn Hi-Res 64-bit (M11: T-29, T-30, T-31):**
  - Triển khai bộ xử lý DSP biquad 64-bit thuần Kotlin bọc `ForwardingAudioSink` (`EqualizerAudioSink`), hoạt động đầy đủ trên cả `16-bit`, `24-bit`, `32-bit` và `32-bit float PCM` từ `44.1 kHz` tới `192 kHz` (không bị Media3 bỏ qua trên luồng Hi-Res float) với giới hạn mềm chống méo tiếng và **100% pass-through nguyên bản từng bit (bit-exact)** khi tắt công tắc EQ, để phẳng `0 dB`, hoặc bật chế độ chất lượng gốc cho USB-C DAC.
  - Thiết kế lại hoàn chỉnh màn hình **Equalizer** đồng bộ hệ thống thẻ bo `20dp` thẳng hàng với Settings: thanh chuyển chế độ `10-band | AutoEQ`, đồ thị đáp ứng tần số trực tiếp theo thời gian thực, 10 thanh kéo có khấc `0.1 dB` kéo tương đối mượt 120fps kèm rung phản hồi + chạm trực tiếp vào số dB để gõ tay (tự giữ lại số cũ nếu nhập sai), thẻ **Preamp** có giải thích dễ hiểu, 8 preset có sẵn + khu vực **Saved presets** riêng biệt lưu nguyên tử không nháy, và khoá mờ đồng bộ toàn bộ khi tắt công tắc EQ.
  - Bổ sung tab **AutoEQ** (`AutoEqParser`) cho phép nhập tệp `ParametricEQ .txt` từ `autoeq.app` (hỗ trợ `Preamp`, `PK`, `LSC/LS`, `HSC/HS`).
  - Hoàn thiện bộ kiểm chứng DSP đầy đủ (82/82 unit test pass, đo chính xác biên độ dB trên cả 4 định dạng PCM, bit-exact bypass, chuyển bật/tắt giữa luồng và xác minh thực tế trên điện thoại với 0 underruns).
- **Hoàn thiện trải nghiệm duyệt thư viện, chuyển bài và Cài đặt:**
  - Lưu riêng kiểu sắp xếp (`Sort by`) cho từng chế độ duyệt (`Folders`, `All tracks`, `Albums`, `Artists`, `Genres`, `Years`) bền vững qua lần tắt/mở app, kèm hiệu ứng chuyển danh sách mượt về đầu trang không còn giật nhảy vị trí.
  - Giữ nguyên vị trí cuộn của thanh chọn chế độ duyệt (`Browse Mode Strip`) khi chạm `Years` / `Genres`.
  - Tải trước lời bài hát thông minh sau `700 ms` để kéo Lyrics lên có sẵn ngay mà không gây khựng khi vuốt bìa hoặc bấm Next/Prev chuyển bài.
  - Rút gọn tiêu đề màn hình Cài đặt thành **Settings** (*Cài đặt*), chuyển **Volume leveling** xuống dưới **Playback device & quality**, và đặt mặc định khi cài mới là chủ đề **`nichee (Orange)`** cùng ngôn ngữ **English**.

## v1.5.6 (2026-12-13)
- **Giao diện signature Cam / Đen (`nichee Orange`) & bộ chọn Chủ đề / Ngôn ngữ gọn gàng:**
  - Bổ sung chủ đề signature **`nichee (Orange)` / `nichee (Cam)`** phối nền than obsidian ấm + gradient ánh sáng trầm có chiều sâu trên Đang phát, Header, MiniPlayer, Cài đặt, Tìm kiếm và Lời bài hát cùng điểm nhấn cam cháy đúng trọng tâm 85/12/3 (chế độ **Tối / Dark** vẫn giữ đen tuyệt đối).
  - Gộp **Chủ đề** và **Ngôn ngữ** vào 1 thẻ **`Display`** (*Hiển thị*) mở bảng chọn trượt (`SettingsOptionPickerSheet`) kèm chấm màu sắc nét để sẵn sàng mở rộng nhiều theme và ngôn ngữ về sau; rút gọn tên `Dark (OLED)` thành `Dark` (*Tối*).
- **Nâng cấp trọn vẹn trải nghiệm tai nghe Bluetooth (đã kiểm chứng thực tế trên máy thật với cả AAC & LDAC 96 kHz):**
  - Đăng ký `MediaButtonReceiver` và triển khai `MediaSession.Callback.onPlaybackResumption()` để nút Play trên tai nghe Bluetooth đánh thức và phát tiếp đúng bài nghe dở cả khi app đã dừng nền; đồng bộ đầy đủ metadata AVRCP (`PlaybackMediaItemMapper`) cho tai nghe, đồng hồ và màn hình xe.
  - Nhận diện chính xác đường ra media thực tế (`getAudioDevicesForAttributes` trên Android 13+, ưu tiên A2DP/LE Audio hơn SCO), tự tạm dừng tức thì khi ngắt kết nối tai nghe và thêm tuỳ chọn **Tự phát tiếp khi kết nối Bluetooth** (đợi `800 ms` cho luồng ổn định).
  - Xác minh chuỗi Hi-Res end-to-end khi phát FLAC 24-bit/96 kHz qua LDAC: `PCM 32-bit float @ 96 kHz` → mixer `96000 Hz / 32-bit` → `LDAC 32-bit / 96 kHz`, 0 underruns.
- **Sửa bố cục Tablet dọc & ngang + phóng to ảnh bìa danh sách:**
  - Sửa lỗi Tablet cầm dọc bị ép dùng layout ngang: Now Playing giữ bố cục dọc bìa lớn căn giữa (tối đa `520dp`), giữ Bottom Bar tràn 2 mép không cắt header, `NavigationRail` trên Tablet ngang gom gọn căn giữa, và chia lưới **2 cột** tự động cho Thư mục / Album khi bề rộng `>= 680dp`.
  - Tăng kích thước ảnh bìa danh sách (`48dp → 62dp` cho bài hát, `56dp → 66dp` cho album/thư mục, `40dp → 48dp` cho hàng đợi) và giãn thoáng `4dp` giữa các dòng chữ.
- **Cập nhật thương hiệu README & Banner:** đồng bộ logo app icon lên banner, đổi phụ đề thành `FAST OFFLINE PLAYER · NO ADS · PURE SOUND`, chuẩn hoá toàn bộ badge có đủ tiêu đề và mở rộng mục chất lượng âm thanh cho mọi chuẩn kết nối (USB-C DAC, Bluetooth, tai nghe dây).

## v1.5.5 (2026-12-13)
- **Tối ưu responsive toàn bộ ứng dụng cho mọi kích cỡ điện thoại & máy tính bảng:**
  - `NowPlayingScreen` tính toán kích thước ảnh bìa động theo cả chiều rộng lẫn chiều cao (`computeNowPlayingLayoutMetrics` + unit test) để máy `16:9`, `19.5:9`, `20:9`, chia đôi màn hình, xoay ngang và tablet đều cân đối, không bao giờ ép bẹp hay cắt mất nút.
  - Chuyển nhãn trạng thái `Repeat / Shuffle` lên thanh tiêu đề trên cùng với `Crossfade` khóa tâm `fillMaxWidth()` mượt mà tại chỗ (tốn `0dp` chiều cao dọc, không còn bị ép mất trên màn hình ngắn).
  - Chỉ bật header 1 dòng ngang ở `BrowserScreen` khi màn hình vừa rộng vừa thấp (`>= 600dp` × `< 500dp`), đồng thời căn giữa giới hạn tối đa `760dp` ở Settings, Tìm kiếm và Lyrics trên tablet / màn rộng.

## v1.5.4 (2026-12-13)
- **Tinh gọn & đồng bộ giao diện toàn ứng dụng:**
  - Bỏ nhãn `nichee` dư thừa ở thanh trên các màn duyệt thư viện; gộp chế độ chọn nhiều (`Select`) vào đúng 1 hàng trên header (`[×] N selected [▶ Play]`, không còn trùng 2 nút `Cancel`).
  - Làm nổi bật bài đang phát gọn sạch bằng nền màu dịu tràn đều hàng, tiêu đề đậm và 3 cột equalizer nhịp sống (không khung, không vạch dọc), đồng bộ cả ở Thư viện, Tìm kiếm và Hàng đợi.
  - Thêm chế độ **Sắp xếp (`Sort by`)** trong menu `⋮` cho toàn bộ màn duyệt (`Mặc định`, `A–Z`, `Z–A`, `Năm mới/cũ nhất`, `Thời lượng`, `Nhiều bài nhất`).
  - Cải thiện tương phản công tắc `Switch` ở trạng thái tắt trên nền đen OLED; gộp nút `Rescan` nhỏ gọn lên cùng dòng `Music library`; thêm chân trang thông tin ứng dụng (`nichee · v1.5.4`, nhà phát triển `sickyturtlez`) ở đáy Settings.
  - Dời nhãn trạng thái `Repeat / Shuffle` xuống khoảng trống thoáng dưới cụm nút phát trên màn Đang phát.
- **Thống nhất hiệu ứng đóng/mở & refactor toàn dự án (chuẩn `ponytail`):**
  - Hợp nhất cơ chế vuốt đóng nền đặc bo góc (`0 → 28dp`) kèm làm mờ nền (`DismissibleOverlaySheet`) và bảng thông số chuyển động (`NicheeMotion`) cho cả **Now Playing** lẫn **Lyrics**.
  - Tập trung nút bấm, dòng danh sách và bộ đếm nhịp phát vào `core/ui/` (`NicheeComponents`, `MediaRows`, `rememberSmoothPlaybackClock`, `AudioTextFormatter`), sửa lỗi cấp phát thừa trong `SearchScreen` & thiếu `bitDepth`, bổ sung cache bìa album cho `QueueSheet` và dọn sạch code/chuỗi chết (~509 dòng giảm).
- **Cập nhật tài liệu & README công khai:** viết lại `README.md` / `README.vi.md` dễ hiểu, chụp mới toàn bộ 5 ảnh giao diện OLED, xóa sạch thông tin thiết bị cá nhân và các tên sản phẩm bên thứ ba khỏi mã nguồn và tài liệu.

## v1.5.3 (2026-12-13)
- **Tối ưu hiệu năng 120Hz toàn ứng dụng (mượt hơn, nhẹ CPU & RAM hơn):**
  - Mở khoá tần số quét tối đa của màn hình (`requestHighestRefreshRate`) trên màn hình LTPO tần số quét cao.
  - Thay `SubcomposeAsyncImage` bằng `AsyncImage` nhẹ + downsample đúng kích cỡ hiển thị (~192 px cho danh sách, 900 px cho Now Playing), bật RAM cache 25% + Disk cache 64 MB + chia sẻ cache ảnh bìa theo album (`albumCoverCacheKey`) và cache kết quả bài không có bìa.
  - Tách luồng cập nhật vị trí 250 ms (`positionState`) khỏi `PlaybackUiState` để không còn recompose toàn app mỗi 250 ms.
  - Dời hiệu ứng thu gọn `BrowserHeader` và thu phóng `HorizontalPager` hoàn toàn vào pha `.layout` / `.drawBehind` / `.graphicsLayer` (0 recompose theo khung hình khi cuộn menu `Music` hay bấm Next trượt bìa); dùng trượt nền đặc sạch sẽ khi mở/đóng Now Playing.
- **Bấm bài hát mở thẳng Now Playing & không restart bài đang phát:** bấm bất kỳ bài nào trong Thư viện hoặc Tìm kiếm sẽ phát và mở ngay màn Đang phát; bấm lại đúng bài đang phát chỉ mở màn Đang phát mà giữ nguyên vị trí giây đang nghe.

## v1.5.2 (2026-12-13)
- **Tinh chỉnh nhịp animation chuyển bài chậm rãi, êm ái (đã duyệt trực tiếp trên giả lập PC):**
  - **Chữ đứng yên tại chỗ (`Crossfade` 340 ms):** bỏ trượt ngang ở tên bài / nghệ sĩ / thông số FLAC để chữ chuyển mờ êm đúng vị trí cũ, không còn xê dịch.
  - **Bìa album trượt sang chậm rãi rõ nét (`580 ms`):** kéo dài thời gian trượt với đường cong giảm tốc mềm và chiều sâu thu phóng (`scale 0.87 ↔ 1.0`, `alpha 0.50 ↔ 1.0`).
  - **Cột sóng âm co xuống rồi vươn lên từ từ (`760 ms`):** thêm nhịp thở đàn hồi mềm (`breath` 36%, mượt bậc 5, lan từ kim giữa ra 2 bên) cho từng cột sóng mỗi khi đổi bài.

## v1.5.1 (2026-12-13)
- **Sửa triệt để toàn bộ lỗi giật/nháy khi chuyển bài trên Now Playing:**
  - **Không còn nháy nút Play/Pause (`⏸ → ▶ → ⏸`) & lệch thời lượng bài:** `PlaybackController` giữ trạng thái `isPlaying` ổn định xuyên qua khung đệm `STATE_BUFFERING` khi chuyển bài, ưu tiên `track.durationMs` chuẩn từ Room và cache danh sách hàng đợi để không dựng lại hàng nghìn phần tử trên main thread mỗi lần đổi bài.
  - **Triệt tiêu hoàn toàn cú nháy khung đầu (`mới → cũ → mới`) của thanh sóng âm:** `ScrollingWaveformSeekBar` giữ nguyên `renderedBars` cho tới khi đồng bộ hoá hoán đổi nguyên tử cùng `barMorph = 0f`, giúp cột sóng co ngắn / vươn dài liên tục ngay từ khung hình đầu tiên (kể cả khi bấm Next/Prev liên tục).
  - **Sửa lỗi bật ngược qua lại giữa 2 bài & chữ tiêu đề đè nhau:** dọn cờ `userInitiatedSwipe` chắc chắn sau mọi chạm kéo trên `HorizontalPager` và tách rõ fade-out / fade-in tuần tự cho tiêu đề bài hát để không còn bóng chữ chồng nhau.

## v1.5.0 (2026-12-13)
- **Giao diện xoay ngang hoàn chỉnh toàn ứng dụng (Landscape & Tablet):**
  - Chuyển thanh điều hướng đáy sang thanh **NavigationRail bên trái** trên màn hình ngang/tablet, giải phóng hoàn toàn 80 dp chiều cao cho danh sách nhạc, tìm kiếm và cài đặt.
  - Thu gọn **BrowserHeader** thành thanh công cụ 1 dòng sắc nét & **MiniPlayerBar** 1 dòng gọn gàng trong chế độ ngang để danh sách Thư viện hiển thị 4–5 dòng và cuộn lên xuống thoải mái không còn bị che khuất.
  - Thiết kế lại **Now Playing** và **Lyrics** riêng cho màn hình ngang điện thoại (`compactHeight`): ảnh bìa bên trái kèm gợi ý Lyrics gọn, cột điều khiển bên phải cân đối với cụm nút **Play/Pause tròn chuẩn 52 dp**, Prev/Next, Shuffle & Repeat đầy đủ không bao giờ bị bẹp nút; màn Lyrics gộp thanh tua và nút phát thành 1 hàng gọn.
- **Hiệu ứng chuyển bài & cột sóng âm co giãn mượt:**
  - Khi sang bài (Next/Prev hoặc tự chuyển bài), từng cột sóng âm trên màn hình **co ngắn / vươn dài mượt theo làn sóng (`barMorph` 400 ms)** từ hình dạng bài cũ sang bài mới thay vì giật bật đột ngột.
  - Thêm chuyển cảnh trượt có hướng (`AnimatedContent`) cho tên bài / nghệ sĩ / thông số FLAC, tối ưu `HorizontalPager` (thêm `key`, bỏ chặn khi bấm Next liên tiếp, cache `ImageRequest` trong `TrackArtwork`) giúp sang bài mượt tuyệt đối.

## v1.4.3 (2026-12-13)
- **Thanh sóng âm & thanh tiến độ Lyrics mượt tuyệt đối 60/120fps, tô cột theo từng pixel qua kim giữa:**
  - Dùng vòng lặp `withFrameNanos` liên tục khoá pha mềm (`±8%`) thay vì huỷ/chạy lại mỗi 250 ms khi `MediaController` gửi mốc thời gian, triệt tiêu hoàn toàn hiện tượng giật cục hay giật lùi nhỏ; chỉ redraw `Canvas` không recompose lại cây UI 120 lần/giây.
  - Cắt `clipRect` chính xác tại trục kim giữa `centerX` để kim đi đến đâu tô tối cột sóng âm mượt theo từng pixel đến đấy thay vì nhảy màu nguyên cột.
- **Vuốt thoát Now Playing quay thẳng về đúng vị trí cũ:** vuốt xuống, vuốt từ viền trái sang phải hoặc bấm Back trên màn Đang phát chỉ đóng màn Đang phát để trả về đúng tab/màn hình/vị trí cuộn trước đó thay vì ép nhảy sang album của bài đang hát.

## v1.4.2 (2026-12-13)
- **Hiển thị ngay kết quả chỉnh sửa Album cho cả nhóm Bài lẻ (`Loose tracks`) lẫn Album lồng thư mục:** sửa `FolderAlbumGrouper` để ưu tiên hiển thị tên album, nghệ sĩ và năm vừa chỉnh sửa ngay ở danh sách thư mục.
- **Hộp thoại sửa bài hát/album gọn không bị bàn phím che nút Lưu:** thêm `imePadding()` và giới hạn chiều cao cuộn gọn cho `EditTrackDialog` / `EditAlbumDialog` để nút `Save` / `Cancel` / `Reset` luôn hiện rõ phía trên bàn phím.

## v1.4.1 (2026-12-13)
- **Triệt tiêu hoàn toàn lỗi giật/nhảy khung header & chữ chồng bóng khi vào/ra album:** đưa toàn bộ trang (`BrowserHeader` + thanh chế độ duyệt + `LazyColumn` có nền đặc) vào trong mỗi trang riêng của `AnimatedContent` kèm state thu gọn header độc lập theo từng màn hình, loại bỏ hoàn toàn cú nhảy đột ngột 112dp khi chuyển giữa màn đang thu gọn và màn mở rộng.

## v1.4.0 (2026-12-13)
- **Nhấn giữ chỉnh sửa thông tin nội bộ (Room DB v2 → v3, 100% chỉ đọc file gốc):**
  - Nhấn giữ **Thư mục**: chọn **Đổi tên thư mục** (tên hiển thị riêng trong nichee, có nút Khôi phục gốc) hoặc **Loại khỏi thư viện**.
  - Nhấn giữ **Album**: chỉnh sửa **tên album, nghệ sĩ, năm phát hành, thể loại** áp dụng đồng bộ cả album.
  - Nhấn giữ **Bài hát**: chỉnh sửa **tên bài, nghệ sĩ, album, năm, số bài, thể loại** — đồng bộ ngay khắp Thư viện, Tìm kiếm, Đang phát và Hàng đợi mà tuyệt đối không sửa file FLAC gốc.
- **Trình chọn thư mục con gọn nhẹ trong Cài đặt (`MusicFoldersPickerSheet`):** thu gọn mục Kho nhạc thành 1 dòng sổ lên cây thư mục con có ô tích 3 trạng thái để bật/tắt chi tiết từng thư mục con.
- **Sửa dứt điểm lỗi nhảy vị trí cuộn khi Back:** tách riêng `LazyListState` và vị trí thu gọn header theo từng màn hình (lệch 0 pixel khi bấm Back và cuộn tiếp).

## v1.3.1 (2026-12-13)
- **Tối giản 2 nút Shuffle & Repeat:** bỏ nền tròn, giữ thiết kế sạch gọn (tắt = xám mờ, bật = trắng sáng trên OLED / đen đậm trên Light kèm chấm chỉ báo nhỏ và nhãn trạng thái 1.3 giây khi bấm).
- **Sửa lỗi xuống dòng ô tìm kiếm:** rút gọn chữ gợi ý và khoá 1 dòng (`maxLines = 1`, `Ellipsis`) cho cả tab Tìm kiếm và hộp thoại tìm lời bài hát.

## v1.3.0 (2026-12-13)
- **Giao diện Đen chuẩn OLED (`#000000`) + đổi Theme trong Cài đặt:** thay hoàn toàn bảng màu nâu/be cũ bằng màu đen tuyệt đối OLED cho chế độ Tối, bổ sung chế độ **Sáng** sắc nét và **Theo thiết bị** ngay trong Cài đặt (`AppThemeMode`), tự đồng bộ màu icon thanh trạng thái & điều hướng.
- **Trạng thái Trộn bài (Shuffle) & Lặp lại (Repeat) cực kỳ rõ ràng:** nút bật được tô nền tương phản cao + chấm chỉ báo bên dưới + hiển thị nhãn trạng thái tức thì (`Shuffle on/off`, `Repeat all/one/off`) khi bấm.
- **Thanh tiến trình gọn gàng trong Lyrics:** chuyển đáy màn hình lời bài hát sang thanh trượt mảnh (`SlimLyricsProgressBar`) chạy mượt 60/120fps, dễ kéo tua mà vẫn tinh gọn.
- **Gợi ý `^ Lyrics` tinh tế hơn:** bỏ khung sáng toàn thanh khi chạm, tăng cỡ chữ & mũi tên cho dễ đọc hơn và thêm hiệu ứng nhảy nhẹ mời vuốt lên.

## v1.2.1 (2026-12-13)
- **Thanh sóng âm 120fps mượt tuyệt đối:** nội suy vị trí phát theo khung hình màn hình (`withFrameNanos`) thay vì nhảy từng nấc 500 ms, đồng thời gắn luôn thanh sóng âm cuộn giữa vào đáy màn hình **Lyrics**.
- **Sửa dứt điểm lỗi giật khi bấm Next:** tách rõ thao tác vuốt bìa của người dùng (`DragInteraction.Start`) khỏi hiệu ứng trượt tự động khi bấm nút Next/Prev để không bị kích hoạt phát lại từ `0:00` lần thứ hai.
- **Cân đối lại màn Đang phát:** đẩy cụm nút phát lên gần ảnh bìa hơn, tạo khoảng thở thoáng phía trên gợi ý `^ Lyrics`.
- **Header thư viện mượt 1:1 theo ngón tay:** thay cơ chế co giãn bật/tắt bằng `NestedScrollConnection` nội suy từng pixel không nhảy layout hay tạo khoảng trống khi cuộn.
- Bỏ mục `Easy Gestures` khỏi `README.md` và `README.vi.md`.

## v1.2.0 (2026-12-13)
- **Mặc định Tiếng Anh + tuỳ chọn Tiếng Việt:** chuyển toàn bộ chuỗi giao diện mặc định sang Tiếng Anh (`values/strings.xml`) và lưu bản Tiếng Việt tại `values-vi/strings.xml`, kèm nút chọn **English / Tiếng Việt** ngay trong Cài đặt (`AppLocaleManager`, hỗ trợ API 24–37).
- **Trang giới thiệu khách hàng song ngữ:** viết lại `README.md` (tiếng Anh mặc định, dễ hiểu cho người không chuyên, thêm icon bắt mắt) và bổ sung `README.vi.md` (tiếng Việt).
- **Thanh tiến độ sóng âm cuộn giữa (`ScrollingWaveformSeekBar`):** thay thanh tua chuẩn bằng sóng âm cột tròn cuộn qua kim giữa (bên trái mờ, bên phải sáng, kéo trái/phải tua trực tiếp theo tay).
- **Phóng to ảnh bìa & tinh chỉnh Lyrics:** mở rộng ảnh bìa trên màn Đang phát gần sát 2 cạnh; thu nhỏ & làm mờ gợi ý `^ Lyrics` ở đáy màn hình; hỗ trợ vuốt xuống mượt từ danh sách lời bài hát (nested scroll + thanh trên/dưới) để quay thẳng về màn Đang phát.

## v1.1.0 (2026-12-13)
- **Gộp album đa phần triệt để:** mở rộng `FolderAlbumGrouper` tự gộp `(One)/(Two)`, `Side A/B`, `Part 1/2`, `LP1/LP2`, số La Mã và mọi thư mục con cùng cấp trùng tag `ALBUM` (khắc phục lỗi *Lift Yr. Skinny Fists Like Antennas to Heaven!* bị tách làm 2 album).
- **Animation chuyển cảnh mượt:** thêm `HorizontalPager` trượt ảnh bìa theo tay kèm hiệu ứng chiều sâu/scale khi vuốt đổi bài trên Now Playing, và chuyển cảnh zoom/fade mượt (`AnimatedContent`) giữa các màn duyệt thư viện.
- **Điều khiển hoàn toàn bằng thao tác vuốt & Lyrics toàn màn hình:** bỏ 2 nút Lyrics và Album khỏi thanh trên Now Playing; **vuốt xuống** hoặc **vuốt từ viền trái sang phải** tự thu nhỏ mượt; **vuốt từ dưới lên** mở màn hình Lyrics cỡ chữ lớn (bỏ nhãn nguồn kỹ thuật).
- **Cài đặt dễ hiểu cho người không chuyên:** viết lại toàn bộ tiêu đề & mô tả Cài đặt bằng ngôn ngữ đời thường, thu gọn danh sách thông số PCM kỹ thuật của DAC vào mục mở rộng tuỳ chọn.

## v1.0.0 (2026-12-13)
- **M6 (T-16, T-17, T-18):**
  - Bỏ qua quét lại thư viện mỗi lần mở app bằng `MediaStore.getVersion()` / `getGeneration()` (mở lạnh lần 2 đạt `778 ms`, không nháy tiến độ quét).
  - Hiển thị tiêu đề album sạch lấy từ tag `ALBUM` (fallback cắt tiền tố năm khỏi tên thư mục, giữ nguyên thứ tự sắp xếp theo thời gian `2022 → 2023 → 2025` và hiện năm ở dòng phụ).
  - Vuốt dọc xuống để thu nhỏ `NowPlayingScreen` với hiệu ứng lò xo mượt mà + nút/chạm tên album nhảy thẳng về album đang nghe.
- **M7 (T-19):**
  - Migration Room DB `v1 → v2` (thêm cột `genre` và bảng cache `lyrics`, không mất dữ liệu).
  - Giữ chế độ **Thư mục (Gộp album)** làm mặc định, bổ sung 5 chế độ duyệt mới: **Tất cả bài hát**, **Album**, **Nghệ sĩ**, **Thể loại**, **Năm**.
- **M8 (T-20):**
  - Hệ thống **Lyrics đồng bộ 3 tầng** (từng từ ELRC/YRC → từng dòng LRC → lời tĩnh), chạm dòng để tua, tự cuộn theo nhạc.
  - Ưu tiên offline (tệp `.lrc` cạnh bài & tag `LYRICS`/`SYNCEDLYRICS` trong FLAC) → cache vĩnh viễn trong Room → **LRCLIB** + tuỳ chọn **NetEase YRC** + **Tìm lời thủ công**; có công tắc bật/tắt mạng riêng trong Menu.
- **M9 (T-21):**
  - Thiết kế bộ **Adaptive App Icon** mới (đủ mật độ API 24–37) và **Hero Banner** tông nâu espresso ấm.
  - Hoàn thiện `README.md` kèm ảnh chụp giao diện, giấy phép `MIT`, cấu hình bản ký **Release APK** (R8 minify = `3.92 MB`) và phát hành lên `https://github.com/namtit2932k/nichee`.

## v0.5.1 (2026-12-12)
- Lọc trùng danh sách định dạng mixer USB DAC trên Android 14+ (ưu tiên `channelMask` chuẩn thay vì trùng lặp với channel index mask, rút gọn từ 36 dòng xuống 18 dòng rõ ràng).
- Tự động mở lại `AudioTrack` ngay khi bật/tắt công tắc `Bit-perfect USB DAC (Android 14+)` trong `PlaybackService` (vẫn giữ nguyên gapless khi chuyển bài cùng tần số).
- Hoàn tất nghiệm thu thực tế **T-13 & T-14** trên máy Android 17 với USB-C DAC rời: xác nhận `AudioFlinger` chuyển luồng USB HAL chuẩn theo tần số gốc `44.1 kHz / 16-bit`, `96 kHz / 24-bit` và `192 kHz / 24-bit` không resample 48 kHz.

## v0.5.0 (2026-12-12)
- Hoàn thiện kiến trúc đường ra âm thanh M5 (T-13, T-14): thêm `UsbMixerFormatSelector` (+ unit test) chọn tối ưu định dạng mixer USB DAC theo tần số lấy mẫu & bit depth, tự động căn chỉnh `DefaultAudioSink` giữa float PCM và integer PCM khi USB DAC dùng `MIXER_BEHAVIOR_BIT_PERFECT` PCM nguyên, và hỗ trợ khớp tần số gốc (`HIFI_NATIVE_RATE`) trên cổng `hifi_playback` có `mixerBehaviors: 0`.
- Phân biệt trung thực 3 trạng thái trên màn Thông tin đường ra âm thanh: Bit-perfect USB, Hi-Res USB Mixer (khớp tần số gốc), và Mixer hệ thống (float PCM).
- Ghi nhận kết quả khảo sát USB Audio HAL trên Android 17 và xác minh FLAC API 24 vào `DECISIONS.md`; kiểm chứng giao diện Tablet `1024×768` và 0 cảnh báo `NewApi` cho API 24–37 (T-15).

## v0.4.3 (2026-12-12)
- Tự ẩn bàn phím ảo khi chọn kết quả Tìm kiếm, chuyển tab hoặc mở Now Playing.
- Nâng cấp tìm kiếm bỏ dấu tiếng Việt / Unicode (`LibrarySearchEngine`).
- Giữ kèm tên album cha cho các thư mục phần con dạng `(One)` / `(Two)` (vd *Godspeed You! Black Emperor*) trong `FolderAlbumGrouper`.
- Ghi log `AudioOutputInspector` chi tiết các định dạng mixer USB DAC hỗ trợ trên Android 14+.

## v0.4.1 (2026-12-12)
- Sửa khoảng cách khi `BrowserHeader` thu gọn dưới thanh trạng thái cao.
- Chuẩn hoá hiển thị tần số lấy mẫu sang dấu chấm (`44.1 kHz`) theo chuẩn kỹ thuật âm thanh.

## v0.4.0 (2026-12-12)
- Quét thư viện nhạc offline qua MediaStore (API 24–37), đọc header FLAC (16/24-bit, sample rate, ReplayGain) + Media3 MetadataRetriever, cache tăng dần vào Room DB (T-02).
- `PlaybackService` (`MediaSessionService`) hỗ trợ phát nền Android 17 (giữ foreground 10 phút khi tạm dừng), xuất PCM float (`setEnableFloatOutput(true)`), gapless theo album, tự tạm dừng khi rút tai nghe (T-03).
- `FolderAlbumGrouper` thuần Kotlin với đủ 8 quy tắc gộp album + natural sort + gộp `CD1/Disc 2` + nhóm `Bài lẻ` + giữ vị trí cuộn khi bấm `↑` (T-04, T-05).
- Giao diện nền tối với header ảnh bìa thu gọn kèm chip bo tròn, ảnh bìa nhúng tải bằng Coil 3, bottom bar 4 nút, Mini Player nổi, màn Now Playing vuốt đổi bài kèm dòng thông tin kỹ thuật `FLAC · bit · kHz · kbps` (T-06, T-07).
- Hàng đợi (Queue sheet xem/sắp xếp/xoá), Shuffle, Repeat (Tắt/Tất cả/1 bài), nhớ bài & vị trí cuối khi mở lại app (T-08).
- Tìm kiếm nhanh bài hát & album trong thư viện (T-09).
- ReplayGain (Tắt / Track / Album) áp qua `player.volume` (chỉ giảm âm, tự bỏ qua khi bật Bit-perfect USB) (T-10).
- Màn Menu & Thông tin đường ra âm thanh: chọn thư mục gốc, hiển thị song song định dạng tệp nguồn và đầu ra `AudioTrack` thực tế, công tắc Bit-perfect USB DAC (Android 14+, mặc định tắt) và danh sách định dạng mixer USB DAC hỗ trợ (M5).

## v0.0.1 (2026-12-12)
- Khởi tạo project Android (`com.namnh.nichee`, minSdk 24, compile/targetSdk 37), cấu trúc package, version catalog, debug keystore cố định và màn hình trống theo theme tối nâu ấm (T-01).

## Chưa phát hành
- Tạo bộ tài liệu dự án.
- Thiết lập môi trường phát triển Android trên Windows (Android Studio, JBR/JDK 25, Android CLI, Android SDK API 37 trên ổ D, AVD API 24 & 37, scrcpy) và xác nhận kết nối `adb` với máy test Android 17 (T-00).
