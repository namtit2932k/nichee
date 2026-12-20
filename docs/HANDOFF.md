# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`M15 / T-55`** và phát hành **`v1.10.0`** (`versionCode = 52`, `3.41 MB`, `3,571,752 bytes`, SHA-256 `d6da1c19f7876f664f0affe39e28cbb614f49764a292593b1b71ca644b960197`): đo lại toàn bộ bảng Trước/Sau trên thiết bị thật API 37 @ 120 Hz vào `docs/PERF_BASELINE.md` — RAM đỉnh cuộn giảm `-92.6 MB` (`-34.3%`), RAM `All tracks` giảm `-60.1 MB` (`-23.5%`, Graphics `-35.6%`), `Albums` ấm & `All tracks` `0.00%` janky, TTFD = TTID `134.5 ms`; `194/194` unit test + `8/8` Compose UI Test trên emulator headless + `ktlintCheck` + `lintDebug`/`lintVitalRelease` xanh 100%, `0` crash trên thiết bị thật)
- Trạng thái hiện tại:
  - **M0–M15 (`T-01`–`T-55`) đã hoàn tất 100%** ở **`v1.10.0`**.
  - Toàn bộ hạng mục bảo mật (`S-01`, `S-02`, `S-04`), hiệu năng (`H-01`–`H-05`, `H-07`, `H-08`), dọn mã chết & tái sử dụng (`A-01`–`A-04`), chuẩn hóa `ktlint` + CI gate (`D-16`), tách `PlaybackService` theo trách nhiệm (`T-54`) và xác minh đa kích thước (`8/8` Compose UI Test) đã hoàn tất và phát hành công khai.
- Việc tiếp theo:
  - Chờ định hướng milestone tiếp theo hoặc yêu cầu mới từ user (tham khảo các mục tùy chọn trong Backlog của `docs/ROADMAP.md`).
- APK mới nhất trên GitHub Release: `dist/nichee-v1.10.0-release.apk` (`versionCode = 52`, `versionName = "1.10.0"`, `3.41 MB`).
