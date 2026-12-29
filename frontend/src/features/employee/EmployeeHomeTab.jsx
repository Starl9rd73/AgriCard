import React from "react";
import {
  Sprout,
  ArrowRight,
  CreditCard,
  ShieldCheck,
  ChevronRight,
} from "lucide-react";
import { Badge, Button, Empty } from "../../components/Ui";
import { actions, fmt, labels } from "../../lib/constants";

const ISSUANCE_STEPS = ["Gửi hồ sơ", "Admin duyệt", "Ghi thẻ", "Hoàn tất"];

export function EmployeeHomeTab({
  card,
  request: req,
  areas,
  canRequest,
  onStartRequest,
  onOpenCard,
}) {
  const heroMessage = card
    ? "Mang danh tính của bạn đến kiosk để kết nối với trang trại."
    : req?.status === "REVISION" || req?.status === "REJECTED"
      ? req.note
      : req
        ? "Yêu cầu đã được ghi nhận. Bạn có thể theo dõi tiến trình bên dưới."
        : "Gửi hồ sơ để được cấp thẻ và quyền làm việc tại trang trại.";

  return (
    <>
      <section className="employee-hero">
        <div>
          <span className="eyebrow">THẺ NHÂN VIÊN</span>
          <h2>
            {card
              ? "Sẵn sàng cho ngày mới."
              : req
                ? labels[req.status]
                : "Bắt đầu hành trình xanh."}
          </h2>
          <p>{heroMessage}</p>
          {canRequest && (
            <Button onClick={onStartRequest}>
              Yêu cầu cấp thẻ <ArrowRight size={17} />
            </Button>
          )}
          {card && (
            <Button onClick={onOpenCard}>
              Xem thẻ của tôi <CreditCard size={17} />
            </Button>
          )}
        </div>
        <Sprout size={95} />
      </section>

      {req && (
        <section className="panel request-progress">
          <div className="panel-heading">
            <h2>Tiến trình cấp thẻ</h2>
            <Badge status={req.status} />
          </div>
          <div className="steps">
            {ISSUANCE_STEPS.map((name, i) => (
              <div
                key={name}
                className={req.status === "ISSUED" || i === 0 ? "done" : ""}
              >
                <span>{req.status === "ISSUED" || i === 0 ? "✓" : i + 1}</span>
                <small>{name}</small>
              </div>
            ))}
          </div>
          <p className="muted">
            Gửi lúc {fmt(req.created_at)}
            {req.note && " · " + req.note}
          </p>
        </section>
      )}

      <section className="panel employee-help">
        <ShieldCheck />
        <div>
          <h3>Mật khẩu và PIN khác nhau</h3>
          <p>
            Mật khẩu đăng nhập app. PIN 4–8 chữ số dùng với thẻ tại kiosk và có
            thể đổi sau.
          </p>
        </div>
      </section>

      <div className="section-title">
        <h2>Khu vực được cấp</h2>
        <span>{areas.length} area</span>
      </div>

      {areas.length ? (
        areas.map((a) => (
          <div className="panel employee-area" key={a.id}>
            <span className="area-symbol">
              <Sprout />
            </span>
            <div>
              <strong>{a.name}</strong>
              <small>
                {a.permissions.map((p) => actions[p.action]).join(" · ")}
              </small>
            </div>
            <ChevronRight size={18} />
          </div>
        ))
      ) : (
        <Empty
          title="Chưa có khu vực"
          text="Admin sẽ gán bộ quyền khi duyệt và cấp thẻ."
        />
      )}
    </>
  );
}
