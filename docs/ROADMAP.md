# Roadmap
Trạng thái: TODO / DOING / REVIEW / DONE. Mỗi milestone kết thúc bằng một APK.

## M0: Khung dự án (v0.0.x)
- [x] T-00 DONE Chạy skill `setup-env`. NT: `.\gradlew --version` và `adb devices` chạy được, thấy điện thoại.
- [x] T-01 DONE Tạo project, cấu trúc package, version catalog, keystore debug, `.gitignore`, git init. Nghiệm thu: APK cài được, mở ra màn trống đúng theme tối. (Đã cài và chạy trên máy test Android 17.)

## M1: Nghe được FLAC (v0.1.x)
- [x] T-02 DONE Xin quyền, quét MediaStore, lưu Room. NT: số bài trong Modern khớp với số file (tham chiếu 312). (Đã kiểm chứng trên máy test: Modern = 312, Classic = 481, Prog = 804, Game OST = 1448, tổng 3.537 bài.)
- [x] T-03 REVIEW PlaybackService + MediaSession, float output, danh sách bài phẳng tạm thời. NT: phát FLAC 16 và 24-bit, điều khiển từ lockscreen, tắt màn hình 15 phút không ngắt. (Đã kiểm chứng trên máy test Android 17: phát FLAC ổn định không crash, `dumpsys media.audio_flinger` xác nhận track xuất `AUDIO_FORMAT_PCM_FLOAT` (0x5).)

## M2: Duyệt thư mục (v0.2.x)
- [x] T-04 DONE `FolderAlbumGrouper` + unit test cho đủ 8 quy tắc trong PROJECT.md.
- [x] T-05 DONE Màn thư mục gốc, màn gộp album, màn album, nút ↑. NT: bấm Modern thấy ngay 3 album Black Country, New Road theo thứ tự 2022, 2023, 2025. (Đã xác minh trên máy test: menu `⋮` chuyển Cây thư mục ↔ Gộp album mượt; nút `↑` giữ vị trí cuộn.)

## M3: Giao diện (v0.3.x)
- [x] T-06 DONE Header ảnh bìa + chip, danh sách, bottom bar. (Đã xác minh cả màn dọc và xoay ngang; vá khoảng cách header thu gọn ở `v0.4.1`.)
- [x] T-07 DONE Mini player, Now Playing, dòng thông tin kỹ thuật. (Đã xác minh với cả 16-bit/44.1 kHz và 24-bit/192 kHz FLAC, xoay ngang cân đối.)

## M4: Hoàn thiện v1 (v0.4.x)
- [x] T-08 DONE Queue, shuffle, repeat, nhớ vị trí. (Đã xác minh: QueueBottomSheet 312 bài, mở lạnh lần 2 tự khôi phục đúng bài nghe dở ở trạng thái tạm dừng.)
- [x] T-09 DONE Tìm kiếm. (Đã xác minh + nâng cấp tìm kiếm bỏ dấu tiếng Việt/Unicode và tự ẩn bàn phím ở `v0.4.3`.)
- [x] T-10 REVIEW ReplayGain (track/album). (Pass `ReplayGainCalculatorTest`, UI chọn Tắt/Track/Album hoạt động.)
- [x] T-11 REVIEW Kiểm tra gapless và đường ra audio trên máy thật, ghi kết quả. (Đã xác minh: FLAC 16-bit/44.1 kHz và 24-bit/192 kHz xuất đúng `AUDIO_FORMAT_PCM_FLOAT` (0x5) ở 44100/192000 Hz vào HAL 32-bit, chuyển bài tự động không crash.)
- [x] T-12 DONE Hiệu năng với thư viện lớn. (Mở lạnh lần 2 từ Room đạt **684 ms** < 1 giây; benchmark 10.000 bài pass.)

