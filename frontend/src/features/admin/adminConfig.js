import {
  LayoutDashboard,
  Users,
  ClipboardList,
  ShieldCheck,
  CreditCard,
  MapPin,
  History,
} from "lucide-react";

export const ADMIN_MENU = [
  ["overview", "Tổng quan", LayoutDashboard],
  ["users", "Nhân viên", Users],
  ["requests", "Yêu cầu cấp thẻ", ClipboardList],
  ["groups", "Bộ quyền", ShieldCheck],
  ["cards", "Thẻ đã cấp", CreditCard],
  ["areas", "Areas & thiết bị", MapPin],
  ["logs", "Lịch sử", History],
];

export const PAGE_SUBTITLES = {
  overview: "Một góc nhìn tổng thể cho trang trại đang phát triển.",
  users: "Quản lý con người, kết nối những giá trị.",
  requests: "Kiểm tra hồ sơ và phát hành thẻ nhân viên.",
  groups: "Đúng người, đúng khu vực, đúng quyền hạn.",
  cards: "Theo dõi vòng đời thẻ Java Card của nhân viên.",
  areas: "Giám sát từng khu vực và thiết bị mô phỏng.",
  logs: "Mọi thao tác đều có dấu vết rõ ràng.",
};

export const MODAL_TITLES = {
  users: "Tạo tài khoản nhân viên",
  editUser: "Quản lý nhân viên",
  groups: "Ma trận phân quyền",
  areas: "Thêm khu vực",
  review: "Chi tiết yêu cầu cấp thẻ",
  revoke: "Thu hồi thẻ",
  readCard: "Dữ liệu đọc từ thẻ ảo",
  crypto: "Kiểm chứng AES và RSA trên applet",
  sample: "Nhập số đo mô phỏng",
};

export const WIDE_MODALS = ["groups", "review", "crypto"];

export const STATUS_FILTER_OPTIONS = {
  requests: ["PENDING", "REVISION", "REJECTED", "ISSUED", "FAILED"],
  cards: ["ACTIVE", "LOCKED", "PIN_BLOCKED", "REVOKED", "FAILED"],
};

export const CREATE_BUTTON_LABELS = {
  users: "Tạo nhân viên",
  groups: "Tạo bộ quyền",
  areas: "Thêm area",
};
