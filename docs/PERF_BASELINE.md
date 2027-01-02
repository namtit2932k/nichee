# Hiệu năng chuẩn & Báo cáo Audit toàn dự án (`M15 / T-48 → T-55`)

- **Mốc đối chiếu Trước (Baseline):** `v1.9.1` (`versionCode = 51`, commit `ffeb967`), Room `v8`.
- **Mốc đối chiếu Sau (Release cuối M15):** `v1.10.0` (`versionCode = 52`), Room `v8`, `194/194` unit test + `8/8` Compose UI Test + `ktlintCheck` + `lintDebug` (`0` `UnusedResources`) + `lintVitalRelease` xanh.
- **Môi trường đo thiết bị thật:** Thiết bị thật **Android API 37**, màn hình **120 Hz** (ngân sách khung `8.33 ms`), bản phát hành release (`isMinifyEnabled = true`, `isShrinkResources = true`, không debuggable), thư viện thật **3.550 tệp âm thanh**.
- **Môi trường micro-benchmark tổng hợp:** JVM thuần Kotlin (`PerformanceBaselineBenchmarkTest`, 2 lần warmup + trung vị 5 lần đo) với bộ dữ liệu tổng hợp **3.500 bài** và **20.000 bài** (`500` bản ghi lịch sử nghe, `500` mục `.m3u`).

---

## 1. Bảng chỉ số thiết bị thật (Release, API 37 @ 120 Hz, 3.550 bài)

