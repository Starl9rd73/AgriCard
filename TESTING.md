# Kết quả kiểm thử — 05/12/2026

Bản chạy chính: `D:\AgriCard`. Kết quả bên dưới đã được thực thi; dữ liệu demo và tài khoản qa_/ui_ do kiểm thử tạo vẫn được giữ lại.

| Phạm vi | Kết quả | Bằng chứng |
|---|---|---|
| Backend unit | 7 test, 0 lỗi, 0 bỏ qua | test-results/backend-unit.txt |
| API, quyền, PIN và UI | 23 nhóm kiểm tra PASS | test-results/report.json |
| Toàn bộ quy trình qua UI | Tạo NV → hồ sơ/ảnh/PIN → admin cấp thẻ thật trong Simulator → kiosk điều khiển | test-results/workflow-report.json |
| Phiên không thao tác | Cảnh báo 120s, logout 135s, server từ chối token cũ | test-results/idle-report.json |
| Khởi động lại và tưới tự động | Dữ liệu thẻ/DB còn, quyền còn, AUTO_START/AUTO_END, server tự hết phiên | test-results/runtime-report.json |
| Android API 37 | APK cài và chạy, quyền mạng nội bộ, WebView kết nối, đăng nhập và xem thẻ | test-results/android-report.json |
| Chuyển thư mục | Backup PostgreSQL → restore mới → dùng JDK/Simulator đi kèm → đăng nhập, PIN, đọc ảnh/hồ sơ APDU và lịch sử | test-results/transfer-report.json |
| DB | Mật khẩu BCrypt, PIN dạng phong bì mã hóa, 3 area, migration v2 | test-results/database-check.txt |

Ảnh giao diện tại `test-results/01-…09-….png`. Java Card CAP đã qua converter và verifier. Thử sai PIN gồm khóa sau 3 lần, kể cả khi đổi PIN; khóa tài khoản/thẻ làm mất hiệu lực phiên; quyền được kiểm tra tại backend. Thử thiết bị offline phải báo thất bại, hẹn giờ phải dừng bơm, thay quyền áp dụng vào phiên đang dùng.

Giới hạn: cảm biến/thiết bị hoàn toàn mô phỏng; APK dùng WebView; không thử thẻ/đầu đọc thật. Chuyển máy mới chỉ được khôi phục sang thư mục khác trên cùng máy Windows. Bảo mật production thuộc phase sau như thống nhất; bản hiện tại có BCrypt, AES-GCM, kiểm tra quyền và giới hạn PIN nhưng dùng HTTP nội bộ và khóa SCP03 demo.