## M5: Đường ra âm thanh (v0.5.x)
- [x] T-13 DONE Spike: in ra định dạng USB DAC và điện thoại hỗ trợ trên máy thật. NT: ghi kết quả vào DECISIONS, đề xuất làm hay không. (Đã kiểm chứng trực tiếp với USB-C Hi-Res DAC trên Android 17: `getSupportedMixerAttributes()` trả về 18 định dạng duy nhất `PCM 16/24/32-bit` × `44.1/48/88.2/96/176.4/192 kHz`, toàn bộ `MIXER_BEHAVIOR_DEFAULT` khớp với `mixerBehaviors: 0` của cổng `hifi_playback`; đã ghi `DECISIONS.md`.)
- [x] T-14 DONE Bit-perfect USB (nếu T-13 khả thi), màn thông tin đường ra. NT: `dumpsys media.audio_flinger` khớp sample rate của file 44.1 và 96 kHz. (Đã kiểm chứng trực tiếp với USB-C DAC rời ở `v0.5.1`: bật công tắc kích hoạt luồng USB HAL riêng khớp chuẩn `44100 Hz / PCM 16-bit`, `96000 Hz / PCM 24-bit`, và `192000 Hz / PCM 24-bit` không bị resample 48 kHz; tự tắt ReplayGain và hiển thị đúng trạng thái trên màn Đường ra âm thanh. *Đính chính từ `v1.6.2` / `D-11`: `MIXER_BEHAVIOR_BIT_PERFECT` chỉ gắn cho nguồn 16-bit khớp chuẩn sample rate, còn nguồn 24/32-bit giữ `PCM_FLOAT` + `HIFI_NATIVE_RATE` để không bị hạ bit depth.*)
- [ ] T-15 DOING Ma trận test: DAC, tai nghe dây, Bluetooth; emulator API 24, 29, 34, 37 và một tablet. (Đã xác minh trên máy thật Android 17: USB-C DAC rời 44.1/96/192 kHz và tai nghe Bluetooth ở cả AAC 44.1 kHz lẫn LDAC 32-bit/96 kHz + nút điều khiển phần cứng/AVRCP/đánh thức nền; 0 lỗi `NewApi`/`InlinedApi` cho minSdk 24 → compileSdk 37; kiểm tra Tablet dọc `800×1280` & ngang `1280×800`; còn thiếu emulator API 24/29/34.)

## M6: Tối ưu & đánh bóng trải nghiệm cốt lõi (v0.6.x)
- [x] T-16 DONE Chống quét lại mỗi lần mở app: kiểm tra `MediaStore.getVersion/getGeneration`, bỏ qua quét (< 5 ms) nếu không đổi, quét ngầm im lặng khi có thay đổi nhỏ, chỉ hiện tiến độ lúc quét lần đầu hoặc khi bấm Quét lại. (Mở lạnh lần 2 đạt **778 ms**, không nháy thanh quét.)
- [x] T-17 DONE Tiêu đề album chuẩn trong chế độ Gộp album: giữ sort theo tên thư mục (tiền tố năm), hiển thị tên album sạch từ tag `ALBUM` (fallback cắt tiền tố năm) kèm năm ở dòng phụ.
- [x] T-18 DONE Vuốt xuống thu nhỏ Now Playing có animation mượt + quay về màn hình trước đó.

## M7: Chế độ duyệt thư viện mở rộng (v0.7.x)
- [x] T-19 DONE Giữ chế độ Thư mục (Gộp album) làm mặc định, thêm chế độ duyệt: Tất cả bài hát, Album, Nghệ sĩ, Thể loại (migration Room `v1 → v2` thêm cột `genre`), Năm. (Pass `LibraryCategoryBuilderTest`, migration `v1 → v2` chạy sạch.)

## M8: Hệ thống Lyrics đồng bộ (v0.8.x)
- [x] T-20 DONE Engine Lyrics 3 tầng (Word-level ELRC/YRC → Line-level LRC → Plain): đọc local `.lrc`/tag FLAC → cache Room (`lyrics`) → LRCLIB + tuỳ chọn NetEase YRC + tìm thủ công; có công tắc mạng trong Menu. (Pass `LyricsParserTest`.)

## M9: Thương hiệu & phát hành GitHub (v1.0.0)
- [x] T-21 DONE Tạo Adaptive App Icon, Banner, trang `README.md` (kèm ảnh chụp máy thật), cấu hình ký Release APK (`v1.0.0` + R8 = 3.92 MB), push lên `https://github.com/namtit2932k/nichee` và chuẩn bị phát hành Release.