| Chỉ số | Trước (`v1.9.1`) | Sau (`v1.10.0 / T-55`) | Ngưỡng mục tiêu & Đánh giá |
|---|---:|---:|---|
| Khởi động nguội (`am start -W`, trung vị 10 lần) | **`124.5 ms`** (`min 117`, `max 160`, `WaitTime 127 ms`) | **`134.5 ms`** (`min 120`, `max 201`, `WaitTime 137 ms`) · **TTFD `134.5 ms`** (`= TTID`) | **Ngang nhau trong sai số đo** (cả hai đạt tốt `< 200 ms`); `ReportDrawnWhen` xác nhận vẽ đủ thư viện ngay khung đầu tiên → không cần Baseline Profile. |
| Khởi động ấm (`BACK` → `am start -W`, trung vị 10 lần) | **`42.5 ms`** (`min 38`, `max 49`) | **`45.0 ms`** (`min 37`, `max 48`) | Đạt chuẩn (≤ 60 ms). |
| Cuộn `Folders` 20s (`gfxinfo`, 120 Hz) | **`0.05%` janky** (`1 / 1.820`), legacy `0.66%`; p50 `5 ms`, p90 `7 ms`, p95 `7 ms`, p99 `8 ms`, GPU p99 `5 ms` | **`0.10%` janky** (`1 / 1.040`), legacy `0.77%`; p50 `5 ms`, p90 `7 ms`, p95 `7 ms`, p99 `9 ms`, GPU p99 **`4 ms`** | Vượt chuẩn (≤ 2% janky), `0` Missed Vsync, `0` Slow bitmap uploads. |
| Cuộn `Albums` lần 1 (cache nguội, 20s, 120 Hz) | **`0.04%` janky** (`2 / 4.446`), legacy `0.99%`; p50 `6 ms`, p90 `7 ms`, p95 `8 ms`, p99 `10 ms`, GPU p99 `5 ms` | **`0.02%` janky** (`1 / 4.230`), legacy `1.61%`; p50 `6 ms`, p90 `8 ms`, p95 `8 ms`, p99 `10 ms`, GPU p99 **`4 ms`** | Giảm janky xuống `0.02%`, `0` Missed Vsync, `0` Slow bitmap uploads. |
| Cuộn `Albums` lần 2 (cache ấm, 20s, 120 Hz) | **`0.03%` janky** (`1 / 3.928`), legacy `1.32%`; p50 `6 ms`, p90 `8 ms`, p95 `8 ms`, p99 `11 ms`, GPU p99 `6 ms` | **`0.00%` janky** (`0 / 3.886`), legacy **`0.57%`**; p50 **`5 ms`**, p90 **`7 ms`**, p95 `8 ms`, p99 **`9 ms`**, GPU p99 **`4 ms`** | **0 khung trễ** trên 3.886 khung, legacy giảm hơn một nửa, GPU p99 giảm `6 → 4 ms`. |
| Cuộn `All tracks` (3.550 bài, 120 Hz) | **`0.00%` janky** (`0 / 1.886`), legacy `1.27%`; p50 `5 ms`, p90 `7 ms`, p95 `8 ms`, p99 `9 ms`, GPU p99 `4 ms` | **`0.00%` janky** (`0 / 4.252`), legacy **`0.99%`**; p50 `6 ms`, p90 `7 ms`, p95 `8 ms`, p99 `9 ms`, GPU p99 `4 ms` | **0 khung trễ** trên 4.252 khung ở 120 Hz, `0` Missed Vsync. |
| Bộ nhớ sau khởi động (`meminfo` Total PSS) | **`121.2 MB`** (Java `25.1`, Native `20.2`, Graphics `44.0`) | **`120.1 MB`** (Java `30.7`, Native `21.6`, Graphics **`36.3`**) | Graphics RAM sau khởi động giảm **`-17.5%`** (hạ backdrop về `512 px`). |
| Bộ nhớ sau cuộn Folders + Albums (đỉnh lần 1 → ổn định lần 2) | **`269.9 MB` → `219.3 MB`** (Java `49.5`, Native `38.0`, Graphics `94.2`) | **`177.3 MB` → `166.8 MB`** (Java **`35.2`**, Native **`28.7`**, Graphics **`64.4`**) | **1 lượt đo:** giảm đỉnh `-92.6 MB` (`-34.3%`) và ổn định `-52.5 MB` (`-23.9%`), Graphics `-31.6%` *(cần lặp nhiều phiên nếu muốn chốt trung vị độc lập thời điểm GC)*. |
| Bộ nhớ sau cuộn `All tracks` (3.550 bài) | **`255.7 MB`** (Graphics `138.8 MB`) | **`195.6 MB`** (Java `38.5`, Native `29.3`, Graphics **`89.4 MB`**) | **1 lượt đo:** giảm `-60.1 MB` (`-23.5%`), Graphics RAM `-49.4 MB` (`-35.6%`). |
| Kích thước APK release | **`3.39 MB`** (`3.557.744 bytes`) | **`3.41 MB`** (`3.571.752 bytes`) | Chỉ tăng **`+14.0 KB` (`+0.39%`)**, thấp hơn nhiều ngưỡng `5%` sau toàn bộ audit bảo mật, giao dịch Room và tách service. |

---

## 2. Báo cáo ổn định Compose Compiler (`compileReleaseKotlin`, chỉ đọc qua init script)

- **Chế độ biên dịch:** Strong Skipping Mode & Pausable Composition bật mặc định (Kotlin 2.x).
- **Tổng số composable:** `544` (`533` restartable, **`0` composable restartable không thể skip** theo `app-composables.csv`).
- **Tham số & Lambda:** `8.963 / 9.197` (`97.46%`) tham số `knownStable`, **`719 / 719` (`100%`)** lambda được memoize.
- **Lớp dữ liệu danh sách:** `Track`, `Album`, `FolderNode`, `PlaylistSummary` đều tự suy luận là **`stable`**.
- **Kết luận cho `H-06`:** **Bác bỏ giả thuyết `H-06` dựa trên số đo** (`0` composable không thể skip, `≤ 0.05%` khung chậm ở 120 Hz). Không cần chèn `@Immutable` hàng loạt gây nhiễu diff.

---

## 3. Micro-benchmark pipeline thuần Kotlin (`PerformanceBaselineBenchmarkTest`)

