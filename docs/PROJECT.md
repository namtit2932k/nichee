# Yêu cầu sản phẩm

## Người dùng
Một người (chủ dự án), nghe nhạc local, chủ yếu `.flac`. Thư viện vài nghìn bài. Cấu trúc trên điện thoại giống `D:\Music` trên PC.

```
Music/
  Classic/  Game OST/  J-pop & Anime OST/  Modern/  Others/  Prog/  SilvaGunner/
    Modern/
      Black Country, New Road/
        2022 - Ants from up There/   *.flac   (10 bài, 58:51)
        2023 - Live at Bush Hall/    *.flac   (9 bài, 47:01)
        2025 - Forever Howlong/      *.flac   (11 bài, 52:15)
```
Số liệu tham chiếu (từ video của user): Modern 312 bài, Game OST 1447, Prog 804, Classic 481.
Thiết kế và kiểm thử cho ít nhất 10.000 bài.

## Thiết bị và cách nghe
- Máy chính: Xiaomi 17T Pro, Android 17 (HyperOS).
- Chạy được trên nhiều máy nhất: minSdk 24 (Android 7.0), điện thoại và tablet, mọi ABI. Layout co giãn theo màn hình, hỗ trợ edge-to-edge và xoay ngang.
- Ba cách nghe, đều phải test: USB DAC + tai nghe dây; tai nghe dây (không DAC rời); tai nghe không dây (Bluetooth).
- Tính năng mới hơn minSdk phải kiểm tra API level, máy cũ thì ẩn hoặc fallback, không crash.

## Tính năng quan trọng nhất: gộp album trong thư mục
Bấm `Modern` thấy NGAY toàn bộ album bên trong, không phải bấm qua thư mục nghệ sĩ.

Quy tắc (phải có unit test cho từng dòng):
1. "Album" = mọi thư mục con (ở mọi độ sâu) chứa trực tiếp file nhạc.
2. Nghệ sĩ = thư mục cấp 1 bên dưới thư mục đang mở. Sort theo nghệ sĩ, không phân biệt hoa thường, natural sort.
3. Cùng nghệ sĩ: sort theo tên thư mục album (tiền tố năm cho đúng thứ tự thời gian); tiêu đề hiển thị ưu tiên tag `ALBUM` sạch (thiếu tag thì cắt tiền tố năm khỏi tên thư mục).
4. Album nằm ngay dưới thư mục đang mở (không có cấp nghệ sĩ): lấy tag `albumartist`, rồi `artist`, rồi tên thư mục.
5. Thư mục `CD1`, `CD 2`, `Disc 1`, `Disk2`: gộp vào thư mục cha thành một album.
6. File lẻ nằm trực tiếp trong thư mục nghệ sĩ (khi còn thư mục album khác): một mục "Bài lẻ" đứng cuối nhóm nghệ sĩ đó.
7. Trong album: sort theo disc, track number; thiếu tag thì theo tên file.
8. Nút ↑ từ màn album quay về danh sách gộp, giữ nguyên vị trí cuộn.

Mỗi dòng album: ảnh bìa, tên album, tên nghệ sĩ, số bài | tổng thời lượng.
Chế độ: màn gốc `Music/` hiện dạng cây (7 thư mục); các thư mục con mặc định "Gộp album". Menu ⋮ đổi sang "Cây thư mục", nhớ theo từng thư mục.

## Giao diện (kiểu Poweramp, asset tự làm)
Theo video tham chiếu:
- Nền tối tông nâu ấm; màu nhấn kem/hồng nhạt; sau này có thể lấy màu từ ảnh bìa.
- Header ảnh bìa lớn, trên đó là các "chip" bo tròn: nút ↑ + tên thư mục cha, tên thư mục, số bài | thời lượng.
- Hàng nút: shuffle, play, tìm kiếm, Chọn, ⋮. Header thu gọn khi cuộn.
- Danh sách: ảnh vuông bo góc bên trái, 3 dòng chữ. Dòng bài hát: tên, nghệ sĩ - album, thời lượng | định dạng.
- Mini player nổi: ảnh, tên bài, play/pause, thanh tua.
- Thanh dưới 4 nút: Thư viện, Equalizer, Tìm kiếm, Menu.
- Màn Now Playing: ảnh bìa lớn, vuốt trái/phải đổi bài, seek bar, dòng thông tin kỹ thuật `FLAC · 24 bit · 96 kHz · kbps`.
Chuỗi hiển thị bằng tiếng Việt, đặt trong `strings.xml`.

## Phạm vi v1
Quét thư viện, duyệt thư mục + gộp album, phát FLAC gapless, điều khiển ở notification/lockscreen/tai nghe, queue, shuffle/repeat, tìm kiếm, nhớ bài và vị trí cuối, ReplayGain, màn thông tin đường ra âm thanh, bit-perfect USB DAC (máy nào hỗ trợ).
Để sau: equalizer, driver USB riêng (bit-perfect trên máy không hỗ trợ), waveform seek bar, playlist, theme tuỳ chỉnh.
Không làm: streaming, tài khoản, quảng cáo, sửa tag.
Định dạng khác (mp3, m4a, ogg, wav, opus) phát được là đủ, không tối ưu riêng.

## Chưa chốt (hỏi user khi đụng tới, không tự đoán)
- Model USB DAC và tai nghe Bluetooth đang dùng
- Có album dạng 1 file FLAC + `.cue` không
- Cấu trúc bên trong Classic / Game OST có khác Modern không
- Ảnh bìa nhúng trong file hay là `cover.jpg` trong thư mục
