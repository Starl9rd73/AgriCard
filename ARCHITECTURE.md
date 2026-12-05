# Kiến trúc và giao thức

## Luồng hệ thống

```text
Android employee / employee web ─┐
Admin web ───────────────────────┼── Spring Boot :8180 ── PostgreSQL :55432
Kiosk web ───────────────────────┘          │
                                          ├── Thiết bị/cảm biến ảo
                                          └── CardGateway → Java worker → Oracle Simulator :9085
```

Chế độ Docker: Nginx/React → backend:8180 → db:5432; chỉ publish WEB_PORT (mặc định 8180). Client JAR Oracle và CAP được mount read-only bằng compose.card.yaml; Java worker Linux kết nối host.docker.internal:19085 tới simulator Windows, EEPROM riêng data/docker-card. Node/npm/Maven/JDK chỉ nằm trong build stages/image, không cần cài trên host cho phần web. App nhân viên hiện là Kotlin native, gọi trực tiếp REST; mã tại android/app/src/main/java/vn/agricard/mobile, không WebView.

Kiosk không thể tự nhận mình là user qua `user_id`: phải có token BE cấp sau khi thẻ chấp nhận PIN và hồ sơ trả về khớp bản phát hành. Token nhân viên không dùng được cho API kiosk/admin. Token kiosk không dùng được cho API admin.

## Quan hệ DB

- `app_users`: username duy nhất, BCrypt, ADMIN/NV, trạng thái, một bộ quyền.
- `areas`: các khu vực trong một farm; không có bảng farm dư thừa.
- `permission_groups` → `permission_entries`: mỗi ô là area + VIEW/PUMP/LIGHT/AUTO.
- `card_requests`: hồ sơ, ảnh, PIN mã hóa, trạng thái duyệt, admin duyệt, ghi chú.
- `cards`: instance AID, mã thẻ, user, request, trạng thái, ảnh, hồ sơ ASCII, PIN mã hóa.
- `devices`: bơm/đèn ảo thuộc area, online/state và cấu hình tự động.
- `sensors` → `sensor_readings`: số đo theo loại và thời điểm.
- `action_logs`: actor, area, thiết bị, thao tác, chi tiết, kết quả và thời gian hoàn tất.

Tối đa một yêu cầu đang mở và một thẻ ACTIVE/LOCKED/PIN_BLOCKED cho mỗi user. Cấp lại yêu cầu thu hồi thẻ trước. Hồ sơ được duyệt không bị biến thành “đã cấp” trước khi đọc lại xác minh thẻ.

## APDU Applet

CLA `80`. Instance AID khác nhau cho từng thẻ. Package AID `F04147524901`; class AID `F0414752490101`.

| INS | Chức năng |
|---|---|
| 10 | Khởi tạo PIN một lần |
| 20 | Verify PIN; OwnerPIN giảm số lần thử khi sai |
| 21 | Đổi PIN: `[oldLength][oldPIN][newPIN]` |
| 30 | Ghi hồ sơ ASCII, offset qua P1/P2 |
| 31 | Ghi JPEG, offset qua P1/P2 |
| 40 | Đọc hồ sơ theo từng phần tối đa 220 byte |
| 41 | Đọc ảnh theo từng phần tối đa 220 byte |
| 50 | Trạng thái: ready, tries, validated, infoLength(2), imageLength(2) |

Hồ sơ tối đa 512 byte; JPEG tối đa 12.288 byte. Ghi/đọc hồ sơ và ảnh cần PIN verified. Bộ nhớ persistent và transaction theo từng chunk. Cấp thẻ là quá trình nhiều bước nên BE quản lý trạng thái PROVISIONING/FAILED; không giả định transaction DB bao trùm cả thẻ.

PIN đi qua stdin của worker, không qua command line. Worker đọc lại ảnh/hồ sơ và đối chiếu toàn bộ sau cấp. Simulator `-i/-o` lưu EEPROM; mỗi worker disconnect/reset sau khi hoàn tất, không giữ OwnerPIN validated giữa các kết nối.

## API chính

- `/api/auth/login`, `/auth/logout`, `/me`, `/me/password`.
- `/api/employee/overview`, `/employee/requests`.
- `/api/admin/users`, `/groups`, `/requests`, `/requests/{id}/review`, `/requests/{id}/issue`, `/cards`, `/cards/{id}/status`, `/cards/{id}/read`, `/areas`, `/logs`.
- `/api/public/areas`, `/public/readings/{area}`: chỉ dữ liệu cảm biến công khai.
- `/api/kiosk/cards`, `/kiosk/login`, `/kiosk/areas`, `/kiosk/readings/{area}`, `/kiosk/logs/{area}`, `/kiosk/devices/{id}/command`, `/kiosk/pin`, `/kiosk/touch`.
- `/api/admin/devices/{id}/simulation`, `/admin/sensors/{id}/sample`: điều chỉnh mô phỏng.

Phiên kiosk: timeout server 135 giây từ hoạt động/touch hợp lệ; UI cảnh báo sau 120 giây. Polling GET không cập nhật hoạt động. Logout hủy token. Các quyền/khóa thẻ/trạng thái user được kiểm tra lại khi truy cập, không đóng băng quyền tại lúc login.

## Hướng phát triển phase bảo mật

TLS, secure channel cho APDU ứng dụng, challenge–response và khóa riêng từng thẻ, quy trình phục hồi PIN, bảo vệ khóa mã hóa ngoài tệp, rate limit, persistent session/audit chống sửa đổi, phân quyền vận hành và quản lý secrets triển khai. Các cơ chế này không được mô tả là đã hoàn thành trong phase chức năng này.
