# DiuTup Auto

Danh sách video YouTube trên màn hình Android Auto, giao diện giống YouTube: lưới ảnh bìa,
tên video, kênh, lượt xem, thời lượng.

## Trên màn xe

- **Trang chủ**: video thịnh hành (Việt Nam).
- **Khám phá**: Âm nhạc, Bolero, Tin tức, Podcast, Truyện audio, Hài hước, Thể thao, Trò chơi.
- **Đã xem**: 50 video gần nhất.
- **Tìm kiếm**: biểu tượng kính lúp (giọng nói, hoặc bàn phím khi xe đỗ); "Ok Google, phát … trên DiuTup Auto".
- Chọn video → phát **âm thanh** qua loa xe, tự chuyển sang video kế tiếp trong danh sách.
  Màn xe hiện ảnh bìa + nút điều khiển (Android Auto không cho app media phát hình).

Trên điện thoại: ô "Tìm & phát" để tìm rồi phát ngay.

## Kỹ thuật

- `PlaybackService`: `MediaLibraryService` (media3) cung cấp cây duyệt cho Android Auto.
- `YouTubeRepo`: NewPipeExtractor (không cần API key) — thịnh hành, tìm kiếm, lấy luồng âm thanh.
- URI `yt:<videoId>` được đổi sang link luồng thật lúc phát (`ResolvingDataSource`), nên hàng đợi dài không tốn thời gian.
- `ThumbProvider`: ảnh bìa qua `content://` (Android Auto chỉ nạp ảnh dạng này).

## Build & cài

```
./gradlew assembleRelease
adb install -r -i com.android.vending app/build/outputs/apk/release/app-release.apk
```

Test chạy với YouTube thật: `./gradlew :app:testDebugUnitTest -Plive=true`.
