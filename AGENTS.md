# nichee: app Android nghe nhạc local, ưu tiên FLAC

Bạn là một trong nhiều agent/session làm dự án này. Bạn KHÔNG nhớ gì từ session trước: mọi context nằm trong repo.

## Đọc trước khi làm (theo thứ tự)
1. `docs/HANDOFF.md`: đang ở đâu, việc tiếp theo
2. `docs/ROADMAP.md`: task và tiêu chí nghiệm thu
3. `docs/PROJECT.md`: yêu cầu sản phẩm (khi task đụng UI/hành vi)
4. `docs/ARCHITECTURE.md`: stack, thư mục, audio (khi task đụng code)
5. `docs/DECISIONS.md`: đã chốt gì, vì sao

Quy trình: `docs/WORKFLOW.md`. Code convention: `.agents/rules/kotlin.md`.

## Luật cứng
- Một session = một task trong ROADMAP. Không tiện tay làm thêm, không refactor ngoài phạm vi.
- Đổi stack, kiến trúc, schema DB hoặc thêm dependency: hỏi user trước, được duyệt thì ghi `DECISIONS.md`.
- Không bao giờ ghi, đổi tên, di chuyển, xoá file nhạc của user. App chỉ đọc.
- Chỉ dùng quyền `INTERNET` cho tính năng tải lời bài hát (Lyrics M8, có công tắc bật/tắt trong Menu, cache offline vào Room). Không thêm tracking, quảng cáo, streaming hay tải ảnh từ mạng.
- Không nói "đã xong / đã chạy được" nếu chưa chạy lệnh kiểm tra. Chưa test trên máy thật thì ghi rõ "CHƯA TEST TRÊN MÁY".
- Test fail: sửa code, không sửa/xoá test cho qua. Nếu test sai, giải thích trước khi sửa.
- Không dùng logo, icon, ảnh, tên hay nhãn hiệu của ứng dụng nghe nhạc bên thứ ba.
- Trả lời user bằng tiếng Việt. Tên biến, comment, commit bằng tiếng Anh.

## Plugin
- **ponytail** (dùng mức `lite`): giải pháp đơn giản nhất chạy đúng. Ưu tiên thư viện chuẩn / AndroidX. Khi mâu thuẫn, `ARCHITECTURE.md` và convention thắng ponytail. Không được cắt: xử lý lỗi, test, accessibility.
- **agent-desktop**: chỉ để thao tác ứng dụng trên PC (vd Android Studio). Kiểm tra app Android thì dùng `adb` và Compose UI test.

## Môi trường
Máy mới hoặc thiếu công cụ: chạy skill `setup-env` trước, tự cài những gì cài được, không bắt user tự mò.

## Lệnh (Windows)
- Test: `.\gradlew testDebugUnitTest`
- Lint: `.\gradlew lintDebug`
- Build APK: `.\gradlew assembleDebug`
- Cài lên máy: `adb install -r <apk>`

## Trước khi kết thúc session (bắt buộc)
Cập nhật `HANDOFF.md`, `ROADMAP.md`, `CHANGELOG.md`; có thay đổi app thì chạy skill `release-apk`.
