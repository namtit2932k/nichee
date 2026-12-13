# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-13, coder (phát hành **`v1.4.2`** — kiểm thử E2E toàn bộ chức năng edit thư mục/album/bài hát trên **Xiaomi 17T Pro** và sửa 2 lỗi thực tế phát hiện trong lúc test)
- Trạng thái: pass 100% unit tests, `lintDebug` & `lintVitalRelease` 0 lỗi, toàn bộ 5 kịch bản E2E (đổi tên folder + reset, ẩn/hiện folder + giữ nguyên `super_recorder`, sửa album + reset, sửa bài hát + lưu qua cold restart + tìm kiếm + reset, xác minh file gốc nguyên vẹn 100%) đều pass trên **Xiaomi 17T Pro**.
- APK mới nhất:
  - Release ký riêng (phát hành trên GitHub): `dist/nichee-v1.4.2-release.apk` (`versionCode = 16`, `versionName = "1.4.2"`).
  - Debug (đã cài trên Xiaomi 17T Pro): `dist/nichee-v1.4.2-debug.apk`.
- 2 lỗi thực tế đã phát hiện & sửa ở `v1.4.2`:
  - `FolderAlbumGrouper.kt` + `BrowserViewModel.kt`: hiển thị tên/nghệ sĩ/năm mới ngay trên card album của nhóm `Loose tracks` (như `Others`) và album lồng thư mục khi user chỉnh sửa thông tin album.
  - `BrowserEditDialogs.kt`: thêm `imePadding()` + `heightIn(max = 260.dp)` cho cột nhập liệu trong `EditTrackDialog` & `EditAlbumDialog` để bàn phím Gboard không che mất nút `Save` / `Reset`.
