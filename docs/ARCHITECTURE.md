# Kiến trúc

## Stack
- Kotlin, Jetpack Compose (Material 3, theme riêng), Coroutines + Flow
- AndroidX Media3: ExoPlayer + `MediaSessionService` (mốc: 1.11.x stable)
- Room (cache thư viện), DataStore (cài đặt), Coil (ảnh bìa)
- DI thủ công qua một `AppContainer`. Chưa cần Hilt.
- minSdk 24, target/compile SDK 37 (Android 17). Không native code ở v1 nên chạy mọi ABI.
- Phiên bản khai báo tại một chỗ: `gradle/libs.versions.toml`. Không dùng alpha/beta.

## Thư mục code (một module `app`, chia theo tính năng)
```
app/src/main/java/com/namnh/nichee/
  app/            Application, MainActivity, AppContainer, navigation
  core/model/     Track, Album, FolderNode (Kotlin thuần)
  core/ui/        theme, component dùng chung
  data/scanner/   MediaStore query, đọc tag
  data/db/        Room entity, DAO
  data/library/   LibraryRepository
  domain/         FolderAlbumGrouper, sort, queue (Kotlin thuần, không import android.*)
  playback/       PlaybackService, PlayerFactory, ReplayGain, audio sink
  feature/browser/  feature/player/  feature/search/  feature/settings/
app/src/test/     mirror của domain/ và data/
```
Chiều phụ thuộc: `feature -> domain -> core/model`; `feature -> data, playback`. Feature không import feature khác. UI không gọi thẳng DAO hay ExoPlayer (dùng repository / MediaController).

## Quét thư viện
- Quyền `READ_MEDIA_AUDIO` (API 33+), `READ_EXTERNAL_STORAGE` (API 24-32).
- Tìm file qua MediaStore; user chọn thư mục gốc. API 29+ dùng `RELATIVE_PATH`, API 24-28 suy đường dẫn từ cột `DATA`. Gói khác biệt này trong `data/scanner/`.
- Đọc tag, sample rate, bit depth, ReplayGain bằng metadata API của Media3; chỉ đọc lại file có `DATE_MODIFIED`/size đổi. Cache vào Room.
- Quét nền, hiện tiến độ, không chặn UI.
- Ảnh bìa: ưu tiên ảnh nhúng. `cover.jpg` cần thêm quyền đọc ảnh: hỏi user trước khi làm.

## Audio FLAC (đọc kỹ, dễ làm sai)
1. **24-bit mặc định bị hạ xuống 16-bit.** `DefaultAudioSink` chuyển PCM hi-res sang 16-bit nếu không bật `setEnableFloatOutput(true)`. Phải bật.
2. **Đường float bỏ qua AudioProcessor** (EQ, đổi tốc độ). Decoder FLAC của máy có thể trả float cả cho file 16-bit. Vì vậy:
   - ReplayGain v1 áp bằng `player.volume` (chỉ giảm âm; gain dương thì giữ 1.0), không dùng AudioProcessor.
   - EQ sau này: bọc `ForwardingAudioSink` trước `DefaultAudioSink`, cần spike và DECISIONS trước.
3. **Float không đồng nghĩa bit-perfect.** Mixer Android vẫn có thể resample. Kiểm tra thật bằng `adb shell dumpsys media.audio_flinger`, ghi kết quả vào HANDOFF.
4. Bit-perfect: xem mục "Đường ra âm thanh".
5. **Gapless**: đưa cả album vào playlist của một ExoPlayer, không tạo player mới mỗi bài. Test bằng `Live at Bush Hall`.
6. Audio focus, tạm dừng khi rút tai nghe, `foregroundServiceType="mediaPlayback"`.
7. Màn thông tin phải hiện đúng cả định dạng file LẪN định dạng đầu ra thực tế.

8. FLAC trên máy cũ: agent xác minh trong tài liệu Media3 từ API nào decoder FLAC được đảm bảo, rồi test emulator API 24. Nếu lỗi, đề xuất extension libFLAC (thêm native code) và chờ user duyệt.

## Đường ra âm thanh
| Đường ra | Hành vi |
|---|---|
| USB DAC (kể cả dongle USB-C có DAC) | Android 14+: hỏi `getSupportedMixerAttributes`; máy hỗ trợ thì cho bật bit-perfect (`setPreferredMixerAttributes`), khớp sample rate và bit depth của file. Không hỗ trợ: phát qua mixer hệ thống và nói rõ trên màn thông tin. |
| Tai nghe dây không qua DAC rời | Mixer hệ thống, float output cho hi-res. |
| Bluetooth | Codec (SBC/AAC/aptX/LDAC) do hệ thống và tai nghe quyết định, app không hứa chọn được codec, không bit-perfect. |

- Bit-perfect mặc định tắt. Khi bật: không ReplayGain, không EQ, không chỉnh gain trong app.
- Đổi đường ra: rút ra thì tạm dừng; cắm vào không tự phát; cấu hình lại sink không crash.
- Định dạng DAC nhận có thể không gồm float: cần spike (T-13) trước khi code bit-perfect.

