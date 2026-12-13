---
name: release-apk
description: Use after any app code change to bump the version, build the APK and put it in dist/ for the user to test.
---
# Release APK
1. Tăng `versionCode` thêm 1 và `versionName` (0.<milestone>.<patch>) trong `app/build.gradle.kts`.
2. `.\gradlew testDebugUnitTest lintDebug assembleDebug`. Có lỗi thì dừng, không phát hành.
3. Chép APK thành `dist/nichee-v<versionName>-debug.apk`. Giữ 5 bản gần nhất, `dist/` nằm trong `.gitignore`.
4. Nếu `adb devices` thấy máy: `adb install -r <apk>`, mở app, xem `adb logcat` có crash không.
5. Ghi CHANGELOG. Báo user đường dẫn APK và checklist test. Khi tạo GitHub Release, đặt tiêu đề ngắn gọn đúng dạng `nichee v<versionName>` (ví dụ `nichee v1.4.4`), không kèm chú thích dài phía sau.

Chữ ký: dùng cố định một debug keystore cho mọi máy/agent (tạo ở T-01, cấu hình trong Gradle, lưu `keystore/debug.keystore`) để cài đè không mất dữ liệu. Chỉ commit khi repo private. Không dùng keystore này để phát hành công khai. Không tự gỡ app trên máy user.
