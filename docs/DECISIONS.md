# Quyết định
Mẫu: ngày · quyết định · lý do. Không xoá dòng cũ; thay đổi thì thêm dòng mới.

- 2026-12-12 · Kotlin + Compose native · chỉ cần Android, cần kiểm soát đường audio
- 2026-12-12 · Media3 ExoPlayer, decoder FLAC của hệ thống · không tự build extension libFLAC khi chưa gặp lỗi
- 2026-12-12 · Một module, chia package theo tính năng · dự án một người, tránh phức tạp sớm
- 2026-12-12 · Duyệt theo đường dẫn thư mục, không theo tag album · đúng cách user tổ chức nhạc
- 2026-12-12 · Tên app nichee, package com.namnh.nichee · user chọn tên
- 2026-12-12 · minSdk 24 · user muốn hỗ trợ nhiều máy nhất; thư viện AndroidX mới yêu cầu từ 24
- 2026-12-12 · Bit-perfect USB vào v1 (M5), qua API hệ thống · user nghe bằng DAC
- 2026-12-12 · ReplayGain qua volume · đường float bỏ qua AudioProcessor
- 2026-12-12 · Giữ decoder FLAC của hệ thống + `setEnableFloatOutput(true)` · kiểm chứng thực tế trên Xiaomi 17T Pro (Android 17) xác nhận FLAC 24-bit/192 kHz xuất `AUDIO_FORMAT_PCM_FLOAT` (0x5) @ 192000 Hz vào HAL 32-bit, không bị hạ 16-bit
- 2026-12-12 · Tìm kiếm bỏ dấu tiếng Việt/Unicode và ghép tên album cha cho thư mục phần con dạng `(One)`/`(Two)` · phát hiện từ thư viện thật 3.537 bài trên Xiaomi 17T Pro
- 2026-12-12 · Spike T-13 USB Audio HAL trên Xiaomi 17T Pro (Android 17, AIDL HAL) · cổng `hifi_playback` hỗ trợ động format/kênh/sample rate cho USB Device/Headset Out nhưng khai báo `mixerBehaviors: 0` (không có `MIXER_BEHAVIOR_BIT_PERFECT`); giữ hỗ trợ cả hai chế độ trong T-14 (`MIXER_BEHAVIOR_BIT_PERFECT` + tự tắt `enableFloatOutput` khi khớp PCM nguyên trên máy/HAL hỗ trợ, và fallback `HIFI_NATIVE_RATE` khớp tần số lấy mẫu trên HAL `mixerBehaviors: 0`, hiển thị trung thực trạng thái thực tế trên màn Đường ra âm thanh)
- 2026-12-12 · Xác minh FLAC API 24 qua tài liệu Media3 · `FlacExtractor` dùng `MediaCodec` (software decoder có từ API 16, bắt buộc từ API 27); tiếp tục không thêm native `libFLAC`/`ffmpeg` cho tới khi gặp máy API 24–26 thực tế báo lỗi giải mã
- 2026-12-12 · Nghiệm thu T-13 & T-14 thực tế với USB DAC `EPZ TP35 Pro` + tai nghe `Truthear Pure` trên Xiaomi 17T Pro (Wi-Fi ADB) · `getSupportedMixerAttributes()` trả về 36 bản ghi gốc (18 cấu hình duy nhất: `PCM 16/24/32-bit` × `44.1 / 48 / 88.2 / 96 / 176.4 / 192 kHz`, toàn bộ `MIXER_BEHAVIOR_DEFAULT` đúng như `mixerBehaviors: 0` của HAL Xiaomi). Khi bật công tắc trong nichee `v0.5.1`, `setPreferredMixerAttributes(HIFI_NATIVE_RATE)` mở luồng USB HAL riêng khớp chính xác cả tần số lẫn độ sâu bit (`AudioOut_6BD`: `44100 Hz / PCM 16-bit`, `AudioOut_6CD`: `96000 Hz / PCM 24-bit`, `AudioOut_6AD`: `192000 Hz / PCM 24-bit`) — không bị resample về 48 kHz; chốt giữ giải pháp `setPreferredMixerAttributes` hệ thống, chưa cần tự viết driver USB ở v1
- 2026-12-12 · Nới quyền `INTERNET` chỉ cho Lyrics M8 (user đã duyệt) · dùng chuỗi ưu tiên Local `.lrc`/tag FLAC → cache Room → LRCLIB (miễn phí, không API key) + tuỳ chọn NetEase YRC (word-level cho J-pop/OST), có công tắc bật/tắt trong Menu; không dùng Musixmatch free (cắt 30%) hay scrape Genius (vi phạm ToS), không thêm thư viện mạng nặng (dùng `HttpURLConnection` chuẩn)
- 2026-12-12 · Nâng schema Room DB `v1 → v2` (user đã duyệt) · thêm cột `genre` vào bảng `tracks` (cho M7 chế độ duyệt Thể loại) và bảng `lyrics` cache offline (cho M8), có migration không mất dữ liệu
- 2026-12-12 · Hiển thị tiêu đề album trong chế độ Gộp album · giữ nguyên sắp xếp theo tên thư mục (tiền tố năm cho đúng thứ tự thời gian), nhưng hiển thị tên album từ tag `ALBUM` (fallback cắt tiền tố năm khỏi tên thư mục nếu thiếu tag)
- 2026-12-12 · Kế hoạch phát hành công khai GitHub (`https://github.com/namtit2932k/nichee`) · hoàn thành M6 → M7 → M8 rồi tạo Adaptive Icon, Banner, README đẹp và phát hành Release APK `v1.0.0` (M9)
- 2026-12-13 · Nâng schema Room DB `v2 → v3` cho ghi đè hiển thị nội bộ (Hướng A, user đã duyệt) · thêm 2 bảng `folder_aliases` (đổi tên hiển thị thư mục) và `track_overrides` (chỉnh sửa tiêu đề, nghệ sĩ, album, năm, thể loại, số thứ tự bài hát/album) để giữ tuyệt đối luật chỉ-đọc không bao giờ sửa hay đổi tên file FLAC gốc trên máy, có migration không mất dữ liệu và cho phép khôi phục về tag gốc bất cứ lúc nào
