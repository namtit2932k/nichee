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

## Test
- Máy thật là chuẩn cho âm thanh, gapless, chạy nền. Cài qua USB hoặc Wireless debugging: `adb install -r`. Muốn xem màn hình điện thoại trên PC: `scrcpy`.
- Emulator (Android Studio) chỉ để kiểm tra UI và quét thư viện. Chép nhạc mẫu: `adb push <thu_muc> /sdcard/Music/`. Không dùng để đánh giá chất lượng âm.
- File mẫu cho test tự động phải tự sinh (vd ffmpeg tạo sóng sine 16/44.1 và 24/96). Không commit nhạc có bản quyền.
- Máy Xiaomi/HyperOS và một số hãng hay tắt app chạy nền: khi test phát nền, đặt pin "Không hạn chế".

## Lịch sử
- `CHANGELOG.md`: người dùng thấy gì thay đổi, theo version.
- `docs/DECISIONS.md`: quyết định kỹ thuật.
- `docs/HANDOFF.md`: ghi đè trạng thái hiện tại, giữ dưới 60 dòng.
