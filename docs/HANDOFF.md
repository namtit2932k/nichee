# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-12, coder (M5 T-13/T-14/T-15 phần mềm & kiểm chứng Xiaomi 17T Pro — phát hành `v0.5.0`)
- Trạng thái: hoàn tất toàn bộ phần mềm v1 (**M0 → M5**), đã build, pass 100% unit tests + `lintDebug` (0 lỗi `NewApi` cho API 24–37) + dựng preview Tablet `1024×768` + cài chạy sạch trên **Xiaomi 17T Pro** (mở lạnh **680 ms**, 0 crash).
- Version APK mới nhất: `dist/nichee-v0.5.0-debug.apk` (`versionCode = 6`, `versionName = "0.5.0"`, đã cài sẵn trên Xiaomi 17T Pro, KHÔNG xin quyền `INTERNET`)
- Kết quả spike T-13 trên Xiaomi 17T Pro (`dumpsys media.audio_policy`):
  - AIDL HAL có cổng `8. "hifi_playback"` (động format/kênh/tần số lấy mẫu cho `USB Device Out` & `USB Headset Out`), nhưng khai báo `mixerBehaviors: 0` (không có `MIXER_BEHAVIOR_BIT_PERFECT`).
  - Đã nâng cấp T-14 (`UsbMixerFormatSelector` + unit test + `PlaybackService` tự tái tạo `ExoPlayer` chuyển giữa float PCM và integer PCM khi USB DAC thương lượng được `MIXER_BEHAVIOR_BIT_PERFECT` PCM nguyên, đồng thời fallback sang `HIFI_NATIVE_RATE` trên HAL `mixerBehaviors: 0` và báo trung thực trên màn Đường ra âm thanh).
- Kết quả đã kiểm chứng trên Xiaomi 17T Pro (`PB99W8HID69PNJB6`, Android 17 / API 37):
  - Thư viện 3.537 bài (Modern 312, Classic 481, Prog 804, Game OST 1448), mở lạnh Room 680 ms, BCNR `2022/2023/2025` đúng thứ tự, `AudioFlinger` xác nhận FLAC 16/44.1 và 24/192 kHz xuất `AUDIO_FORMAT_PCM_FLOAT` (`0x5`) đúng tần số vào HAL 32-bit, giao diện dọc/ngang/tablet đẹp, 0 crash khi bật/tắt công tắc Bit-perfect.
- Những hạng mục còn lại hoàn toàn phụ thuộc phần cứng / quyền quản trị ngoài:
  1. Cắm **USB DAC**, **tai nghe dây**, **Bluetooth** thực tế (dùng Wireless debugging nếu muốn agent đọc `dumpsys media.audio_flinger` lúc đang cắm DAC cho nghiệm thu cuối T-13/T-14/T-15).
  2. Nghe thử thực tế 15 phút tắt màn hình trên HyperOS (đặt pin "Không hạn chế") cho T-11.
  3. Boot emulator API 24 / 29 / 34 / 37 (PC hiện có `VirtualizationFirmwareEnabled = True` nhưng `HypervisorPresent = False` — cần user bật Windows Hypervisor Platform / cài AEHD có quyền admin + khởi động lại).
