import React from "react";
import { Sprout, Wifi, WifiOff } from "lucide-react";
import { Badge, Button, Field } from "../../components/Ui";

const SENSOR_SHORT_LABELS = {
  TEMP: "Nhiệt độ",
  HUMIDITY: "Độ ẩm",
  SOIL: "Ẩm đất",
  LIGHT: "Ánh sáng",
};

export function AreasTab({ areas, mutate, onSampleSensor }) {
  return (
    <div className="area-grid">
      {areas.map((a, i) => (
        <section className="panel area-card" key={a.id}>
          <div className={"area-card-cover tone" + i}>
            <Sprout size={43} />
            <span className="chip">AREA {String(a.id).padStart(2, "0")}</span>
          </div>
          <h2>{a.name}</h2>
          <p className="muted">{a.description}</p>
          <div className="sensor-mini">
            {a.readings.map((s) => (
              <button
                key={s.id}
                title="Nhập số đo mô phỏng"
                onClick={() => onSampleSensor(s)}
              >
                <small>{SENSOR_SHORT_LABELS[s.type]}</small>
                <strong>
                  {s.value ?? "—"}
                  <small>{s.unit}</small>
                </strong>
              </button>
            ))}
          </div>
          {a.devices.map((d) => (
            <div className="device-row" key={d.id}>
              <span>
                {d.type === "PUMP" ? <span>◉</span> : <span>☀</span>} {d.name}
              </span>
              <Badge status={d.online ? "ACTIVE" : "LOCKED"}>
                {d.online ? "Online" : "Offline"}
              </Badge>
              <button
                className="icon-btn"
                title="Đổi trạng thái online mô phỏng"
                onClick={() =>
                  mutate(
                    "/admin/devices/" + d.id + "/simulation",
                    { online: !d.online },
                    "Đã cập nhật mô phỏng",
                  )
                }
              >
                {d.online ? <WifiOff size={16} /> : <Wifi size={16} />}
              </button>
            </div>
          ))}
        </section>
      ))}
    </div>
  );
}

export function AddAreaModal({ busy, mutate }) {
  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        mutate(
          "/admin/areas",
          Object.fromEntries(new FormData(e.target)),
          "Đã tạo area và thiết bị/cảm biến ảo",
        );
      }}
    >
      <Field label="Tên area">
        <input name="name" required />
      </Field>
      <Field label="Mô tả">
        <textarea name="description" />
      </Field>
      <div className="info-note">
        <Sprout size={18} />
        Tự tạo bơm, đèn và 4 cảm biến mô phỏng.
      </div>
      <Button type="submit" disabled={busy} variant="full">
        Thêm area
      </Button>
    </form>
  );
}

export function SampleSensorModal({ sensor, busy, mutate }) {
  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        mutate(
          "/admin/sensors/" + sensor.id + "/sample",
          Object.fromEntries(new FormData(e.target)),
          "Đã ghi số đo. Bộ mô phỏng vẫn phát số đo mỗi 10 giây.",
        );
      }}
    >
      <Field label={"Giá trị (" + sensor.unit + ")"}>
        <input
          name="value"
          type="number"
          step="0.1"
          min="0"
          required
          defaultValue={sensor.value}
        />
      </Field>
      <Button type="submit" disabled={busy} variant="full">
        Ghi số đo
      </Button>
    </form>
  );
}