## M10: Chỉnh sửa nội bộ & trải nghiệm nâng cao (v1.3.x – v1.4.x)
- [x] T-22 DONE Giao diện Đen chuẩn OLED + chuyển Theme (Sáng/Tối/Theo máy), tối giản nút Shuffle/Repeat, tối ưu ô Search 1 dòng & Lyrics (`v1.3.0` – `v1.3.1`).
- [x] T-23 DONE Chỉnh sửa tên Thư mục, thông tin Album/Bài hát nội bộ trong Room DB `v3` (chỉ đọc file gốc), trình chọn thư mục con 3 trạng thái, cố định vị trí cuộn & header khi Back (`v1.4.0` – `v1.4.2`).
- [x] T-24 DONE Thanh sóng âm & thanh tiến độ Lyrics chạy mượt 60/120fps khoá pha mềm + tô màu theo từng pixel tại kim giữa + vuốt thoát Now Playing quay thẳng về màn hình trước đó (`v1.4.3`).
- [x] T-25 DONE Giao diện xoay ngang hoàn chỉnh toàn ứng dụng (`NavigationRail`, `BrowserHeader` 1 dòng, `MiniPlayerBar` gọn, `NowPlaying` & `Lyrics` cân đối không bẹp nút) + hiệu ứng chuyển bài & cột sóng âm co giãn chậm rãi mượt (`v1.5.0` – `v1.5.2`).
- [x] T-26 DONE Tối ưu hiệu năng 120Hz toàn ứng dụng (`AsyncImage` downsample + cache bìa theo album, tách `positionState` 250 ms, 0 recompose khi cuộn `BrowserHeader` & trượt `HorizontalPager`, mở khoá max refresh rate) + bấm bài mở thẳng Now Playing không restart bài đang phát (`v1.5.3`).
- [x] T-27 DONE Đánh bóng UI/UX (bỏ pill `nichee`, gộp `Select` 1 hàng, highlight bài đang phát + 3 cột equalizer, Sort trong menu `⋮`, tương phản Switch OLED, nút `Rescan` inline + footer `sickyturtlez`, dời nhãn `Repeat/Shuffle`), refactor toàn dự án dùng chung `core/ui/` (`NicheeMotion`, `DismissibleOverlaySheet`, `NicheeComponents`, `MediaRows`) + cập nhật README, chụp mới 5 ảnh OLED và dọn sạch thông tin thiết bị cá nhân / thương hiệu bên thứ ba (`v1.5.4`).
- [x] T-28 DONE Responsive toàn ứng dụng cho mọi tỷ lệ điện thoại (`16:9`, `19.5:9`, `20:9`, chia đôi màn hình), xoay ngang và tablet dọc/ngang (lưới 2 cột cho màn rộng `>= 680dp`, `computeNowPlayingLayoutMetrics` + unit test) + chuyển trạng thái `Repeat / Shuffle` lên thanh tiêu đề `Crossfade` khóa tâm `0dp` + hoàn thiện Bluetooth (`MediaButtonReceiver`, `onPlaybackResumption`, AVRCP, auto-pause/opt-in auto-resume, kiểm thử thực tế AAC & LDAC 96 kHz) + chủ đề signature **`nichee (Orange)`** với gradient ánh sáng trầm, phóng to ảnh bìa danh sách và gộp chọn Chủ đề / Ngôn ngữ bằng bảng trượt (`v1.5.5` – `v1.5.6`).

