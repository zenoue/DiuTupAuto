# DiuTup Auto

Hiển thị YouTube giao diện máy tính bảng (m.youtube.com, UA tablet Android) lên màn hình Android Auto.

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
2. Cài qua adb, đặt installer là Google Play để Android Auto nhận app:

   ```
   adb install -i com.android.vending app/build/outputs/apk/debug/app-debug.apk
   ```
3. Kết nối xe → mở "DiuTup Auto".

## Giới hạn

- Bàn phím trên xe có thể bị khoá khi xe chạy; dùng ô tìm kiếm trên điện thoại.
- Chạm vào ô tìm kiếm *bên trong* trang YouTube không gõ được (virtual display không có bàn phím) — dùng nút Tìm.
- Cần host Android Auto hỗ trợ Car API level 5+ (để nhận sự kiện chạm).
- Bố cục do m.youtube.com quyết định theo độ rộng màn (CSS px = px / mật độ điểm ảnh của màn xe).
