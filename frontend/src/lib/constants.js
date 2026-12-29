export const labels = {
  PENDING: "Chờ duyệt",
  REVISION: "Cần bổ sung",
  REJECTED: "Từ chối",
  ISSUED: "Đã cấp",
  PROVISIONING: "Đang ghi thẻ",
  FAILED: "Thất bại",
  ACTIVE: "Hoạt động",
  LOCKED: "Đã khóa",
  PIN_BLOCKED: "PIN đã khóa",
  REVOKED: "Đã thu hồi",
  SENT: "Đang gửi",
  SUCCESS: "Thành công",
  SUPERSEDED: "Đã thay thế",
};

export const actions = {
  VIEW: "Xem khu vực",
  PUMP: "Điều khiển bơm",
  LIGHT: "Điều khiển đèn",
  AUTO: "Cấu hình tự động",
};

export const actionLabels = {
  ON: "Bật thiết bị",
  OFF: "Tắt thiết bị",
  AUTO: "Cấu hình tự động",
  IRRIGATE: "Tưới hẹn giờ",
  IRRIGATION_END: "Hoàn tất tưới",
  AUTO_START: "Tự động bắt đầu tưới",
  AUTO_END: "Tự động kết thúc tưới",
  DENIED: "Từ chối quyền",
  CARD_ISSUE: "Cấp thẻ",
  CARD_LOGIN: "Xác thực thẻ",
  CARD_AUTH_FAILED: "Xác thực thất bại",
  CARD_RSA_VERIFY: "Kiểm tra chữ ký RSA",
  CARD_REVOKED: "Thu hồi thẻ",
  CARD_LOCKED: "Khóa thẻ",
  CARD_ACTIVE: "Mở khóa thẻ",
  PIN_CHANGE: "Đổi PIN",
  PIN_CHANGE_PENDING: "Chờ xác nhận đổi PIN",
  PIN_CHANGE_FAILED: "Đổi PIN thất bại",
  PIN_SYNC: "Đồng bộ PIN sau xác thực thẻ",
  USER_UPDATE: "Cập nhật nhân viên",
  GROUP_UPDATE: "Cập nhật bộ quyền",
  SESSION_END: "Kết thúc phiên",
};

export const sensorNames = {
  TEMP: "Nhiệt độ",
  HUMIDITY: "Độ ẩm không khí",
  SOIL: "Độ ẩm đất",
  LIGHT: "Ánh sáng",
};

export const fmt = (d) =>
  d
    ? new Date(d).toLocaleString("vi-VN", {
        hour: "2-digit",
        minute: "2-digit",
        day: "2-digit",
        month: "2-digit",
      })
    : "—";
