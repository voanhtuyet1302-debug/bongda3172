# Dự án Android TV Box: Xoilac TV Box (Android 7.0+)

Mã nguồn ứng dụng Android TV Box (Kotlin) được thiết kế tối ưu cho điều khiển từ xa (D-Pad Remote) và tương thích từ **Android 7.0 (API 24)** trở lên.

## Điểm nổi bật kỹ thuật dành riêng cho Android TV Box
1. **Giao diện chuẩn theo mẫu**:
   - Thanh bộ lọc trên cùng: `Tất cả`, `Đang Live`, `Hôm Nay`, `Ngày Mai` tự động đếm số trận.
   - Lưới 2 cột thẻ trận đấu nền tối, viền sáng xanh lá (`#00E676`) kèm hiệu ứng phóng nhẹ khi di chuyển bằng Remote TV.
   - Đầy đủ thông tin: Giải đấu, nhãn `ĐANG TRỰC TIẾP`, Giờ - Ngày, Tên & Logo 2 đội, Tỷ số, tên BLV và nút `XEM NGAY`.
2. **Tích hợp sẵn DNS-over-HTTPS Cloudflare (`1.1.1.1`)**:
   - Tự động vượt chặn tên miền từ các nhà mạng tại Việt Nam mà không cần cài thêm app VPN trên TV Box.
   - Có nút **⚙ Đổi tên miền** ngay trên màn hình chính để đổi nhanh bằng điều khiển khi web đổi đuôi tên miền mới.
3. **Cơ chế lấy dữ liệu kép (Jsoup + Headless WebView DOM)**:
   - Tự động đọc cả trang HTML tĩnh lẫn trang SPA render bằng JavaScript / bảo vệ bởi Cloudflare.
   - Tương thích chứng chỉ SSL cũ trên các đầu Android Box chạy Android 7.0 / 7.1.
4. **Trình phát thông minh (Bắt luồng `.m3u8` -> Media3 ExoPlayer)**:
   - Khi bấm `XEM NGAY`, app tự động dò luồng gốc `.m3u8` và phát bằng ExoPlayer tăng tốc phần cứng, loại bỏ quảng cáo popup. Nếu luồng nhúng iframe mã hóa, tự động chuyển sang trình phát Web toàn màn hình.

---

## Cách xuất ra file cài đặt `.apk`

### Cách 1: Xuất file `.apk` tự động trên GitHub (Không cần cài Android Studio, máy yếu làm trong 3 phút)
Trong dự án đã tích hợp sẵn kịch bản tự động `.github/workflows/build-apk.yml`:
1. Giải nén file `.zip` này ra một thư mục.
2. Đăng nhập GitHub.com, tạo một Repository mới (có thể để Private).
3. Tải toàn bộ các file và thư mục đã giải nén lên Repository đó (nhớ bao gồm cả thư mục ẩn `.github`).
4. Bấm vào tab **Actions** trên GitHub -> chọn workflow **Build Android TV Box APK** -> chờ khoảng 2–3 phút để hệ thống biên dịch xong.
5. Kéo xuống mục **Artifacts**, bấm tải **`XoilacTVBox-Android7Plus-APK`** về, giải nén lấy file `app-debug.apk` chép vào USB hoặc gửi qua ứng dụng *Send Files to TV* để cài lên Android Box.

### Cách 2: Biên dịch bằng Android Studio trên máy tính
1. Mở **Android Studio** (khuyên dùng bản Iguana / Jellyfish / Koala trở lên với JDK 17).
2. Chọn **Open** -> trỏ tới thư mục giải nén `XoilacTVBox`.
3. Chờ Gradle tải thư viện xong -> vào menu **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
4. File `.apk` xuất ra nằm tại: `app/build/outputs/apk/debug/app-debug.apk`.

---

## Tùy chỉnh CSS Selector nếu trang web thay đổi cấu trúc HTML
- Đối với DOM render bằng JavaScript: Mở file `app/src/main/assets/xoilac_scraper.js` để thêm hoặc chỉnh sửa selector CSS.
- Đối với HTML tĩnh: Mở file `app/src/main/java/com/tvbox/xoilaclive/scraper/XoilacScraper.kt` tại danh sách `cardSelectors`.
