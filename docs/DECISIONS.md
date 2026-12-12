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
