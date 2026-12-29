import React from "react";
import { ShieldCheck, Smartphone, Monitor, ArrowUpRight } from "lucide-react";
import { Brand } from "../../components/Ui";

const PORTALS = [
  {
    url: "/admin",
    Icon: ShieldCheck,
    name: "Quản trị",
    desc: "Duyệt hồ sơ, cấp thẻ và phân quyền.",
  },
  {
    url: "/employee",
    Icon: Smartphone,
    name: "Nhân viên",
    desc: "Gửi yêu cầu và quản lý thẻ cá nhân.",
  },
  {
    url: "/kiosk",
    Icon: Monitor,
    name: "Kiosk trang trại",
    desc: "Kết nối thẻ, giám sát và điều khiển.",
  },
];

export default function LandingPage() {
  return (
    <div className="landing">
      <Brand />
      <div className="eyebrow">NÔNG NGHIỆP THÔNG MINH · THẺ JAVA CARD</div>
      <h1>
        Một trang trại.
        <br />
        <em>Mọi kết nối xanh.</em>
      </h1>
      <p>
        Quản lý nhân sự, xác thực thẻ và chăm sóc từng khu vực
        <br />
        trong một hệ sinh thái trang trại ảo.
      </p>
      <div className="portal-grid">
        {PORTALS.map(({ url, Icon, name, desc }) => (
          <a href={url} className="portal" key={url}>
            <Icon />
            <h2>{name}</h2>
            <p>{desc}</p>
            <ArrowUpRight />
          </a>
        ))}
      </div>
      <span className="footnote">
        Môi trường mô phỏng • PostgreSQL + Oracle Java Card Simulator
      </span>
    </div>
  );
}
