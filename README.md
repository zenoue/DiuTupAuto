# DiuTup Auto

Hiển thị giao diện YouTube (m.youtube.com) lên màn hình Android Auto.

## Cách hoạt động

Android Auto không cho app thường vẽ giao diện tuỳ ý. App này khai báo category **NAVIGATION**
của Car App Library để được host cấp một `Surface` toàn màn hình, rồi:

```
Surface của xe -> VirtualDisplay -> Presentation -> WebView (m.youtube.com)
```

Cử chỉ trên màn xe (`onClick`, `onScroll`, `onFling`, `onScale`) được chuyển thành
`MotionEvent` gửi vào WebView. Thanh nút: Quay lại · Trang chủ · Tìm kiếm · Tải lại.
Trên điện thoại có ô tìm kiếm để hành khách gõ rồi đẩy lên xe.

## Cài đặt

1. Build: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
   (hoặc tải artifact từ tab Actions trên GitHub).
2. Cài APK lên điện thoại.
3. Android Auto → Cài đặt → chạm 10 lần vào "Phiên bản" → menu ⋮ → Cài đặt nhà phát triển →
   bật **Nguồn không xác định**.
4. Kết nối xe (hoặc Desktop Head Unit) → mở "DiuTup Auto".

## Giới hạn

- Chỉ sideload, Google Play sẽ không duyệt (app giả làm app dẫn đường).
- Bàn phím trên xe có thể bị khoá khi xe chạy; dùng ô tìm kiếm trên điện thoại.
- Chạm vào ô tìm kiếm *bên trong* trang YouTube không gõ được (virtual display không có bàn phím) — dùng nút Tìm.
- Cần host Android Auto hỗ trợ Car API level 5+ (để nhận sự kiện chạm).
- Chỉ xem khi xe đỗ hoặc cho hành khách.
