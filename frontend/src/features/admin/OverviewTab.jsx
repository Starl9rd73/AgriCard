import React from "react";
import {
  Sprout,
  Users,
  ClipboardList,
  CreditCard,
  Wifi,
  History,
  ArrowUpRight,
  ArrowRight,
  CheckCircle2,
} from "lucide-react";
import { Badge, Button, Empty, Stat } from "../../components/Ui";
import { fmt } from "../../lib/constants";

export function OverviewTab({ data, areas, onNavigate }) {
  return (
    <>
      <section className="welcome-banner">
        <div>
          <span className="eyebrow">CHÀO NGÀY MỚI, QUẢN TRỊ VIÊN</span>
          <h2>
            Trang trại xanh.
            <br />
            Vận hành thông minh.
          </h2>
          <p>
            Có <b>{data.pending} yêu cầu</b> cấp thẻ đang cần bạn xử lý.
          </p>
          <Button onClick={() => onNavigate("requests")}>
            Xem yêu cầu <ArrowRight size={16} />
          </Button>
        </div>
        <div className="banner-art">
          <div className="plant-circle">
            <Sprout size={100} />
          </div>
          <span className="floating-tag">
            <CheckCircle2 size={17} /> Kết nối an toàn
          </span>
        </div>
      </section>

      <div className="stats-grid">
        <Stat
          label="Nhân viên"
          value={data.users}
          icon={Users}
          note="Cùng chăm sóc trang trại"
        />
        <Stat
          label="Chờ xử lý"
          value={data.pending}
          icon={ClipboardList}
          note="Hồ sơ cần được duyệt"
        />
        <Stat
          label="Thẻ hoạt động"
          value={data.cards}
          icon={CreditCard}
          note="Java Card Simulator"
        />
        <Stat
          label="Thiết bị online"
          value={data.online}
          icon={Wifi}
          note={`Trong ${data.areas} khu vực`}
        />
      </div>

      <div className="two-col">
        <section className="panel">
          <div className="panel-heading">
            <h2>Khu vực trang trại</h2>
            <button className="text-btn" onClick={() => onNavigate("areas")}>
              Xem tất cả <ArrowUpRight size={15} />
            </button>
          </div>
          {areas.map((a, i) => (
            <div className="area-row" key={a.id}>
              <span className={"area-symbol tone" + i}>
                <Sprout />
              </span>
              <div>
                <strong>{a.name}</strong>
                <small>{a.description}</small>
              </div>
              <Badge status="ACTIVE">
                {a.devices.filter((d) => d.online).length} online
              </Badge>
            </div>
          ))}
        </section>

        <section className="panel">
          <div className="panel-heading">
            <h2>Hoạt động gần đây</h2>
            <History size={19} />
          </div>
          {data.logs.length ? (
            data.logs.slice(0, 5).map((l) => (
              <div className="timeline-row" key={l.id}>
                <span className="timeline-dot" />
                <div>
                  <strong>{l.full_name || "Hệ thống"}</strong>
                  <p>
                    {l.action} · {l.area_name || l.detail}
                  </p>
                  <small>{fmt(l.created_at)}</small>
                </div>
                <Badge status={l.status} />
              </div>
            ))
          ) : (
            <Empty
              title="Ngày mới bắt đầu"
              text="Hoạt động của trang trại sẽ được ghi nhận ở đây."
            />
          )}
        </section>
      </div>
    </>
  );
}
