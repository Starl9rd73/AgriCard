# AgriCard Android — Kotlin native

Giao diện Android được viết bằng **Kotlin + native Android Views**, gọi REST bằng HttpURLConnection ở executor riêng. Không WebView, không load trang React. AGP 9.2.1 có [built-in Kotlin](https://developer.android.com/build/migrate-to-built-in-kotlin); không thêm kotlin-android plugin trùng lặp.

- MainActivity.kt: đăng nhập, trang chủ, khu vực được cấp, gửi hồ sơ/ảnh/PIN, trạng thái duyệt/bổ sung/từ chối, danh sách thẻ, đổi mật khẩu app, đổi URL máy chủ và đăng xuất.
- ApiClient.kt: JSON API, header Bearer, timeout, lỗi HTTP; token chỉ trong RAM. Server URL là giá trị duy nhất lưu trong preferences.
- Portrait.kt: document picker → decode có giới hạn → crop 160×200 → JPEG <=12.288 byte. Giữ Unicode ở DB, backend chuyển không dấu khi ghi thẻ.
- NativeUi.kt: native controls, màu xanh đồng nhất hệ thống, ScrollView và label accessibility.

## Build

Mở thư mục `android` trong Android Studio, cài Android SDK 37, build app. Hoặc:

```powershell
cd D:\AgriCard\android
$env:JAVA_HOME='D:\SmartCard\tools\jdk-25.0.5+8'
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat :app:assembleDebug
```

Gradle daemon toolchain 21 được wrapper tự tải nếu cần. APK tại `app/build/outputs/apk/debug/app-debug.apk`. Backend/Docker phải chạy, Android không chứa database hay simulator. Máy chỉ build app cần JDK/Android SDK, không bắt buộc SDK thẻ.

## Kiểm thử giao diện thật

NativeFlowTest dùng UIAutomator trên emulator: sai/đúng login, server config, chọn ảnh qua Android document picker, ngày sinh, Unicode họ tên, PIN mismatch, gửi hồ sơ, yêu cầu bổ sung và gửi lại, admin cấp thẻ qua API thật, xem thẻ/ảnh, đổi mật khẩu và login lại, lỗi kết nối. Các bước admin dùng API để điều khiển trạng thái; thao tác nhân viên chạy trên native UI.

Test mặc định backend Docker cổng 8181, card đã cấu hình, SQL demo có admin và group 1. Chỉ rõ emulator để không chạy nhầm điện thoại cá nhân:

```powershell
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest
$adb="$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb -s emulator-5580 reverse tcp:8181 tcp:8181
& $adb -s emulator-5580 install -r .\app\build\outputs\apk\debug\app-debug.apk
& $adb -s emulator-5580 install -r .\app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk
& $adb -s emulator-5580 shell am instrument -w -r -e class vn.agricard.mobile.NativeFlowTest vn.agricard.mobile.test/androidx.test.runner.AndroidJUnitRunner
```

Phải thấy `OK (1 test)` mới tính là pass. Không coi exit code adb 0 là đủ: instrumentation có thể báo fail bên trong stdout. Test tạo user kt_… và ảnh test; không xóa user/database. API 37 cần ACCESS_LOCAL_NETWORK. Screenshot test nằm trong Android external files của app.
