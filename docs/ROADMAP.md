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
- [x] T-14 DONE Bit-perfect USB (nếu T-13 khả thi), màn thông tin đường ra. NT: `dumpsys media.audio_flinger` khớp sample rate của file 44.1 và 96 kHz. (Đã kiểm chứng trực tiếp với USB-C DAC rời ở `v0.5.1`: bật công tắc kích hoạt luồng USB HAL riêng khớp chuẩn `44100 Hz / PCM 16-bit`, `96000 Hz / PCM 24-bit`, và `192000 Hz / PCM 24-bit` không bị resample 48 kHz; tự tắt ReplayGain và hiển thị đúng trạng thái trên màn Đường ra âm thanh.)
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

## M12: Tiện ích nghe hàng ngày — Playlist, Hẹn giờ & Widget (v1.7.x)
- [ ] T-32 TODO **Playlist nội bộ (Room DB `v4`) & đọc `.m3u/.m3u8`:** tạo/đổi tên/xoá playlist, thêm từ menu nhấn giữ hoặc chế độ `Select` (`[×] N selected`), hỗ trợ đọc file `.m3u/.m3u8` có sẵn (chỉ đọc, tuyệt đối không sửa file gốc).
- [ ] T-33 TODO **Hẹn giờ tắt nhạc (Sleep Timer):** chọn nhanh 15 / 30 / 45 / 60 phút, hết bài hiện tại hoặc hết album hiện tại, kèm giảm âm lượng êm (fade-out 5 giây) trước khi tạm dừng.
- [ ] T-34 TODO **Widget màn hình chính & Quick Settings Tile:** widget OLED tối giản hiện ảnh bìa, tên bài, Play/Pause/Prev/Next cho màn hình chính.

## M13: Định dạng & Quản lý thư viện chuyên sâu (v1.8.x)
- [ ] T-35 TODO **Hỗ trợ Album 1 file FLAC + `.cue`:** parser CUE sheet thuần Kotlin trong `domain/` (+ unit test) để hiển thị & tua từng bài ảo theo mốc thời gian mà không cần cắt file gốc.
- [ ] T-36 TODO **Ảnh bìa thư mục (`cover.jpg` / `folder.jpg` / `front.png`):** fallback cho các album chưa nhúng ảnh vào tag (hỏi user về quyền đọc ảnh trước khi triển khai theo `docs/ARCHITECTURE.md`).
- [ ] T-37 TODO **Lịch sử & Thống kê nghe 100% offline:** thêm mục `Recently Played`, `Most Played`, `Recently Added` lưu cục bộ trong Room DB.
- [ ] T-38 TODO **Sao lưu & Khôi phục cấu hình (Export/Import JSON):** xuất/nhập 1 tệp JSON gọn chứa toàn bộ tên thư mục đã đổi, tag chỉnh sửa nội bộ, thư mục ẩn, playlist và preset EQ để chuyển máy không mất dữ liệu.

## M14: Độ bền, Đa thiết bị & Tự động hoá kiểm thử (v1.9.x – v2.0)
- [ ] T-39 TODO **Hoàn thiện ma trận tương thích (tiếp T-15):** kiểm thử **Android Auto** (`MediaLibraryService` duyệt thư mục/album trên xe) và emulator **API 24 / 29 / 34** (phần Bluetooth AAC/LDAC, nút điều khiển & tự tạm dừng/phát tiếp đã hoàn tất và xác minh thực tế ở `v1.5.6`).
- [ ] T-40 TODO **Spike USB DAC nâng cao:** đánh giá tính cần thiết của custom USB Audio Class driver (cho máy HAL không hỗ trợ `MIXER_BEHAVIOR_BIT_PERFECT` hoặc DSD/DoP) so với độ gọn nhẹ hiện tại (~3.86 MB).
- [ ] T-41 TODO **Compose UI Test & GitHub Actions CI:** tự động chạy `testDebugUnitTest` + `lintDebug` trên mỗi push/PR và bổ sung Compose UI test kiểm tra responsive đa kích thước.

## Bugs
(chưa có)
