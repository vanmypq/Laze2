---
name: laze-ghi-chu-android
description: Mẫu app Android (Java, không thư viện ngoài) dùng AccessibilityService + TYPE_ACCESSIBILITY_OVERLAY để vẽ lớp phủ trên mọi ứng dụng: chấm laze giữ-để-hiện, bút/dạ quang/tẩy, build APK bằng GitHub Actions.
---
- Lớp phủ toàn màn hình thêm bằng WindowManager (TYPE_ACCESSIBILITY_OVERLAY, không cần quyền "hiển thị trên ứng dụng khác").
- Chế độ PASS = FLAG_NOT_TOUCHABLE; chế độ vẽ/laze bỏ cờ này.
- Laze: giữ >350ms hiện chấm; chạm/vuốt nhanh được phát lại bằng dispatchGesture (tạm NOT_TOUCHABLE ~40ms trước khi gửi).
- Android 10 (minSdk 29), build: gradle assembleDebug trên GitHub Actions (xem .github/workflows/build.yml).
- Giới hạn: không thể đọc tọa độ chạm của ứng dụng khác mà không chặn chạm → phải qua chế độ Laze.
- Thanh công cụ tự thu thành bong bóng mờ và bám cạnh hông gần nhất sau khi chọn công cụ (ValueAnimator trên LayoutParams.x, FLAG_LAYOUT_NO_LIMITS).
- Xoay màn hình: onConfigurationChanged → đặt lại bong bóng theo cạnh trái/phải đã nhớ (dockRight) và tỉ lệ vị trí dọc; kích thước màn hình lấy bằng getRealMetrics.