| Pipeline | 3.500 bài (Trước) | 3.500 bài (Sau `T-50`) | 20.000 bài (Trước) | 20.000 bài (Sau `T-50`) | Ghi chú |
|---|---:|---:|---:|---:|---|
| `FolderAlbumGrouper.groupAlbums` | `5.36 ms` | `4.69 ms` | `9.57 ms` | `10.56 ms` | Đã đẩy `openAlbumForTrack` khỏi Main thread + giảm `resolveSelectedTracks` từ O(K·N) xuống O(N). |
| `FolderAlbumGrouper.buildFolderTree` | `1.83 ms` | `1.62 ms` | `5.86 ms` | **`4.66 ms`** (`-20.5%`) | Đường nhanh không cấp phát trong `PathNormalizer.normalizeRelativePath`. |
| `FolderExclusionHelper.filterTracks` | `0.54 ms` | `0.45 ms` | `1.39 ms` | `1.48 ms` | Đã tối ưu sẵn nhờ cache theo thư mục. |
| `LibrarySearchEngine.buildIndex` | `6.42 ms` | **`3.44 ms`** (`-46.4%`) | `18.93 ms` | **`12.79 ms`** (`-32.4%`) | Đường nhanh pure-ASCII bỏ qua NFD/Regex khi không có dấu. |
| `LibrarySearchEngine.searchIndex` (có cache) | `0.14 ms` | `0.14 ms` | `0.10 ms` | `0.10 ms` | Cực nhanh. |
| `LibrarySearchEngine.search` (nguội — Android Auto) | `3.97 ms` | **`1.95 ms`** (`-50.9%`) | `18.20 ms` | **`8.50 ms`** (`-53.3%`) | Quét trực tiếp thoát sớm ở `MAX_TRACKS` + ASCII fast-path. |
| `ListeningStatsAssembler` (recent + most + summary) | `0.71 ms` | `0.84 ms` | `1.41 ms` | `1.52 ms` | Đã tách hoàn toàn khỏi `contentFlow` ở các tab khác (`0` lần chạy thừa ngoài tab `History`). |
| `AndroidAutoLibraryTree.getChildren(album)` | `1.44 ms` | **`0.34 ms`** (`-76.4%`) | `8.44 ms` | **`1.49 ms`** (`-82.3%`) | Lọc trước theo thư mục album + đường nhanh `PathNormalizer` (**nhanh gấp 5.7×** ở 20k bài). |
| `AndroidAutoLibraryTree.search` | `3.58 ms` | **`2.01 ms`** (`-43.9%`) | `18.64 ms` | **`7.73 ms`** (`-58.5%`) | Nhanh gấp **2.4×** ở 20k bài. |
| `M3uPlaylistParser.matchEntries` (500 mục) | `1.85 ms` | `2.07 ms` | `5.94 ms` | `5.97 ms` | Ổn định. |

*(Lưu ý: thời gian trên JVM PC nhanh hơn khoảng 4×–8× so với CPU di động tầm trung, tức `18 ms` JVM ≈ `70–140 ms` trên điện thoại.)*

---

## 4. Phân loại giả thuyết `H-01`–`H-09` sau đo đạc

