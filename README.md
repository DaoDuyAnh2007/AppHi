# HiFami Auto Harvest (Android APK)

Ứng dụng Android độc lập (**không cần máy tính, không cần root**) hỗ trợ tự động tìm **icon/nút thu hoạch** trên màn hình bằng **nhận diện hình ảnh** và tự động chạm vào qua **AccessibilityService** (Android 11+).

## Tính năng chính
- **Nhận diện hình ảnh thuần Kotlin (không cần OpenCV nặng):** Nhẹ, nhanh, phân biệt màu sắc RGB tốt và hỗ trợ tìm **nhiều nút thu hoạch cùng lúc** trên một màn hình.
- **Tự cắt ảnh mẫu ngay trong app:** Chụp màn hình HiFami -> chọn ảnh -> kéo khung cắt đúng icon thu hoạch (có thể lưu nhiều mẫu: thu hoạch vàng, thu hoạch cây, nút "Thu hoạch tất cả"...).
- **Nút nổi điều khiển (`TYPE_ACCESSIBILITY_OVERLAY`):** Kéo thả tự do trên màn hình game, bấm `▶ Chạy` / `⏸ Dừng`, hiện số lần đã bấm — không cần cấp thêm quyền "Hiển thị trên ứng dụng khác".
- **Không cần hỏi quyền quay màn hình mỗi lần:** Sử dụng `AccessibilityService.takeScreenshot()` của Android 11+ (API 30+).
- **Chống bấm lặp & điều chỉnh linh hoạt:** Chỉnh độ giống tối thiểu (%), chu kỳ quét (giây), thời gian nghỉ giữa 2 lần bấm cùng tọa độ (giây), cộng độ lệch ngẫu nhiên nhỏ khi chạm.

---

## Cách xuất file `.apk`

Máy tính hiện tại mới có Java 8 JRE (chưa cài JDK 17 / Android SDK / Android Studio), nên có 2 cách để lấy file cài đặt `.apk`:

### Cách 1: Tự động build bằng GitHub Actions (Không cần cài gì nặng)
1. Tạo 1 repository mới trên GitHub.
2. Đưa toàn bộ thư mục `HiFamiAutoHarvest` lên GitHub.
3. Vào tab **Actions** -> chọn workflow **Build Android APK** -> chờ ~2 phút build xong -> tải file **`HiFamiAutoHarvest-debug-apk`** (`app-debug.apk`).

### Cách 2: Build bằng Android Studio
1. Mở **Android Studio** -> chọn **Open** -> chọn thư mục `HiFamiAutoHarvest`.
2. Đợi Gradle đồng bộ xong.
3. Vào menu **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
4. File APK nằm tại: `app/build/outputs/apk/debug/app-debug.apk`.

---

## Cách dùng trên điện thoại (Android 11+)
1. Cài file `app-debug.apk` vào điện thoại.
2. Mở **HiFami** và **chụp màn hình** lúc có icon/nút cần thu hoạch.
3. Mở **HiFami Auto Harvest**:
   - Bấm **Bật Trợ năng** -> tìm **HiFami Auto Harvest** -> gạt bật. *(Trên Android 13/14, nếu bị chặn "Cài đặt bị hạn chế", vào Cài đặt > Ứng dụng > HiFami Auto Harvest > menu 3 chấm góc phải > Cho phép cài đặt bị hạn chế.)*
   - Bấm **+ Thêm ảnh mẫu từ thư viện** -> chọn ảnh chụp màn hình HiFami -> **kéo khung** quanh đúng icon thu hoạch -> đặt tên -> bấm **Lưu mẫu**.
   - Bấm **Hiện nút nổi**.
4. Chuyển sang app **HiFami** và bấm **`▶ Chạy`** trên thanh nút nổi.

## Lưu ý nhỏ để nhận diện chuẩn hơn
- Khi cắt ảnh mẫu, nên cắt **vừa khít icon** (ít dính nền xung quanh).
- Nếu app bấm nhầm, tăng **Độ giống tối thiểu** lên `85% - 92%`.
- Nếu app bỏ sót icon hơi mờ/có hiệu ứng sáng, giảm **Độ giống tối thiểu** xuống `75% - 80%`.
- Nên giữ nguyên độ sáng/chế độ hiển thị (không bật bộ lọc ánh sáng xanh quá đậm làm lệch màu RGB).
