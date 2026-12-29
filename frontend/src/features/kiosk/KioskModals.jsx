import React from "react";
import { CreditCard, ArrowRight, Clock } from "lucide-react";
import { api } from "../../lib/api";
import { Button, Field, Modal } from "../../components/Ui";

export function KioskActionModal({
  modal,
  cards,
  busy,
  setBusy,
  notify,
  run,
  onLogin,
  onCommand,
  onClose,
}) {
  const title =
    modal === "login"
      ? "Kết nối thẻ nhân viên"
      : modal === "pin"
        ? "Đổi PIN thẻ"
        : modal.type === "auto"
          ? "Chế độ tưới tự động"
          : "Tưới theo thời gian";

  return (
    <Modal title={title} onClose={() => !busy && onClose()}>
      {modal === "login" && (
        <form onSubmit={onLogin}>
          <div className="scan-visual">
            <CreditCard size={52} />
            <span className="scan-ring" />
          </div>
          <p className="muted">
            Mô phỏng đưa thẻ vào đầu đọc. PIN được kiểm tra bởi Applet Java
            Card.
          </p>
          <Field label="Chọn thẻ ảo">
            <select name="cardId" required>
              <option value="">Chọn thẻ nhân viên</option>
              {cards.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.full_name} · {c.serial}
                </option>
              ))}
            </select>
          </Field>
          <Field label="PIN thẻ">
            <input
              name="pin"
              type="password"
              inputMode="numeric"
              pattern="[0-9]{4,8}"
              required
              maxLength={8}
              autoComplete="off"
            />
          </Field>
          <Button type="submit" disabled={busy || !cards.length} variant="full">
            {busy ? "Đang xác thực qua APDU…" : "Xác thực thẻ"}
            <ArrowRight size={17} />
          </Button>
          {!cards.length && (
            <p className="warning-note">
              Chưa có thẻ hoạt động. Admin cần cấp thẻ trước.
            </p>
          )}
        </form>
      )}

      {modal === "pin" && (
        <form
          onSubmit={async (e) => {
            e.preventDefault();
            const f = Object.fromEntries(new FormData(e.target));
            if (f.newPin !== f.confirmPin) {
              return notify("PIN xác nhận chưa trùng nhau.", true);
            }
            setBusy(true);
            await run(async () => {
              await api("/kiosk/pin", "POST", f);
              notify("Đổi PIN thành công trên thẻ và cập nhật DB.");
              onClose();
            });
            setBusy(false);
          }}
        >
          {[
            ["oldPin", "PIN hiện tại"],
            ["newPin", "PIN mới"],
            ["confirmPin", "Nhập lại PIN mới"],
          ].map(([name, label]) => (
            <Field key={name} label={label}>
              <input
                name={name}
                type="password"
                pattern="[0-9]{4,8}"
                inputMode="numeric"
                required
                maxLength={8}
                autoComplete="off"
              />
            </Field>
          ))}
          <Button type="submit" disabled={busy} variant="full">
            Đổi PIN
          </Button>
        </form>
      )}

      {modal.type === "irrigate" && (
        <form
          onSubmit={(e) => {
            e.preventDefault();
            onCommand(modal.device, "IRRIGATE", {
              duration: Number(new FormData(e.target).get("duration")),
            });
          }}
        >
          <Field label="Thời gian tưới (giây)">
            <input
              name="duration"
              type="number"
              min="1"
              max="300"
              required
              defaultValue="10"
            />
          </Field>
          <Button type="submit" disabled={busy} variant="full">
            Bắt đầu tưới
          </Button>
        </form>
      )}

      {modal.type === "auto" && (
        <form
          onSubmit={(e) => {
            e.preventDefault();
            const f = new FormData(e.target);
            onCommand(modal.device, "AUTO", {
              enabled: f.has("enabled"),
              threshold: Number(f.get("threshold")),
              duration: Number(f.get("duration")),
            });
          }}
        >
          <label className="check-label">
            <input
              type="checkbox"
              name="enabled"
              defaultChecked={modal.device.auto_enabled}
            />
            Bật tưới tự động
          </label>
          <Field label="Tưới khi độ ẩm đất dưới (%)">
            <input
              name="threshold"
              type="number"
              min="0"
              max="100"
              step="1"
              defaultValue={modal.device.threshold}
              required
            />
          </Field>
          <Field label="Thời gian mỗi lần tưới (giây)">
            <input
              name="duration"
              type="number"
              min="1"
              max="300"
              defaultValue={modal.device.duration}
              required
            />
          </Field>
          <Button type="submit" disabled={busy} variant="full">
            Lưu cấu hình
          </Button>
        </form>
      )}
    </Modal>
  );
}

export function IdleWarningModal({ seconds, onContinue, onLogout }) {
  return (
    <Modal title="Bạn vẫn đang sử dụng kiosk?" onClose={onContinue}>
      <div className="idle-warning">
        <Clock size={42} />
        <strong>{seconds}s</strong>
        <p>Phiên sẽ tự kết thúc để bảo vệ tài khoản của bạn.</p>
        <Button
          variant="full"
          onClick={() => {
            onContinue();
            api("/kiosk/touch", "POST").catch(() => {});
          }}
        >
          Tiếp tục sử dụng
        </Button>
        <Button variant="secondary full" onClick={onLogout}>
          Hoàn tất ngay
        </Button>
      </div>
    </Modal>
  );
}
