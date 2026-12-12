---
trigger: glob
globs: "**/*.kt"
---
# Kotlin / Compose convention
- Theo Kotlin official style. Một file một type/màn hình chính; trên 300 dòng thì tách.
- Tên: `XxxScreen`, `XxxViewModel`, `XxxRepository`, `XxxUiState`. Không `Utils`, `Helper`, `Manager` chung chung.
- UI: state đi xuống, event đi lên. ViewModel phát `StateFlow<XxxUiState>` bất biến. Composable không chứa logic nghiệp vụ.
- `val` mặc định. Không `!!`. Không `GlobalScope`. I/O chạy trên `Dispatchers.IO`, dispatcher được inject để test.
- Lỗi: không `catch` rồi im lặng. File hỏng thì bỏ qua bài đó, ghi log, app không crash.
- Không hardcode chuỗi hiển thị, màu, kích thước lặp lại: dùng resources / theme.
- Comment giải thích "vì sao", không lặp lại code.
- Logic trong `domain/` bắt buộc có unit test.
- Không tạo interface chỉ có một implementation, trừ khi cần fake trong test.
