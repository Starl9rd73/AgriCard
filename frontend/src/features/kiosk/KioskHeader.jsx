import React from "react";
import { MapPin, KeyRound, LogOut, CreditCard } from "lucide-react";
import { Brand, Button } from "../../components/Ui";

export function KioskHeader({ clock, user, onConnect, onOpenPin, onLogout }) {
  return (
    <header className="kiosk-header">
      <Brand />
      <div className="kiosk-location">
        <MapPin size={17} />
        <div>
          Trang trại An Nhiên<small>Kiosk cổng chính · Thiết bị ảo</small>
        </div>
      </div>
      <div className="kiosk-clock">
        {clock.toLocaleTimeString("vi-VN", {
          hour: "2-digit",
          minute: "2-digit",
        })}
        <small>{clock.toLocaleDateString("vi-VN")}</small>
      </div>
      {user ? (
        <div className="kiosk-person">
          <span className="avatar pale">{user.name?.slice(0, 1)}</span>
          <div>
            <strong>{user.name}</strong>
            <small>Đã xác thực thẻ</small>
          </div>
          <Button variant="secondary" onClick={onOpenPin}>
            <KeyRound size={16} />
            Đổi PIN
          </Button>
          <Button onClick={onLogout}>
            <LogOut size={16} />
            Hoàn tất
          </Button>
        </div>
      ) : (
        <Button onClick={onConnect}>
          <CreditCard size={18} />
          Kết nối thẻ ảo
        </Button>
      )}
    </header>
  );
}