## M11: Equalizer chuẩn Hi-Res (v1.6.x)
- [x] T-29 DONE **Spike DSP trên đường float:** xác minh bytecode Media3 `1.11.1` (`DefaultAudioSink` bỏ qua `AudioProcessorChain` khi bật float output) -> chốt kiến trúc bọc `ForwardingAudioSink` (`EqualizerAudioSink`) với bộ lọc biquad 64-bit thuần Kotlin giữ nguyên `16/24/32-bit` và `PCM_FLOAT` (`44.1–192 kHz`), tự động bypass 100% nguyên bản (bit-exact) khi tắt EQ, để phẳng hoặc bật Original quality cho USB-C DAC; ghi quyết định vào `docs/DECISIONS.md` (`v1.6.0`).
- [x] T-30 DONE **10-band Graphic EQ + Preamp + Preset:** thay thế hoàn toàn màn hình chờ bằng giao diện thẻ đồng bộ Settings, đồ thị đáp ứng trực tiếp 65× nhanh hơn, 10 thanh kéo có khấc `0.1 dB` kèm rung phản hồi + chạm số để nhập tay (tự hoàn về số cũ nếu sai), Preamp, 8 cấu hình mẫu sẵn + mục **Saved presets** riêng biệt ghi nguyên tử không nháy, và khoá đồng bộ toàn bộ khi tắt công tắc EQ (`v1.6.0`).
- [x] T-31 DONE **Parametric EQ & nhập AutoEQ (`.txt`):** parser thuần Kotlin (`AutoEqParser`) hỗ trợ `PK / LSC / HSC` và `Preamp` từ `autoeq.app`, đặt gọn 1 nút `Import .txt` duy nhất trong tab `AutoEQ` (`v1.6.0`).

