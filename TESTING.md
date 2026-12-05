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

## Bổ sung ảnh AI, UTF-8 và triển khai từ Git

- Tạo 8 chân dung AI riêng; PNG gốc và JPEG 160×200 được đưa vào Git. JPEG 6.446–7.381 byte, dưới giới hạn 12.288 byte của applet. Prompt tại demo/PROMPTS.md.
- Trên dữ liệu hiện hữu: cập nhật ảnh của 4 thẻ ACTIVE và so sánh toàn bộ byte đọc qua APDU. 4 thẻ QA đã REVOKED được bỏ qua, không tự mở khóa. test-results/existing-card-photos.json.
- Sửa chuỗi mất dấu trong frontend/index.html rồi build lại JAR. Kiểm tra thực tế document.title và nội dung trang admin/employee/kiosk, ảnh chứng cứ 10/11; test-results/vietnamese-report.json.
- Clone Git vào D:\AgriCard-CloneCheck, dùng Setup.ps1 tạo DB/khóa/EEPROM mới, nhập cả 2 SQL, build CAP/bridge/FE/BE và cấp 8 thẻ demo. Cả 8 ảnh đọc từ Java Card khớp byte với file bàn giao. test-results/demo-card-photos.json.
- Trên clone chạy lại 23 nhóm kiểm tra, full UI workflow và kiểm tra tiếng Việt: đều PASS. SQL demo từ chối nhập đè DB đã có user. Tool Oracle/JDK/Maven và PostgreSQL binary được tái sử dụng từ máy này; chưa kiểm thử toàn bộ tải phụ thuộc trên một máy Windows trắng.
- Khởi động lại clone rồi Seed-Demo kiểm tra lại cả 8 ảnh: đều PASS. Khóa AES và mật khẩu DB mới khác bản nguồn. Tổng hợp tại test-results/clone-setup-report.json.
