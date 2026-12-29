import React from "react";
import { Thermometer, Wind, Droplets, Sun } from "lucide-react";
import { fmt, sensorNames } from "../../lib/constants";

const SENSOR_ICONS = {
  TEMP: Thermometer,
  HUMIDITY: Wind,
  SOIL: Droplets,
  LIGHT: Sun,
};

export function SensorGrid({ readings }) {
  return (
    <div className="sensor-grid">
      {readings.map((s) => {
        const Icon = SENSOR_ICONS[s.type];
        return (
          <div className={"sensor-card " + s.type} key={s.id}>
            <div>
              <span className="sensor-icon">
                <Icon size={23} />
              </span>
              <span className="live-dot" />
            </div>
            <p>{sensorNames[s.type]}</p>
            <strong>
              {s.value ?? "—"}
              <span>{s.unit}</span>
            </strong>
            <small>Cập nhật {fmt(s.measured_at)}</small>
          </div>
        );
      })}
    </div>
  );
}