## M11.5: Củng cố nền tảng (v1.6.9 – v1.6.11)
- [x] T-42 DONE **GitHub Actions CI** (`.github/workflows/ci.yml`): tự chạy `testDebugUnitTest`, `lintDebug`, `lintVitalRelease`, `assembleRelease` (kiểm tra R8, không đưa keystore vào CI, cache Gradle, tự cài `platforms;android-37.2` + `build-tools;37.0.0`) mỗi push/PR lên `main`. (Đã xác minh run #1 xanh trên GitHub Actions `5m 50s`, Gradle 9.9.4, 114/114 unit test + lint + R8 release pass.)
- [x] T-43 DONE **Khóa bài hát ổn định (Room `v5`)** (`D-11`): thêm cột `stableKey = lowercase(normalizedRelativeFolderPath + "/" + fileName)` (không đưa `fileSize`) trên `tracks` + chỉ mục `index_tracks_stableKey`, giữ `tracks.id` cho URI/runtime, chuyển `track_overrides` và `lyrics` sang khóa chính `stableKey` qua `MIGRATION_4_5` (backfill Unicode đầy đủ bằng Kotlin, không mất dữ liệu); bật `exportSchema = true` (`5.json`) + unit test migration, schema và giả lập đổi MediaStore ID (`130/130` test pass, xác minh cài đè Room `v4 → v5` trực tiếp trên thiết bị thật ở **`v1.6.11`**).
- [x] T-44 DONE **Sửa B-01, B-03, B-04** (mỗi bug một commit kèm unit test): phân biệt lỗi mạng vs không tìm thấy lyrics (`B-01`, `3f83017`), chặn vòng lặp recreate player khi integer fallback sang float (`B-03`, `a5c45e9`), gỡ rule `-keep class androidx.media3.**` thừa để dùng consumer rules của Media3 (`B-04`, giảm APK release `3.98 MB → 3.22 MB`, tiết kiệm `774.5 KB`; 120/120 unit test pass, xác minh phát FLAC + MediaSession + phím media trên máy thật).
- [x] T-45 DONE **Kiểm thử máy thật B-02, B-06, B-07 & đính chính tài liệu B-08 (`D-12`):** xác nhận thực tế đọc được sidecar `.lrc` qua `MediaStore.Files` trên Android API 37 chỉ với `READ_MEDIA_AUDIO` (`B-02`); sửa triệt để `B-06` bằng ramp preamp 5 ms + giữ trạng thái `z1/z2` qua gapless `handleDiscontinuity()` (+2 test đo biên độ); gom `B-07` vào spike `T-40`; đã đính chính `B-08`.
- [x] T-46 DONE **Chốt quyền riêng tư Lyrics (`B-05`, `D-11`):** chuyển NetEase YRC sang tắt mặc định (opt-in), giữ LRCLIB bật mặc định, cập nhật minh bạch dữ liệu gửi đi và cách tắt offline 100% trong `README.md` & `README.vi.md`; phát hành **`v1.6.10`** (`125/125` unit test pass).
- [x] T-47 DONE **Sửa B-09, B-10, B-11** (mỗi bug một commit): thêm điều kiện cùng `albumArtist`/`artist` cho `mergeSameAlbumTagSiblings` + test âm (`B-09`, `b6803bc`), thêm unit test canh gác cú pháp `values-vi/strings.xml` (`B-10`, `b466b06`), trung tính hoá ghi chú thiết bị/vùng ROM trong KDoc & `CHANGELOG.md` (`B-11`, `ca364d9`); phát hành **`v1.6.9`** (`3.22 MB`, `123/123` unit test pass).

## M12: Tiện ích nghe hàng ngày — Playlist, Hẹn giờ & Widget (v1.7.x)
- [x] T-32 DONE **Playlist nội bộ (Room `v6`) & đọc `.m3u/.m3u8`:** tham chiếu bài bằng `stableKey` (`MIGRATION_5_6`, xuất schema `6.json`); chip duyệt `Playlists`, tạo/đổi tên/xoá, thêm từ nhấn giữ bài/album hoặc chế độ `Select`, bỏ bài lẻ/nhiều bài, nhập `.m3u/.m3u8` chỉ đọc qua `ACTION_OPEN_DOCUMENT` kèm hộp thoại liệt kê rõ bài không tìm thấy, đánh dấu bài thiếu rõ ràng và bỏ qua an toàn khi phát (`134/134` unit test pass, xác minh thực tế Room `v5 → v6` và CRUD playlist trên thiết bị thật ở **`v1.7.0`**).
- [x] T-33 DONE **Hẹn giờ tắt nhạc (Sleep Timer):** chạy trong `PlaybackService` (`15 / 30 / 45 / 60 phút`, hết bài hiện tại, và tùy chỉnh `1–480` phút); fade-out 5 giây nhân đúng gain ReplayGain và khôi phục ngay sau đó, tự bỏ fade-out khi chế độ chất lượng gốc USB DAC đang hoạt động (`D-11`); 2 điểm truy cập đồng bộ trên `NowPlayingScreen` (góc trái trên) và `Settings → Misc` dùng chung `SleepTimerSheet` mở/đóng 1 nấc mượt (`v1.7.1`, tinh chỉnh ở `v1.7.2`).
- [x] T-34 DONE **Widget màn hình chính (`RemoteViews` thuần, bỏ Quick Settings Tile theo `D-11`):** `NicheeMusicWidgetProvider` (`4×1` co giãn) hiển thị ảnh bìa bo góc thu nhỏ tối đa `144×144 px` (~80 KB, tránh vượt giới hạn binder), tên bài/nghệ sĩ, Play/Pause/Prev/Next, chạm mở thẳng Now Playing, đọc `WidgetStateStore` không giữ `PlaybackService` khi không phát (`144/144` unit test pass, xác minh đăng ký widget hệ thống & tinh chỉnh playlist/sleep timer trực tiếp trên thiết bị thật ở **`v1.7.2`** — hoàn tất **`M12`**).

## M13: Định dạng & Quản lý thư viện chuyên sâu (v1.8.x)
- [x] T-35 DONE **Album 1 file FLAC + `.cue` (Room `v7`):** đọc `CUESHEET` nhúng trong Vorbis Comment & binary block 5 của FLAC + đọc `.cue` cạnh file qua `MediaStore.Files` (không cần quyền mới), bộ parser `CueSheetParser` thuần Kotlin (`INDEX 00/01`, Unicode UTF-8/UTF-16/Windows-1252, khớp `.wav`↔`.flac`, bảo vệ EAC multi-file không tách nhầm file lẻ); mở rộng bài ảo bằng `MediaItem.ClippingConfiguration` + kế thừa album ReplayGain (`MIGRATION_6_7`, `7.json`, `stableKey` `#cue:nn`, tuyệt đối không cắt file gốc; `151/151` unit test pass, xác minh cài đè `v6 → v7` trên thư viện lớn thiết bị thật ở **`v1.8.0`**).
- [x] T-36 DONE **Ảnh bìa thư mục (`cover.jpg` / `folder.jpg` / `front.png`, `D-13`):** chuỗi tải 3 tầng chỉ đọc không thêm quyền `READ_MEDIA_IMAGES` (ảnh nhúng → `ContentResolver.loadThumbnail` API 29+ → `FolderCoverMatcher` thuần Kotlin hỗ trợ `cover/folder/front/album/*_cover.*` + lùi thư mục album cha cho `CD1`/`DISC 01`, loại trừ tệp ẩn/`.thumbnails`, tự thu gọn tối đa `768 px` lưu Coil `DiskCache` theo album + LRU thư mục giữ 120fps, đồng bộ `WidgetArtworkLoader`; `157/157` unit test pass, xác minh trên thiết bị thật ở **`v1.8.1`**).
- [x] T-37 DONE **Lịch sử & Thống kê nghe 100% offline (Room `v8`):** bảng `play_history` khóa theo `stableKey` (`MIGRATION_7_8`, xuất schema `8.json`, UPSERT an toàn từ API 24), `PlayHistoryTracker` thuần Kotlin trong `PlaybackService` dùng hẹn giờ một lần không polling tính đúng ngưỡng `min(30s, 50%)` (tua qua không tính, tạm dừng cộng dồn, lặp bài đặt lại), mục duyệt **`History`** (`Recently played`, `Most played` kèm huy hiệu lượt nghe, `Recently added` + thẻ thống kê tổng lượt/bài/thời gian) và nút **`Clear listening history`** kèm xác nhận trong `Settings → Misc` (`163/163` unit test pass, xác minh nâng cấp cài đè Room `v7 → v8` và giao diện thực tế trên thiết bị thật ở **`v1.8.2`**).
- [x] T-38 DONE **Sao lưu & Khôi phục JSON:** bộ codec thuần Kotlin không thêm dependency (`MinimalJson`, `BackupPayloadCodec`, `schemaVersion = 1`, khóa theo `stableKey`, bỏ qua trường lạ, tuyệt đối không chứa thông tin thiết bị), dùng `CreateDocument` / `OpenDocument` (không thêm quyền) qua `Settings → Misc → Backup & restore`, lưu & khôi phục nguyên tử trong 1 Room transaction + đồng bộ EQ live (tên thư mục đổi, tag sửa nội bộ, thư mục ẩn, playlist, lịch sử nghe, preset EQ, cài đặt chính); kèm giao diện `History` hero đĩa than tri ân mới & tối ưu ngưỡng nghe 15 giây (`166/166` unit test pass, xác minh thực tế trên thiết bị thật ở **`v1.8.3`** — hoàn tất **`M13`**).

## M14: Độ bền, Đa thiết bị & Tự động hoá kiểm thử (v1.9.x – v2.0)
- [x] T-39 DONE **Hoàn thiện ma trận tương thích & Android Auto (`v1.9.0`):** nâng `PlaybackService` lên `MediaLibraryService` (`MediaLibrarySession`), khai báo `automotive_app_desc.xml` + `MEDIA_PLAY_FROM_SEARCH`, cây duyệt thuần Kotlin `AndroidAutoLibraryTree` (4 mục `Recent · Folders · Albums · Playlists`, tìm kiếm offline bỏ dấu, mở rộng hàng đợi thông minh & phân trang an toàn); `172/172` unit test + lint sạch, xác minh cài đặt & chạy bản release không crash trên **emulator API 24 (`minSdk`)** và **thiết bị thật API 37** *(chưa kiểm thử thực tế trên màn hình xe / DHU)*.
- [x] T-40 DONE **Spike đường ra integer PCM 24/32-bit & USB (`D-11`, `D-14`):** kiểm tra bytecode Media3 `1.11.1` (`DefaultAudioSink.configure()` ép `ToInt16PcmAudioProcessor` khi `enableFloatOutput = false`, trong khi `AudioTrackAudioOutputProvider` & `AudioTrack` API 31+ đã hỗ trợ sẵn `ENCODING_PCM_24BIT_PACKED (21)` / `ENCODING_PCM_32BIT (22)`) + đối chiếu `c2.android.flac.decoder` và `AudioFlinger` thực tế; chốt **Phương án 1** (custom `AudioSink` thuần Kotlin ghi `AudioTrack` API 31+/34+ khi có phần cứng `BIT_PERFECT` 24/32-bit để xác minh), loại bỏ tự viết USB Audio Class driver/DSD; đã xuất báo cáo đo vào `docs/DECISIONS.md` (`D-14`, không viết code sản phẩm trong spike).
- [x] T-41 DONE **Compose UI Test (`D-15`, `v1.9.1`):** thêm bộ `ResponsiveLayoutComposeTest` (chỉ trong `androidTest`/`debug`, tăng `0 byte` cho APK release) kiểm tra tự động `NowPlayingScreen`, `BrowserScreen` (`History`/`Albums`) và `Settings` trên 4 kích thước (điện thoại dọc `390×844dp`, chia đôi màn hình `390×420dp`, điện thoại ngang `844×390dp`, máy tính bảng `1024×768dp`), chạy theo yêu cầu bằng `.\gradlew connectedDebugAndroidTest`; đồng thời phát hiện và sửa luôn lỗi ẩn nút `Lyrics` trên `NowPlayingScreen` khi chia đôi màn hình (`7/7` Compose UI Test + `172/172` unit test pass — **hoàn tất toàn bộ `M14`**).

## Backlog (không chặn milestone)
- Tách các file UI lớn (`EqualizerScreen`, `NowPlayingScreen`, `MenuAndAudioOutputScreen`) khi có task chạm tới, không refactor riêng lẻ.
- Rà soát accessibility (`contentDescription`, vùng chạm tối thiểu `48dp`, kiểm thử TalkBack).
- Baseline Profile tối ưu thời gian khởi động lạnh (hỏi duyệt dependency khi làm).
- Hộp chẩn đoán cục bộ cho phép người dùng tự xuất log lỗi ra file (100% offline).
- Ghi mã SHA-256 của release APK vào ghi chú phát hành GitHub.

## Bugs
| ID | Mô tả | Mức | Cần máy thật | Trạng thái |
|---|---|---|---|---|
| B-01 | Mất mạng bị lưu vào `negativeLookupIds` như "bài không có lyrics" | P1 | Không | DONE (`T-44`) |
| B-02 | Sidecar `.lrc` cạnh bài hát có thể không đọc được trên Android 13+ | P1 | Có | DONE (`T-45`, `D-12`: đọc được) |
| B-03 | Tạo player integer lỗi fallback sang float nhưng mixer vẫn giữ `BIT_PERFECT`, có thể lặp recreate | P2 | Không | DONE (`T-44`) |
| B-04 | `-keep class androidx.media3.** { *; }` làm R8 giảm hiệu quả | P3 | Không | DONE (`T-44`) |
| B-05 | Lyrics online & NetEase bật mặc định, README chưa nêu rõ dữ liệu gửi đi | P2 | Không | DONE (`T-46`) |
| B-06 | Đổi preset/preamp khi EQ đang bật chưa có ramp; chuyển bài gapless khi bật EQ reset state | P3 | Có | DONE (`T-45`) |
| B-07 | DAC chỉ khai báo mixer bit-perfect: nguồn 24-bit về `SYSTEM_DEFAULT` có thể bị resample | P2 | Có | DEFERRED (`T-40`, `D-12`) |
| B-08 | `ROADMAP`/`HANDOFF`/`DECISIONS` lệch thực tế (`T-14` bit-perfect 24-bit) | P3 | Không | DONE (`D-11`) |
| B-09 | `mergeSameAlbumTagSiblings` độ sâu 2 chưa kiểm tra cùng nghệ sĩ album (phòng ngừa gộp nhầm tên chung) | P3 | Không | DONE (`T-47`) |
| B-10 | Parser fallback ngôn ngữ chưa có unit test canh gác cú pháp XML chưa hỗ trợ (`plurals`, `xliff`, `\uXXXX`) | P3 | Không | DONE (`T-47`) |
| B-11 | KDoc `AppLocaleManager` & `CHANGELOG.md` còn nhắc vùng ROM / loại thiết bị cụ thể | P3 | Không | DONE (`T-47`) |
