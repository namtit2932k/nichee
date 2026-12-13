# Quy trình làm việc

## Vai trò
- **Planner** (Claude, qua chat với user): viết yêu cầu, chia task, sửa PROJECT / ARCHITECTURE / ROADMAP. Không đọc được repo: user gửi HANDOFF, CHANGELOG, ảnh chụp/video lỗi.
- **Coder** (Gemini 4 Neon trong Antigravity): làm từng task, test, build APK, cập nhật tài liệu.
- **User**: duyệt kế hoạch, test trên điện thoại, báo lỗi.

## Vòng đời một session
1. Đọc tài liệu theo AGENTS.md. `git status` phải sạch; không sạch thì hỏi user.
2. Lấy task `TODO` đầu tiên (hoặc task user chỉ định), đánh dấu `DOING`.
3. Trình kế hoạch ngắn: file sẽ sửa, cách kiểm tra. Chờ user duyệt nếu task chạm kiến trúc hoặc trên 5 file.
4. Nhánh `feat/T-xx-ten-ngan`. Code + test.
5. `testDebugUnitTest`, `lintDebug`, `assembleDebug` đều pass.
6. Chạy skill `release-apk`.
7. Cập nhật HANDOFF, ROADMAP (`REVIEW`), CHANGELOG. Commit `feat|fix|refactor|docs: ... (T-xx)`.
8. Báo user: đã làm gì, đường dẫn APK, các bước cần test trên máy.
9. User xác nhận OK thì mới `DONE` và merge vào `main`.

## Nhiều agent song song
Mỗi agent một git worktree và một task. Không hai task cùng sửa một package. HANDOFF và CHANGELOG được gộp khi merge, không ghi đè phần của người khác.

## Bug
Ghi vào ROADMAP mục Bugs: bước tái hiện, mong đợi, thực tế. Sửa nguyên nhân gốc, thêm test tái hiện nếu được. Sửa 2 lần không xong: dừng, ghi những gì đã thử vào HANDOFF.

## Test & Quy tắc duyệt trước khi phát hành
- **Preview trên máy ảo PC trước (bắt buộc với thay đổi UI/animation):** build nhanh `assembleDebug`, cài và kiểm tra trên AVD `nichee_api37` để user duyệt trước khi bump version, build bản Release APK, cài lên máy thật hoặc đẩy lên GitHub.
- **Máy thật chạy bản Release APK ký sẵn:** khi user đã duyệt, build `assembleRelease` (R8 minify cho độ mượt 120Hz tối đa) và cài đè bằng `adb install -r dist/nichee-v<ver>-release.apk` (không tự gỡ app để giữ nguyên Room DB và Cài đặt).
- **Quyền riêng tư & bản quyền (bắt buộc):** không ghi tên model điện thoại, DAC rời, tai nghe cá nhân, serial ADB hay ảnh chụp lộ thanh trạng thái/thiết bị cá nhân vào bất kỳ file công khai nào trong repo (`README*`, `CHANGELOG.md`, `docs/`, code, test). Không dùng tên sản phẩm nghe nhạc bên thứ ba trong tên hàm, comment hay tài liệu. Trang `README` khách hàng viết ngắn gọn, tự nhiên, không dùng dấu `—`.
- Máy thật là chuẩn cho âm thanh, gapless, chạy nền. Cài qua USB hoặc Wireless debugging: `adb install -r`. Muốn xem màn hình điện thoại trên PC: `scrcpy`.
- Emulator (Android Studio) để kiểm tra UI, animation và quét thư viện. Chép nhạc mẫu: `adb push <thu_muc> /sdcard/Music/`. Không dùng để đánh giá chất lượng âm.
- File mẫu cho test tự động phải tự sinh (vd ffmpeg tạo sóng sine 16/44.1 và 24/96). Không commit nhạc có bản quyền.
- Một số máy hay tắt app chạy nền mạnh tay: khi test phát nền, đặt pin "Không hạn chế".

## Lịch sử
- `CHANGELOG.md`: người dùng thấy gì thay đổi, theo version.
- `docs/DECISIONS.md`: quyết định kỹ thuật.
- `docs/HANDOFF.md`: ghi đè trạng thái hiện tại, giữ dưới 60 dòng.
