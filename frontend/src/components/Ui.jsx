import React from "react";
import { Leaf, Sprout, X } from "lucide-react";
import { labels } from "../lib/constants";

export function Badge({ status, children }) {
  return (
    <span className={"badge " + (status || "")}>
      {children || labels[status] || status}
    </span>
  );
}

export function Button({
  children,
  onClick,
  variant = "",
  disabled,
  type = "button",
  ...rest
}) {
  return (
    <button
      type={type}
      className={"btn " + variant}
      onClick={onClick}
      disabled={disabled}
      {...rest}
    >
      {children}
    </button>
  );
}

export function Field({ label, children, hint }) {
  return (
    <label className="field">
      <span>{label}</span>
      {children}
      {hint && <small>{hint}</small>}
    </label>
  );
}

export function Empty({
  title = "Chưa có dữ liệu",
  text = "Dữ liệu sẽ xuất hiện tại đây khi có hoạt động.",
  icon: Icon = Leaf,
}) {
  return (
    <div className="empty">
      <Icon size={34} />
      <h3>{title}</h3>
      <p>{text}</p>
    </div>
  );
}

export function Modal({ title, children, onClose, wide = false }) {
  return (
    <div
      className="modal-scrim"
      onMouseDown={(e) => e.target === e.currentTarget && onClose()}
    >
      <section
        className={"modal " + (wide ? "wide" : "")}
        role="dialog"
        aria-modal="true"
        aria-label={title}
      >
        <header>
          <h2>{title}</h2>
          <button className="icon-btn" aria-label="Đóng" onClick={onClose}>
            <X />
          </button>
        </header>
        {children}
      </section>
    </div>
  );
}

export function Brand({ light = false }) {
  return (
    <div className={"brand " + (light ? "light" : "")}>
      <span className="brand-icon">
        <Sprout size={24} />
      </span>
      <div>
        Agri<span>Card</span>
        <small>AN NHIÊN FARM</small>
      </div>
    </div>
  );
}

export function Stat({ label, value, icon: Icon, note }) {
  return (
    <div className="stat">
      <div>
        <span>{label}</span>
        <strong>{value ?? "—"}</strong>
        <small>{note}</small>
      </div>
      <span className="stat-icon">
        <Icon size={23} />
      </span>
    </div>
  );
}
