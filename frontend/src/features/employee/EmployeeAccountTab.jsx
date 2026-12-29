import React from "react";
import { LogOut } from "lucide-react";
import { api } from "../../lib/api";
import { Button, Field } from "../../components/Ui";

export function EmployeeAccountTab({ busy, setBusy, notify, run, onLogout }) {
  async function handleChangePassword(e) {
    e.preventDefault();
    const form = e.currentTarget;
    const { oldPassword, newPassword, confirmPassword } = Object.fromEntries(
      new FormData(form),
    );
    if (confirmPassword !== newPassword) {
      form.elements.confirmPassword.focus();
      return notify("Mật khẩu xác nhận chưa khớp.", true);
    }
    setBusy(true);
    const ok = await run(() =>
      api("/me/password", "POST", { oldPassword, newPassword }),
    );
    setBusy(false);
    if (ok) {
      notify("Đã đổi mật khẩu");
      form.reset();
    }
  }

  return (
    <section className="panel">
      <h2>Đổi mật khẩu tài khoản</h2>
      <form onSubmit={handleChangePassword}>
        <Field label="Mật khẩu hiện tại">
          <input
            name="oldPassword"
            type="password"
            autoComplete="current-password"
            required
          />
        </Field>
        <Field label="Mật khẩu mới">
          <input
            name="newPassword"
            type="password"
            autoComplete="new-password"
            minLength={8}
            required
          />
        </Field>
        <Field label="Xác nhận mật khẩu mới">
          <input
            name="confirmPassword"
            type="password"
            autoComplete="new-password"
            required
          />
        </Field>
        <Button type="submit" disabled={busy} variant="full">
          Lưu mật khẩu
        </Button>
      </form>
      <Button variant="secondary full" onClick={onLogout}>
        <LogOut size={18} />
        Đăng xuất
      </Button>
    </section>
  );
}
