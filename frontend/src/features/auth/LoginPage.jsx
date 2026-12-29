import React, { useState } from "react";
import {
  Sprout,
  ShieldCheck,
  ArrowRight,
  Lock,
  User,
  Eye,
  EyeOff,
  Leaf,
} from "lucide-react";
import { api } from "../../lib/api";
import { Brand, Field, Button } from "../../components/Ui";

export default function LoginPage({ mode, signed, run }) {
  const [busy, setBusy] = useState(false);
  const [visible, setVisible] = useState(false);

  async function submit(e) {
    e.preventDefault();
    setBusy(true);
    const body = Object.fromEntries(new FormData(e.target));
    await run(async () => {
      const data = await api("/auth/login", "POST", body);
      if (data.role !== (mode === "admin" ? "ADMIN" : "NV")) {
        throw Error("Tài khoản không thuộc giao diện này.");
      }
      signed(data);
    });
    setBusy(false);
  }

  return (
    <div className="login-layout">
      <section className="login-story">
        <Brand light />
        <span className="story-label">
          <Leaf size={16} /> CÔNG NGHỆ CHO MỘT TƯƠNG LAI XANH
        </span>
        <h1>
          Chăm từng khu vườn.
          <br />
          Kết nối từng
          <br />
          <em>con người.</em>
        </h1>
        <p>Hệ thống thẻ nhân viên và quản lý trang trại thông minh An Nhiên.</p>
        <div className="field-art">
          <div className="field-row" />
          <div className="field-row" />
          <div className="field-row" />
          <span className="sun-orb" />
          <Sprout size={120} />
        </div>
        <footer>
          AN NHIÊN FARM <span>01 / TRANG TRẠI KẾT NỐI</span>
        </footer>
      </section>
      <section className="login-form">
        <a className="back-link" href="/">
          ← Chọn giao diện
        </a>
        <div className="login-inner">
          <span className="circle-icon">
            {mode === "admin" ? <ShieldCheck /> : <User />}
          </span>
          <span className="eyebrow">
            {mode === "admin" ? "CỔNG QUẢN TRỊ" : "DÀNH CHO NHÂN VIÊN"}
          </span>
          <h2>Chào mừng trở lại</h2>
          <p className="muted">
            Đăng nhập để{" "}
            {mode === "admin"
              ? "quản lý trang trại của bạn."
              : "theo dõi hồ sơ và thẻ của bạn."}
          </p>
          <form onSubmit={submit}>
            <Field label="Tên tài khoản">
              <input
                name="username"
                autoComplete="username"
                required
                placeholder={mode === "admin" ? "admin" : "Tài khoản được cấp"}
              />
            </Field>
            <Field label="Mật khẩu">
              <div className="password">
                <input
                  name="password"
                  type={visible ? "text" : "password"}
                  autoComplete="current-password"
                  required
                  placeholder="Nhập mật khẩu"
                />
                <button
                  type="button"
                  aria-label="Hiện mật khẩu"
                  onClick={() => setVisible(!visible)}
                >
                  {visible ? <EyeOff size={18} /> : <Eye size={18} />}
                </button>
              </div>
            </Field>
            <Button type="submit" disabled={busy} variant="full">
              {busy ? "Đang đăng nhập…" : "Đăng nhập"}
              <ArrowRight size={18} />
            </Button>
          </form>
          <div className="info-note">
            <Lock size={17} />
            {mode === "admin"
              ? "Chỉ dành cho tài khoản quản trị viên."
              : "Tài khoản do admin cấp. PIN thẻ khác mật khẩu đăng nhập."}
          </div>
        </div>
        <small className="login-footer">AgriCard • Trang trại An Nhiên</small>
      </section>
    </div>
  );
}