## Android 17: phát nền
Hệ thống siết âm thanh chạy nền. Bắt buộc:
- Phát qua `MediaSessionService`, foreground service loại `mediaPlayback` (quyền `FOREGROUND_SERVICE_MEDIA_PLAYBACK`).
- Service được start khi app đang hiển thị, hoặc từ notification / nút tai nghe.
- Tạm dừng thì giữ foreground một khoảng (khoảng 10 phút) rồi mới dừng.
- Test trên máy thật: pause, khoá màn hình, bấm play trên tai nghe.
- Kiểm tra: https://developer.android.com/about/versions/17/changes/bg-audio

## Thành phần dùng chung (bắt buộc tái sử dụng, không copy-paste)
Mọi màn hình mới hoặc chỉnh sửa UI phải kiểm tra danh mục này trước khi viết composable mới (áp dụng quy tắc `ponytail`: tái sử dụng và xóa code thừa trước khi thêm mới):

- `core/ui/NicheeMotion.kt`: nguồn chuẩn duy nhất cho mọi spring, easing và thời lượng animation (`SheetEnterSpring`, `SheetExitSpring`, `SnapBackSpring`, `CoverGlideSpec`, `MetadataCrossfadeSpec`, `browserPageTransition`). Không hardcode số animation rải rác.
- `core/ui/DismissibleOverlaySheet.kt`: khung sheet toàn màn hình nền đặc (`OverlaySheetVisibility`, `DismissibleOverlaySheet`, `rememberDismissibleOverlaySheetState`, `sheetVerticalDismissDrag`, `computeSheetDragTransform` có unit test). Dùng chung cho mọi overlay vuốt đóng (Now Playing, Lyrics): trượt nền đặc, thu phóng bo góc `0 → 28dp`, làm mờ nền phía sau, hỗ trợ nested scroll và vuốt từ viền trái.
- `core/ui/NicheeComponents.kt`:
  - `PlayPauseCircleButton`: nút phát/tạm dừng tròn chuẩn (`requiredSize`, không bị bẹp khi xoay ngang).
  - `NicheePillButton` & `NicheeCircleIconButton`: nút pill bo tròn và nút icon tròn chuẩn cho header, thanh hành động (`Rescan`, `Select`, `Play`) và trạng thái rỗng.
  - `SheetDragHandle`, `EmptyStateMessage`, `PlayingEqualizerBars` (3 cột equalizer nhịp sống cho bài đang phát ở Library, Search và Queue).
- `core/ui/MediaRows.kt`: `MediaListRow`, `AlbumRow`, `TrackRow` dùng chung giữa Thư viện và Tìm kiếm (đảm bảo highlight bài đang phát và badge định dạng luôn đồng bộ).
- `core/ui/AudioCoverArt.kt`: `TrackArtwork` dùng `AsyncImage` nhẹ có downsample + disk/RAM cache; luôn truyền `cacheKey = track.albumCoverCacheKey()` ở danh sách, tìm kiếm và hàng đợi.
- `feature/player/WaveformSeekBar.kt`: `rememberSmoothPlaybackClock` / `advanceSmoothPlaybackPositionMs` (vòng lặp `withFrameNanos` khoá pha mềm dùng chung cho mọi thanh tiến độ).
- `domain/AudioTextFormatter.kt`: nguồn duy nhất định dạng thời lượng, tần số kHz, dòng kỹ thuật FLAC, badge định dạng (`formatTrackFormatBadge`) và phụ đề nghệ sĩ–album (`formatTrackSubtitle`).
- `playback/PlaybackController.kt`: tách `positionState` (nhịp 250 ms) khỏi `PlaybackUiState` để không recompose toàn app; dùng `PlaybackUiState.toPositionState()` khi cần giá trị mặc định cho preview/test.

## Hiệu năng (120Hz) & Responsive
- Mở khoá tần số quét tối đa trong `MainActivity.requestHighestRefreshRate()`.
- Cuộn 60/120fps với 10.000 bài; `LazyColumn` có `key`; đọc offset cuộn/kéo/pager trực tiếp trong pha `.layout`, `.drawBehind` hoặc `.graphicsLayer` (0 recompose theo khung hình).
- Ảnh bìa tải đúng kích thước bằng `AsyncImage` + `albumCoverCacheKey()`; mở app lần 2 hiện thư viện dưới 1 giây từ Room.
- Responsive đa kích thước: luôn tính kích thước ảnh bìa từ cả `maxWidth` lẫn `maxHeight` (`computeNowPlayingLayoutMetrics`), không ép cứng `fillMaxWidth().aspectRatio(1f)` gây cắt nút ở màn ngắn; giới hạn chiều rộng đọc tối đa `760.dp` trên tablet / màn rộng và chỉ dùng header 1 dòng ngang khi màn hình vừa rộng vừa thấp (`>= 600dp` × `< 500dp`).