| Giả thuyết | Trạng thái | Kết luận & Task xử lý |
|---|---|---|
| **H-01** (`BrowserViewModel` nhóm lại toàn bộ thư viện khi lịch sử/playlist đổi) | **Xác nhận** | `playlistsAndHistoryFlow` ghép thẳng vào `contentFlow` + `openAlbumForTrack`/`resolveSelectedTracks` chạy `groupAlbums` đồng bộ trên Main thread → **Sửa ở `T-50`**. |
| **H-02** (Room phát lại bảng `tracks` & snapshot hàng đợi) | **Xác nhận** | `MediaStoreScanner` ghi `upsertAll` từng lô 1.000 bài ngoài transaction → ~20 lần phát lại toàn bảng (~210k lần chuyển đổi ở 20k bài); `savePlaybackSnapshot` ghi chuỗi không giới hạn (~200 KB khi Shuffle 20k bài) mỗi lần tạm dừng/qua bài → **Sửa ở `T-50`**. |
| **H-03** (Quét thư viện & `.cue`) | **Xác nhận một phần** | Quét tăng dần đã bỏ qua tệp không đổi nhờ `getAllCacheSnapshots`, nhưng xóa `.cue` để lại bài ảo "ma" vĩnh viễn + thiếu transaction nguyên tử → **Sửa ở `T-49` & `T-50`**. |
| **H-04** (Ảnh bìa & cuộn lưới) | **Mục tiêu hẹp** | Cuộn 120 Hz đã cực mượt (`0.00%–0.05%` jank, `0` slow bitmap upload). Chỉ cần sửa 2 điểm rò RAM rõ ràng: `PlaylistRow` truyền `Modifier.size(62.dp)` thay vì `size = 62.dp` làm giải mã `900×900 px` (gấp 12.4× RAM), và `BrowserHeader` giải mã `900×900 px` → **Sửa ở `T-51`/`T-52`**. |
| **H-05** (Vòng lặp UI khi tắt màn hình / nền) | **Xác nhận nghiêm trọng** | `WaveformSeekBar`, `MiniPlayerProgressBar`, `LiveListeningTimeColumn`, `SleepTimerSheet` dùng `LaunchedEffect` trần không bọc `repeatOnLifecycle(STARTED)` → giữ ticker Binder IPC `250 ms` (14.400 lần/giờ) và tick `1s` chạy mãi khi tắt màn hình → **Sửa ở `T-51`**. |
| **H-06** (Compose Stability) | **Bác bỏ** | `0` composable restartable không thể skip, `100%` lambda memoize, `Track`/`Album`/`FolderNode` đều `stable` → **Bỏ qua** (không thêm boilerplate). |
| **H-07** (Khởi động nguội) | **Đã xác nhận rất tốt** | Trung vị TTID `124.5 ms`, đã bổ sung `ReportDrawnWhen` ở `T-51` đo **TTFD `119–143 ms`** (trung vị `122 ms`) → **không cần thêm Baseline Profile** (0 dependency thừa). |
| **H-08** (Service & pin) | **Xác nhận** | Hẹn giờ ngủ đánh thức Main thread mỗi `1s` suốt nhiều giờ (`minOf(untilFade, 1_000L)`) thay vì ngủ thẳng `untilFade`; `PlaybackController` không bao giờ unbind khiến `stopSelf()` sau 10 phút tạm dừng không giải phóng được service → **Sửa ở `T-49` & `T-51`**. |
| **H-09** (Lyrics đồng bộ từng từ) | **Lỗi chức năng cụ thể** | Thanh kéo lời bài hát bị đứng số thời gian khi kéo (`SlimLyricsTimeRow`); parser ELRC nuốt từ đầu tiên trước thẻ `<mm:ss.xx>` đầu; NetEase gặp `"lyric": null` lưu chữ `"null"` vĩnh viễn vào Room → **Sửa ở `T-49`**. |

---

## 5. Tổng hợp `ponytail-audit` toàn dự án (phân nhóm theo Task xử lý)

Sổ nợ `shortcut:`/`ponytail:` hiện tại: **`0` mục (sạch)**.

