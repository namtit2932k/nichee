# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-20, coder (hoàn tất **`M15 / T-51`** — tối ưu pin tắt màn hình `H-05`/`H-08`, bộ nhớ ảnh bìa & cache UI `H-04`, và `ReportDrawnWhen` đo TTFD `H-07` với 2 commit sạch riêng biệt; `188/188` unit test pass, `lintDebug` & `lintVitalRelease` 0 lỗi, xác minh bản release trên thiết bị thật API 37 đo **TTFD `119–143 ms`**, `0` crash)
- Trạng thái hiện tại:
  - **M0–M14 (`T-01`–`T-47`) đã hoàn tất 100%** ở `v1.9.1`.
  - **Đang triển khai M15 (`T-48`–`T-55`):** `T-48` DONE, `T-49` DONE, `T-50` DONE, **`T-51` DONE** (`H-06` bác bỏ theo báo cáo compiler, Baseline Profile xác nhận không cần sau khi đo TTFD trung vị `122 ms`).
- Việc tiếp theo:
  - **`T-52` (Dọn mã chết, Tái sử dụng, Design Tokens & Accessibility — `A-01`–`A-04`):** xóa ~350–420 dòng mã chết & 9 cặp chuỗi EN/VI thừa đã chứng minh ở `T-48`; chốt `A-01` (đồng bộ ảnh hàng media `66 dp` + icon dự phòng `26 dp` + bỏ `Box` thừa ở `FolderRow`, kèm UI test khóa kích thước), tạo `NicheeDimens` tinh gọn (~10–15 token cốt lõi), gộp `ActionMenuRow`/`ActionDialogRow`/`ClearListeningHistoryDialog`/`formatDb`/helper đọc stream; thêm `contentDescription` nút mở rộng thư mục & nâng vùng chạm tối thiểu `48 dp`.
  - Sau đó tuần tự: `T-53` (hỏi duyệt plugin `ktlint` & `ci.yml` ⚠️) → `T-54` → `T-55` (đo lại Trước/Sau & phát hành `v1.10.0`).
- APK mới nhất trên GitHub Release: `dist/nichee-v1.9.1-release.apk` (`versionCode = 51`, `versionName = "1.9.1"`, `3.39 MB`).
