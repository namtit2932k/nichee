# Handoff (ghi đè mỗi session)
- Cập nhật: 2026-12-12, coder (hoàn tất kiểm chứng thật T-13 & T-14 với USB DAC `EPZ TP35 Pro` + `Truthear Pure` qua Wi-Fi ADB — phát hành `v0.5.1`)
- Trạng thái: hoàn tất toàn bộ tính năng v1 (**M0 → M5**), pass 100% unit tests (`7` bộ test), `lintDebug` (0 lỗi `NewApi` API 24–37), preview Tablet `1024×768`, và kiểm chứng trực tiếp trên **Xiaomi 17T Pro (Android 17 / API 37) + EPZ TP35 Pro + Truthear Pure**.
- Version APK mới nhất: `dist/nichee-v0.5.1-debug.apk` (`versionCode = 7`, `versionName = "0.5.1"`, đã cài sẵn trên Xiaomi 17T Pro qua Wi-Fi ADB, KHÔNG xin quyền `INTERNET`).
- Kết quả thực đo `EPZ TP35 Pro` trên Xiaomi 17T Pro (`dumpsys media.audio_flinger` + `AudioOutputInspector`):
  - `getSupportedMixerAttributes` trả về 18 cấu hình duy nhất: `PCM 16/24/32-bit` × `44.1 / 48 / 88.2 / 96 / 176.4 / 192 kHz` (toàn bộ `MIXER_BEHAVIOR_DEFAULT`, HAL Xiaomi không lộ `MIXER_BEHAVIOR_BIT_PERFECT`).
  - Khi bật công tắc `Bit-perfect USB DAC (Android 14+)` trên `v0.5.1`, `nichee` gọi `setPreferredMixerAttributes(HIFI_NATIVE_RATE)` và tự mở lại `AudioTrack` ngay lập tức, tạo luồng USB HAL riêng khớp **đúng tần số gốc và độ sâu bit** (không resample về 48 kHz):
    - FLAC `16-bit / 44.1 kHz` (*AC/DC – Hells Bells*): `AudioOut_6BD` → **`44100 Hz` / `AUDIO_FORMAT_PCM_16_BIT`**.
    - FLAC `24-bit / 96 kHz` (*Bon Jovi – You Give Love a Bad Name*): `AudioOut_6CD` → **`96000 Hz` / `AUDIO_FORMAT_PCM_24_BIT_PACKED`**.
    - FLAC `24-bit / 192 kHz` (*Eagles – Hotel California*): `AudioOut_6AD` → **`192000 Hz` / `AUDIO_FORMAT_PCM_24_BIT_PACKED`**.
  - ReplayGain tự khoá khi bật công tắc; danh sách định dạng mixer USB đã gom gọn 18 dòng không trùng lặp; 0 crash.
- Hạng mục còn lại phụ thuộc thao tác người dùng / phần cứng ngoài (T-03/T-11/T-15):
  1. Người dùng nghe thực tế 15 phút tắt màn hình trên HyperOS (đặt pin app "Không hạn chế") + kiểm tra điều khiển lockscreen & rút/cắm lại tai nghe/DAC.
  2. Thử kết nối tai nghe **Bluetooth** (xác nhận màn Đường ra báo Bluetooth + không lag/lệch).
  3. Boot emulator API 24/29/34 nếu muốn chạy trực tiếp (PC hiện tắt Hypervisor/WHPX — cần bật Windows Hypervisor Platform hoặc cài AEHD bằng quyền admin + khởi động lại).