### Nhóm `Must Fix` → Xử lý trong `T-49` (Bảo mật, Mất dữ liệu & Lỗi chức năng)
1. **`S-01` Receiver widget mở cho mọi app** (`AndroidManifest.xml:57-70`, `NicheeMusicWidgetProvider.kt:62-77, 230-244`): tách 3 action điều khiển phát sang receiver riêng `exported="false"`.
2. **`S-02` `PlaybackService` mở duyệt thư viện & nhận URI tùy ý từ app lạ** (`PlaybackService.kt:107-134, 168-269`): giữ mở điều khiển phát cơ bản cho controller hệ thống/tin cậy, khóa `onGetLibraryRoot`/`onGetChildren`/`onSearch` + `COMMAND_WIDGET_RESUME_LAST` và chỉ cho phép `localConfiguration != null` từ chính app (`controller.uid == Process.myUid()`).
3. **Restore JSON thiếu trường `"app"` vẫn xóa trắng dữ liệu người dùng** (`BackupPayloadCodec.kt:105-108, 407-408`): bắt buộc `app.equals(APP_SIGNATURE, ignoreCase = true)` và dùng `toIntOrNull()` thay cho `toLongOrNull()?.toInt()`.
4. **Restore JSON cắt mất dải tần và preamp AutoEQ hợp lệ** (`BackupPayloadCodec.kt:233, 251`): đồng bộ giới hạn `-20..12 dB` và `10..24.000 Hz`, đồng thời chuẩn hóa đường dẫn `rootFolder`/`excludedFolders`/`folderAliases` (`L177, 181, 293`).
5. **NetEase `"lyric": null` lưu vĩnh viễn chữ `"null"` vào Room và bỏ qua LRC thật** (`LyricsRepository.kt:258-260, 362-367, 392-399`): thêm helper `optNonNullString` dùng `isNull(key)`.
6. **Sidecar `.lrc` trên Android 7–9 (API 24–28) bỏ qua thư mục và có thể lưu nhầm lời của album khác** (`LyricsRepository.kt:483-509`): bỏ qua `track.isCueTrack` và lọc đúng thư mục qua `FileColumns.DATA` ở API < 29.
7. **Parser ELRC nuốt mất từ đầu tiên trước thẻ `<mm:ss.xx>` đầu tiên** (`LyricsParser.kt:188-202, 237-250`).
8. **Thanh kéo trong `LyricsPanel` bị đứng số thời gian khi kéo** (`LyricsPanel.kt:645-674`): truyền `State<Float>` và đưa `smoothPosState` vào key của `remember`.
9. **`CoverArtCarousel` giữ danh sách `pages` cũ sau khi thêm bài vào hàng đợi** (`NowPlayingScreen.kt:695, 725-727, 746-766`): dùng `rememberUpdatedState(pages.size)` và xóa `pendingSwipeTarget` thừa.
10. **Thanh kéo Preamp AutoEQ ép mức `-20..-12 dB` lên `-12 dB` gây nhảy âm lượng đột ngột** (`EqualizerScreen.kt:515-522, 615-641, 953-1056`): truyền `minDb` động vào `HorizontalGainSlider` và dialog nhập số.
11. **Mất cấu hình EQ đã lưu khi khởi động lạnh cùng USB DAC ở chế độ Nguyên bản** (`PlaybackService.kt:385-410`, `EqualizerAudioSink.kt:20-77`): tách cờ `configInitialized` riêng khỏi `version` bypass.
12. **`PlaybackController` không xử lý `onDisconnected` và không unbind service** (`PlaybackController.kt:142-220`): đăng ký `onDisconnected` để tự kết nối lại sạch sẽ và giải phóng hợp lý khi service nghỉ.
13. **Race điều kiện khi ghi lịch sử nghe lần đầu** (`PlayHistoryRepository.kt:64-81`): tuần tự hóa ghi/xóa lịch sử bằng `Mutex`.
14. **Xóa tệp `.cue` để lại bài ảo "ma" kể cả sau khi bấm Rescan** (`MediaStoreScanner.kt:83-90`, `LibraryRepository.kt:161-166`) + không nuốt `CancellationException` (`MediaStoreScanner.kt:156`, `BackupRestoreRepository.kt:33, 48`).
15. **`.m3u` nhận diện đa bảng mã (`S-04`), không biến `+` trong `file://` thành dấu cách và hỗ trợ `File://`** (`M3uPlaylistParser.kt:145-148`, `PlaylistRepository.kt:142-170`).
16. **Widget render chạy song song đè ngược thứ tự khi chuyển bài nhanh & thiếu `try/catch`/`withTimeout`** (`NicheeMusicWidgetProvider.kt:43-50, 65-134, 146-171`).
17. **Android Auto `getItem()` trả `null` cho mọi nút thư mục & fallback khôi phục hàng đợi lấy cả thư mục ẩn** (`AndroidAutoLibraryTree.kt:199-238`, `PlaybackService.kt:914-919`).
18. **Kiểm tra `S-03`:** ghi nhận xem có trùng `stableKey` giữa bộ nhớ trong và thẻ nhớ hay không (nếu cần đổi schema phải dừng hỏi duyệt).

