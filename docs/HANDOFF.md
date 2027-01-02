# Handoff (ghi đè mỗi session)
- Cập nhật: 2027-01-02, coder (hoàn tất **`M16 / T-56`** ở bản nội bộ **`v1.11.0`** (`versionCode = 54`, `3.42 MB`, `3,588,128 bytes`, SHA-256 `9d515f47a2f283bf30c2bd591d5e45d36066442c59cf8bda44d0430ee4e403cc`): nâng cấp Room `v8 → v9` (`MIGRATION_8_9`, xuất schema `9.json`, `D-17`) — hoàn tất **`S-03`** phân biệt `stableKey` giữa bộ nhớ trong (`""`) và thẻ nhớ SD gắn ngoài (`vol:<id>://`), cô lập `.cue` theo volume và giữ nguyên 100% khóa bộ nhớ trong hiện có; bổ sung bảng **`favorite_tracks`**, `FavoriteDao`, `FavoritesRepository` (dùng `Mutex`) và tích hợp trường `"favorites"` tương thích ngược hoàn toàn vào `BackupPayloadCodec` / `BackupRestoreRepository`; `ktlintCheck` + `200/200` unit test + `lintDebug`/`lintVitalRelease` xanh, cài đè xác minh nâng cấp trực tiếp Room `v8 → v9` trên thiết bị thật API 37 với khởi động nguội `145 ms` và `0` crash)
- Trạng thái hiện tại:
  - **`M0`–`M15`** đã hoàn tất 100% (`v1.10.1` trên GitHub Releases).
  - **`M16` (`T-56`–`T-58`):** `T-56` **DONE**; tiếp theo là `T-57`, `T-58`, rồi `M17` (`T-59`–`T-61`) và `M18` (`T-62`–`T-63`, phát hành **`v2.0.0`**).
- Việc tiếp theo:
  - **`M16 / T-57`**: triển khai `Play Next` / `Add to Queue` (cho bài hát, album, thư mục, playlist) và giao diện **`Favorites` ❤️** trên `NowPlayingScreen`, mục duyệt `Favorites` trong Thư viện và Android Auto.
- APK mới nhất trong `dist/`: `dist/nichee-v1.11.0-release.apk` (`versionCode = 54`, `versionName = "1.11.0"`, `3.42 MB`). *(Bản phát hành công khai mới nhất trên GitHub Releases vẫn là `v1.10.1`.)*
