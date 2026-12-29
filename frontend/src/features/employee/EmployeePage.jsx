import React, { useState, useEffect } from "react";
import { LayoutDashboard, CreditCard, User } from "lucide-react";
import { api } from "../../lib/api";
import { Brand } from "../../components/Ui";
import { EmployeeHomeTab } from "./EmployeeHomeTab";
import { EmployeeCardTab } from "./EmployeeCardTab";
import { EmployeeAccountTab } from "./EmployeeAccountTab";
import { CardRequestModal } from "./CardRequestModal";

const BOTTOM_NAV = [
  ["home", "Trang chủ", LayoutDashboard],
  ["card", "Thẻ của tôi", CreditCard],
  ["account", "Tài khoản", User],
];

export default function EmployeePage({ user, logout, notify, run }) {
  const [page, setPage] = useState("home");
  const [data, setData] = useState(null);
  const [formOpen, setFormOpen] = useState(false);
  const [photo, setPhoto] = useState("");
  const [busy, setBusy] = useState(false);

  const load = () => run(async () => setData(await api("/employee/overview")));

  useEffect(() => {
    load();
    const timer = setInterval(load, 10000);
    return () => clearInterval(timer);
  }, []);

  const latestRequest = data?.requests[0];
  const activeCard = data?.cards.find((c) =>
    ["ACTIVE", "LOCKED", "PIN_BLOCKED"].includes(c.status),
  );
  const canRequest =
    !activeCard &&
    !["PENDING", "PROVISIONING", "FAILED"].includes(latestRequest?.status);

  async function submitCardRequest(e) {
    e.preventDefault();
    const form = Object.fromEntries(new FormData(e.target));
    if (form.pin !== form.confirmPin) {
      return notify("Hai mã PIN chưa trùng nhau.", true);
    }
    if (!photo) {
      return notify("Vui lòng chọn ảnh chân dung.", true);
    }
    setBusy(true);
    await run(async () => {
      await api("/employee/requests", "POST", { ...form, photo });
      notify("Đã gửi yêu cầu cấp thẻ.");
      setFormOpen(false);
      setPhoto("");
      await load();
    });
    setBusy(false);
  }

  return (
    <div className="employee-shell">
      <header className="employee-header">
        <Brand />
        <span className="avatar pale">{user.name?.slice(0, 1)}</span>
      </header>

      <main className="employee-main">
        <div className="employee-greeting">
          <span className="eyebrow">KHÔNG GIAN NHÂN VIÊN</span>
          <h1>
            {page === "account" ? (
              "Tài khoản của tôi"
            ) : page === "card" ? (
              "Thẻ của tôi"
            ) : (
              <>
                Xin chào,
                <br />
                {user.name?.split(" ").slice(-2).join(" ")}{" "}
                <span className="leaf-wave">✦</span>
              </>
            )}
          </h1>
          <p className="muted">
            Một kết nối nhỏ, cùng chăm sóc trang trại xanh.
          </p>
        </div>

        {!data ? (
          <div className="loading-panel">Đang tải hồ sơ…</div>
        ) : (
          <>
            {page === "home" && (
              <EmployeeHomeTab
                card={activeCard}
                request={latestRequest}
                areas={data.areas}
                canRequest={canRequest}
                onStartRequest={() => {
                  setFormOpen(true);
                  setPhoto("");
                }}
                onOpenCard={() => setPage("card")}
              />
            )}
            {page === "card" && (
              <EmployeeCardTab card={activeCard} userName={user.name} />
            )}
            {page === "account" && (
              <EmployeeAccountTab
                busy={busy}
                setBusy={setBusy}
                notify={notify}
                run={run}
                onLogout={logout}
              />
            )}
          </>
        )}
      </main>

      <nav className="bottom-nav">
        {BOTTOM_NAV.map(([key, label, Icon]) => (
          <button
            key={key}
            className={page === key ? "active" : ""}
            onClick={() => setPage(key)}
          >
            <Icon size={21} />
            {label}
          </button>
        ))}
      </nav>

      {formOpen && (
        <CardRequestModal
          user={user}
          latestRequest={latestRequest}
          photo={photo}
          setPhoto={setPhoto}
          busy={busy}
          run={run}
          onSubmit={submitCardRequest}
          onClose={() => setFormOpen(false)}
        />
      )}
    </div>
  );
}
