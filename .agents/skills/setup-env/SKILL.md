---
name: setup-env
description: Use on a new machine or when a build tool is missing. Installs JDK, Android Studio, Android SDK, Android CLI, adb, git and scrcpy on Windows.
---
# Cài môi trường (Windows)
Nguyên tắc: kiểm tra trước, chỉ cài cái còn thiếu, chạy lại nhiều lần không hỏng gì. Chỉ tải từ winget hoặc trang chính thức. Báo trước danh sách sẽ cài và dung lượng ước tính.

1. Kiểm tra: `git --version`, `java -version`, `adb version`, `android -V`, ổ đĩa trống (nên trên 20 GB).
2. Cài phần thiếu:
   - `winget install --id Git.Git -e`
   - `winget install --id Google.AndroidStudio -e`
   - `winget install --id Genymobile.scrcpy -e`
   - Android CLI: theo https://developer.android.com/tools/agents/android-cli/download (đọc trang trước, không đoán lệnh), rồi `android update` và `android init`.
3. JDK: dùng JDK đi kèm Android Studio (`...\Android Studio\jbr`), đặt `JAVA_HOME`. Chỉ cài JDK riêng nếu Gradle đòi bản khác.
4. SDK: `android sdk list --all` để lấy đúng tên package, rồi cài platform-tools, platform 37, build-tools mới nhất, emulator, system image. Đặt `ANDROID_HOME` (mặc định `%LOCALAPPDATA%\Android\Sdk`), thêm `platform-tools` vào PATH.
5. Emulator: tạo AVD API 24 và 37. Nếu `android emulator` không chạy trên Windows, dùng Device Manager của Android Studio.
6. Kiểm tra lại toàn bộ, ghi phiên bản đã cài vào HANDOFF.

## Việc chỉ user làm được (dừng lại và hướng dẫn từng bước)
- Bấm đồng ý UAC và giấy phép Android SDK (không tự chấp nhận thay user).
- Trên Xiaomi: bật Tuỳ chọn nhà phát triển, "Gỡ lỗi USB", "Cài đặt qua USB"; cắm cáp và chọn cho phép máy tính.
- Khi đang cắm DAC vào cổng USB-C: dùng Gỡ lỗi không dây (`adb pair`, `adb connect`).
- Cho app nichee: pin "Không hạn chế", cho phép tự khởi chạy nếu bị tắt nền.