### Nhóm Hiệu năng Data & Pipeline → Xử lý trong `T-50`
- **`H-01` + `BrowserViewModel`:** tách nhánh `historyFlow` & `playlistsFlow` khỏi `computeContentState`, dọn `optimisticSortModes` khi DataStore đã khớp, đẩy `openAlbumForTrack` & `resolveSelectedTracks` khỏi Main thread (kèm kéo logic thuần sang `domain/`).
- **`H-02` / `H-03`:** gom ghi `MediaStoreScanner` + `deleteByIds` trong 1 Room transaction (từ ~20 lần phát lại về **1 lần**); bọc transaction cho `PlaylistRepository` & `saveAlbumMetadata`; giới hạn cửa sổ lưu `queueTrackIds` trong `LibraryPreferences.savePlaybackSnapshot` (500–1.000 bài quanh vị trí hiện tại); lọc trước thư mục ở `AndroidAutoLibraryTree.findAlbumById`, thoát sớm `LibrarySearchEngine.search`, bỏ qua 6 query DB khi duyệt `auto:root`, hủy `catalogJob` cũ trong `PlaybackController.updateTrackCatalog`.

### Nhóm Pin, Khởi động & Bộ nhớ UI → Xử lý trong `T-51`
- **`H-05`:** bọc `repeatOnLifecycle(Lifecycle.State.STARTED)` cho `WaveformSeekBar`, `MiniPlayerProgressBar`, `LiveListeningTimeColumn`, `SleepTimerSheet` (gộp 2 vòng lặp trùng của sleep timer thành 1 helper); cô lập `rememberSleepTimerSummary` ra khỏi top-level `MenuAndAudioOutputScreen`.
- **`H-08`:** sửa `PlaybackService` hẹn giờ ngủ đợi thẳng `untilFade` thay vì đánh thức mỗi `1s`.
- **`H-04`:** sửa `PlaylistRow` truyền `size = 62.dp` (sau `T-52` là `66.dp`) thay vì `Modifier.size(...)` để tránh giải mã `900×900 px`, thêm `decodePx = 512` cho `BrowserHeader`, chuyển `playableIndexByEntryId` vào `remember`, giới hạn kích thước map cache cuộn trong `BrowserScreen`, cache `Brush` trong `HistoryStatsRowCard` và `CustomSleepTimerWheelDialog`.
- **`H-07`:** thêm `reportFullyDrawn()` vào `MainActivity` để đo TTFD thực tế.

