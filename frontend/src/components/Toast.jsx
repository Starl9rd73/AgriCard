import React from "react";
import { AlertTriangle, CheckCircle2, X } from "lucide-react";

export function Toast({ toast, onClose }) {
  if (!toast) return null;
  return (
    <div role="status" className={"toast " + (toast.error ? "error" : "")}>
      <span>
        {toast.error ? <AlertTriangle size={19} /> : <CheckCircle2 size={19} />}
      </span>
      {toast.message}
      <button aria-label="Đóng thông báo" onClick={onClose}>
        <X size={16} />
      </button>
    </div>
  );
}
