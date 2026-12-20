# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`M15 / T-50`** — tối ưu Data & Pipeline `H-01`–`H-03` theo số đo với 2 commit sạch riêng biệt cho `H-01` và `H-02`/`H-03`, cập nhật bảng benchmark Trước/Sau 3.500 & 20.000 bài vào `docs/PERF_BASELINE.md`; `188/188` unit test pass, `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh cài đè bản release trên thiết bị thật)
- Trạng thái hiện tại:
  - **M0–M14 (`T-01`–`T-47`) đã hoàn tất 100%** ở `v1.9.1`.
  - **Đang triển khai M15 (`T-48`–`T-55`):** `T-48` DONE, `T-49` DONE, **`T-50` DONE** (kết quả 20.000 bài: `autoAlbumOpen` `8.44 → 1.49 ms` `-82.3%`, `autoSearch` `18.64 → 7.73 ms` `-58.5%`, `searchBuildIndex` `18.93 → 12.79 ms` `-32.4%`, `H-01` giảm về `0` lần tính lại thư viện khi ghi lịch sử ngoài tab History, scan Room giảm từ ~20 lần phát lại về `1`, snapshot hàng đợi giới hạn `500` bài).
- Việc tiếp theo:
  - **`T-51` (Pin, Khởi động & Bộ nhớ UI — `H-04`, `H-05`, `H-07`, `H-08`; bỏ qua `H-06`):** bọc `repeatOnLifecycle(STARTED)` cho `WaveformSeekBar`, `MiniPlayerProgressBar`, `LiveListeningTimeColumn`, `SleepTimerSheet` (chặn 14.400 lần đánh thức/giờ khi tắt màn hình), cô lập `rememberSleepTimerSummary` khỏi top-level Settings, sửa `PlaybackService` hẹn giờ ngủ đợi thẳng `untilFade`, sửa giải mã `900×900 px` ở `PlaylistRow`/`BrowserHeader`, cache `Brush`/giới hạn cache cuộn `BrowserScreen`, thêm `reportFullyDrawn()`.
  - Sau đó tuần tự: `T-52` → `T-53` (hỏi duyệt plugin `ktlint` & `ci.yml` ⚠️) → `T-54` → `T-55` (đo lại Trước/Sau & phát hành `v1.10.0`).
- APK mới nhất trên GitHub Release: `dist/nichee-v1.9.1-release.apk` (`versionCode = 51`, `versionName = "1.9.1"`, `3.39 MB`).
