import React from "react";
import { Sprout, CreditCard, Monitor } from "lucide-react";
import { Badge, Empty } from "../../components/Ui";
import { fmt } from "../../lib/constants";

export function EmployeeCardTab({ card, userName }) {
  if (!card) {
    return (
      <Empty
        title="Bạn chưa có thẻ hoạt động"
        text="Gửi yêu cầu từ Trang chủ và chờ admin cấp thẻ."
        icon={CreditCard}
      />
    );
  }

  return (
    <>
      <div className="personal-card">
        <div className="card-brand">
          <Sprout /> AGRICARD <Badge status={card.status} />
        </div>
        <img src={card.photo} />
        <span>THẺ NHÂN VIÊN</span>
        <h2>{userName}</h2>
        <p>{card.serial}</p>
        <footer>AN NHIÊN FARM · JAVA CARD</footer>
      </div>
      <div className="panel">
        <h3>Thông tin thẻ</h3>
        <dl>
          <dt>Ngày cấp</dt>
          <dd>{fmt(card.issued_at)}</dd>
          <dt>Trạng thái</dt>
          <dd>
            <Badge status={card.status} />
          </dd>
          <dt>Mã thẻ</dt>
          <dd>{card.serial}</dd>
        </dl>
        <p className="info-note">
          <Monitor size={18} />
          Đổi PIN tại kiosk sau khi kết nối thẻ và xác thực. Quên PIN hoặc bị
          khóa: liên hệ admin để thu hồi và cấp lại.
        </p>
      </div>
    </>
  );
}
