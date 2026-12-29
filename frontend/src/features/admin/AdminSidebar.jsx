import React from "react";
import { Sprout, LogOut } from "lucide-react";
import { Brand } from "../../components/Ui";
import { ADMIN_MENU } from "./adminConfig";

export function AdminSidebar({ page, onNavigate, onLogout }) {
  return (
    <aside className="sidebar">
      <Brand light />
      <div className="workspace">
        <span className="live-dot" />
        Trang trại An Nhiên<small>Môi trường mô phỏng</small>
      </div>
      <span className="nav-label">KHÔNG GIAN QUẢN TRỊ</span>
      <nav>
        {ADMIN_MENU.map(([key, name, Icon]) => (
          <button
            key={key}
            className={page === key ? "active" : ""}
            onClick={() => onNavigate(key)}
          >
            <Icon size={19} />
            {name}
            {page === key && <span className="nav-dot" />}
          </button>
        ))}
      </nav>
      <div className="sidebar-bottom">
        <div className="mini-illustration">
          <Sprout size={30} />
          <span>
            Nuôi dưỡng hôm nay.
            <br />
            Bền vững ngày mai.
          </span>
        </div>
        <button onClick={onLogout}>
          <LogOut size={18} />
          Đăng xuất
        </button>
      </div>
    </aside>
  );
}
