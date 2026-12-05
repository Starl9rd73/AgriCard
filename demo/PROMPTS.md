# Ảnh AI dùng cho demo

Tạo bằng công cụ image_gen tích hợp ngày 05/12/2026. Toàn bộ nhân vật là người trưởng thành hư cấu; không phải ảnh của nhân viên thật. PNG gốc tại `portraits/originals`; JPEG 160×200 dùng cho thẻ tại `portraits`. Manifest `employees.json` gắn ảnh với tài khoản demo. `runtimeUserId` chỉ dùng để cập nhật bộ dữ liệu kiểm thử cũ trên máy phát triển, không phải khóa định danh thẻ.

Prompt chung: “Use case: photorealistic-natural. Asset type: fictional employee ID portrait for an agricultural smart card software demo. Create one entirely fictional adult, [subject]. Head and shoulders centered, front facing, both eyes visible, neutral friendly expression. Plain pale gray studio background, even soft lighting, realistic natural skin texture, no props, no text, no logos, no watermark. Vertical portrait suitable for 4:5 crop. Must be a unique synthetic identity, not a real person.”

| Ảnh | Subject |
|---|---|
| nv01 | Vietnamese man aged 27, short neat black hair, friendly oval face, green polo |
| nv02 | Vietnamese man aged 32, side parted hair, square face, olive work shirt |
| nv03 | Vietnamese woman aged 28, shoulder length straight black hair, sage collared shirt |
| nv04 | Vietnamese woman aged 25, tied back black hair, round face, dark green polo |
| nv05 | Vietnamese man aged 36, short cropped hair, rectangular glasses, green work shirt |
| nv06 | Vietnamese woman aged 30, short bob black hair, forest green blouse |
| nv07 | Vietnamese man aged 24, wavy black hair, slim face, sage polo |
| nv08 | Vietnamese woman aged 33, long black hair tied back, oval face, olive collared shirt |

JPEG được crop/nén bằng Canvas giống luồng upload trên FE, giới hạn 12.288 byte; không làm thay đổi PNG gốc.