### Nhóm Code sạch, Tái sử dụng & Accessibility → Xử lý trong `T-52`–`T-54`
- **Mã chết đã xác nhận (~350–420 dòng + 18 chuỗi EN/VI thừa):** xóa `BrowserNavigationHistory`, `folderViewModes` / `toggleFolderViewMode` / `rescanLibrary` / `canToggleViewMode` / `currentFolderViewMode`, `SettingsViewModel.toggleFolderIncluded` / `clearExcludedFolders` / `setRootFolder` (và param `onSelectRootFolder`), `Track.toEntity()`, `LyricsDao.deleteByStableKey`, 4 trường không đọc ở `AudioOutputInspector`/`PlayerFactory`/`UsbMixerFormatSelector`, gộp `PlaybackStateStore.kt`, gộp 2 file `FlacHeaderParserTest.kt`, xóa 9 khóa chuỗi thừa trong cả `values/strings.xml` & `values-vi/strings.xml`.
- **Tái sử dụng (`A-01`–`A-04`) & Accessibility:** đồng bộ ảnh hàng `66 dp` + icon `26 dp`, bỏ `Box` thừa ở `FolderRow`, tạo `NicheeDimens` tinh gọn (~10–15 token cốt lõi), gộp `ActionMenuRow`/`ActionDialogRow`, `ClearListeningHistoryDialog`, `formatDb`/`formatCompactDb`, tái sử dụng helper đọc stream có giới hạn & `FlacHeaderParser` trong `CueSheetParser`; bổ sung `contentDescription` cho nút mở/đóng thư mục trong Settings và nâng vùng chạm tối thiểu `48 dp` cho các nút tương tác nhỏ (`Queue`, `SavedPresetChip`, `History`, `Settings`).
- **Tách file theo trách nhiệm (`T-54`):** đã tách `PlaybackService` (`1.175 → 764` dòng) thành 3 thành phần độc lập rõ ranh giới (`PlaybackSleepTimerBridge`, `PlaybackHistoryBridge`, `PlaybackLibraryCallback`) kèm 7 unit test coroutine mới (tổng mã tăng do tách lớp + test; giá trị chính là tách trách nhiệm và tăng độ phủ kiểm thử).

---

## 6. Đợt Audit & Tối ưu toàn diện `M19` (`v2.0.0 → v2.1.0`, `T-64 → T-67`)

- **Mốc Trước:** `v2.0.0` (`versionCode = 64`, commit `b129a00`), `222/222` unit test.
- **Mốc Sau:** `v2.1.0` (`versionCode = 65`), **`236/236`** unit test + **`9/9`** Compose UI Test (API 37) + bản release xác minh `0` crash trên emulator **Android 7.0 (`minSdk 24`)** + `ktlintCheck` + `lintDebug` (`0` `UnusedResources`) + `lintVitalRelease` xanh.

### Bảng đối chiếu thiết bị thật (Release, API 37 @ 120 Hz, 3.550 bài)

| Chỉ số | Trước (`v2.0.0`) | Sau (`v2.1.0 / M19`) | Ghi chú |
|---|---:|---:|---|
| Khởi động nguội (`am start -W`, 5 lần) | `122 ms` | **`130 ms`** (ổn định `112–123 ms`, lần 1 sau cài `281 ms` do schema check `v4`) | Ngang chuẩn `< 150 ms`. |
| Cuộn 120 Hz (`gfxinfo`) | `0.00%` janky, p90 `8 ms`, GPU p99 `5 ms` | **`0.00%` janky (`0 / 1.440`)**, legacy `0.14%`, p50 `5 ms`, **p90 `6 ms`**, p99 `8 ms`, **GPU p99 `3 ms`** | p90 giảm `8 → 6 ms`, GPU p99 giảm `5 → 3 ms` (`-40%`). |
| Bộ nhớ sau cuộn (`meminfo` Total PSS, 1 lượt đo) | **`267.5 MB`** (Java `72.5`, Native `43.2`, Graphics `118.5`) | **`178.0 MB`** (Java **`51.5`**, Native **`22.1`**, Graphics **`59.5`**) | Giảm **`-89.5 MB` (`-33.5%`)**, **Graphics `-49.8%`**, **Native `-48.9%`** nhờ nén ảnh bìa FLAC `> 256 KB` trước khi ghi Coil `DiskCache` và khởi tạo lười chỉ mục Tìm kiếm / cây thư mục Settings. |
| Kích thước APK release | `3.50 MB` (`3,667,808 bytes`) | **`3.51 MB`** (`3,685,184 bytes`) | Chỉ `+17.4 KB` (`+0.47%`). |

### Micro-benchmark JVM (`PerformanceBaselineBenchmarkTest`, PC nhàn rỗi, `v2.1.0`)

