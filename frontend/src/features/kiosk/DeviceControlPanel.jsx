import React from "react";
import { Droplets, Lightbulb, Lock, Power, Settings } from "lucide-react";
import { Button } from "../../components/Ui";

export function DeviceControlPanel({
  area,
  user,
  busy,
  onCommand,
  onOpenModal,
}) {
  const permits = area.permissions?.map((p) => p.action) || [];

  return (
    <section className="panel control-panel">
      <div className="panel-heading">
        <h2>Điều khiển thiết bị</h2>
        {!user && <Lock size={19} />}
      </div>
      {area.devices.map((d) => {
        const canControl = user && permits.includes(d.type);
        const stateText = !d.online
          ? "Mất kết nối"
          : d.auto_enabled
            ? "Tự động"
            : d.state
              ? "Đang bật"
              : "Đang tắt";

        return (
          <div className="control-device" key={d.id}>
            <div className="control-device-title">
              <span className="device-icon">
                {d.type === "PUMP" ? <Droplets /> : <Lightbulb />}
              </span>
              <div>
                <strong>{d.name}</strong>
                <small>{stateText}</small>
              </div>
              <span className={"state-dot " + (d.state ? "on" : "")} />
            </div>

            {canControl ? (
              <div className="control-buttons">
                <Button
                  variant={d.state ? "secondary" : "primary"}
                  disabled={busy || !d.online}
                  onClick={() => onCommand(d, d.state ? "OFF" : "ON")}
                >
                  <Power size={16} />
                  {d.state ? "Tắt" : "Bật"}
                </Button>
                {d.type === "PUMP" && (
                  <Button
                    variant="secondary"
                    disabled={busy || !d.online}
                    onClick={() => onOpenModal({ type: "irrigate", device: d })}
                  >
                    Tưới hẹn giờ
                  </Button>
                )}
              </div>
            ) : (
              <div className="locked-control">
                <Lock size={14} />
                {user ? "Không có quyền điều khiển" : "Xác thực thẻ để thao tác"}
              </div>
            )}

            {user && permits.includes("AUTO") && d.type === "PUMP" && (
              <button
                className="text-btn"
                onClick={() => onOpenModal({ type: "auto", device: d })}
              >
                <Settings size={15} />
                Cấu hình tự động
              </button>
            )}
          </div>
        );
      })}
    </section>
  );
}