- **3.500 bài:** `groupAlbums=5.38ms | listFolderTree=1.62ms | filterTracks=0.42ms | searchBuildIndex=3.90ms | searchCached=0.14ms | searchCold=2.36ms | historyStats=0.75ms | autoAlbumOpen=0.35ms | autoSearch=1.95ms | m3uMatch500=2.19ms`
- **20.000 bài:** `groupAlbums=10.78ms | listFolderTree=4.99ms | filterTracks=1.37ms | searchBuildIndex=12.42ms | searchCached=0.10ms | searchCold=8.31ms | historyStats=1.62ms | autoAlbumOpen=1.51ms | autoSearch=8.03ms | m3uMatch500=6.89ms`

### Các tối ưu trọng tâm của `M19`
- **Wave 1 (`T-64`):** Xóa triệt để khựng thanh tiến độ/sóng âm cuối bài (giải phóng deck crossfade bất đồng bộ không chặn Main thread, khóa `trackId` + xóa vị trí đuôi bài cũ ngay ở `STATE_READY` + vùng đệm khởi động `700 ms` + khóa `morphBaseIdx`, không restart `LaunchedEffect` theo `trackId`); chuyển công thức Crossfade trên audio thread sang bảng tra cứu **LUT 257 điểm** (0 `sin`/`cos`/`pow` mỗi mẫu), scale lại tiến độ ramp khi đổi sample rate & nhảy về `1.0` khi tua tay (`flush`); bỏ qua band EQ `0 dB` qua `activeBandMask`; vá lỗ hổng **chèn URI trực tiếp** trong `PlaybackLibraryCallback` + cache tìm kiếm Android Auto 10s; giữ `ShuffleOrder` khi tái tạo USB DAC; không nuốt thao tác bấm lúc đang kết nối lại (`pendingTransportAction`) & tránh race `queueEpoch`.
- **Wave 2 (`T-65`):** Đọc `animateColorAsState` của **Album ambient glow** thuần trong `drawBehind` (**0 recompose** suốt 520 ms ở 120–185 Hz trên cả `NowPlaying` và `Lyrics`); nén ảnh bìa FLAC `> 256 KB` xuống `≤ 1024 px` JPEG 90 trước khi ghi `DiskCache` + nâng ngưỡng `TrackArtwork` lên `1024 px` cho tablet sắc nét + chia sẻ `coverCacheKey` cho `FolderRow` & ưu tiên Coil disk cache cho Widget; loại bỏ sort thừa 3× khi đổi kiểu sắp xếp trong `BrowserViewModel`; tiền tính `AlphabetIndex` ngoài Main thread (Compose chỉ chia cột `O(27)`); đẩy các tác vụ giải quyết danh sách 20k bài ra khỏi Main thread; khởi tạo lười chỉ mục Tìm kiếm & cây thư mục Settings; sửa split-screen dọc, `HorizontalBalanceSlider` stale state, `EqualizerViewModel` suppressed write, `CoverArtCarousel` drag race, `WordSyncedLyricLine` cỡ chữ tablet, hủy job tìm Lyrics trùng, bổ sung TalkBack `semantics` & vùng chạm `44–48 dp`.
- **Wave 3 (`T-66`):** Sửa vòng lặp quét lại vô hạn cho FLAC CUE nhúng & EAC multi-file `.cue` + cache kết quả parse; tự động chuyển đổi khóa `stableKey` thẻ nhớ SD khi nâng cấp từ Room `v8 → v9` trong cùng `@Transaction` (không mất playlist/yêu thích/sửa tag/lyrics/lịch sử); khớp `.m3u` trên thẻ nhớ SD; giới hạn `.lrc` cục bộ `512 KB` + lọc volume + hủy kết nối `HttpURLConnection` khi cancel + khử trùng lặp request đồng thời + bỏ qua `/api/get` khi thiếu nghệ sĩ; xuất JSON Backup dạng nén gọn trong 1 `withTransaction` (giới hạn `32 MB`); `COUNT(*)` cho Diagnostics, đọc 1 lần DataStore, chuẩn hóa `Locale.ROOT` & dọn mã thừa/trùng lặp test.
