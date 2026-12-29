import React, { useState, useEffect, useCallback } from "react";
import { Sprout, CreditCard, ArrowRight, CheckCircle2 } from "lucide-react";
import { api } from "../../lib/api";
import { fmt, sensorNames } from "../../lib/constants";
import { Button, Empty } from "../../components/Ui";
import { Logs } from "../../components/LogsTable";
import { useIdleSession } from "./useIdleSession";
import { KioskHeader } from "./KioskHeader";
import { SensorGrid } from "./SensorGrid";
import { Sparkline } from "./Sparkline";
import { DeviceControlPanel } from "./DeviceControlPanel";
import { KioskActionModal, IdleWarningModal } from "./KioskModals";

export default function KioskPage({ user, signed, logout, notify, run }) {
  const [metric, setMetric] = useState("SOIL");
  const [areas, setAreas] = useState([]);
  const [selected, setSelected] = useState(null);
  const [logs, setLogs] = useState([]);
  const [readings, setReadings] = useState([]);
  const [modal, setModal] = useState(null);
  const [cards, setCards] = useState([]);
  const [busy, setBusy] = useState(false);
  const [clock, setClock] = useState(() => new Date());

  const { warning, seconds, recordActivity } = useIdleSession(
    !!user,
    logout,
    notify,
  );

  const loadAreas = useCallback(
    () =>
      run(async () => {
        const list = await api(user ? "/kiosk/areas" : "/public/areas");
        setAreas(list);
        setSelected((old) =>
          list.some((x) => x.id === old) ? old : list[0]?.id || null,
        );
      }),
    [!!user],
  );

  useEffect(() => {
    setSelected(null);
    setLogs([]);
    loadAreas();
    const timer = setInterval(() => {
      loadAreas();
      setClock(new Date());
    }, 5000);
    return () => clearInterval(timer);
  }, [loadAreas]);

  const fetchDetails = useCallback(() => {
    if (!selected) return;
    run(async () => {
      setReadings(
        await api((user ? "/kiosk" : "/public") + "/readings/" + selected),
      );
      if (user) {
        setLogs(await api("/kiosk/logs/" + selected));
      }
    });
  }, [selected, !!user]);

  useEffect(() => {
    fetchDetails();
    const timer = setInterval(fetchDetails, 4000);
    return () => clearInterval(timer);
  }, [fetchDetails]);

  async function openConnectModal() {
    const activeCards = await run(() => api("/kiosk/cards"));
    if (activeCards) {
      setCards(activeCards);
      setModal("login");
    }
  }

  async function handleCardLogin(e) {
    e.preventDefault();
    setBusy(true);
    const form = Object.fromEntries(new FormData(e.target));
    await run(async () => {
      const auth = await api("/kiosk/login", "POST", {
        ...form,
        cardId: Number(form.cardId),
      });
      signed(auth);
      setModal(null);
      notify("Xác thực thẻ thành công");
    });
    setBusy(false);
  }

  async function sendCommand(device, action, extra = {}) {
    setBusy(true);
    await run(async () => {
      await api("/kiosk/devices/" + device.id + "/command", "POST", {
        action,
        ...extra,
      });
      notify("Đã gửi yêu cầu. Chờ thiết bị ảo xác nhận.");
      fetchDetails();
      setModal(null);
      setTimeout(() => {
        loadAreas();
        fetchDetails();
      }, 1600);
    });
    setBusy(false);
  }

  const area = areas.find((a) => a.id === selected);

  return (
    <div className="kiosk">
      <KioskHeader
        clock={clock}
        user={user}
        onConnect={openConnectModal}
        onOpenPin={() => setModal("pin")}
        onLogout={logout}
      />

      <main className="kiosk-main">
        <div className="page-heading">
          <div>
            <span className="eyebrow">
              {user ? "KHÔNG GIAN LÀM VIỆC CỦA BẠN" : "GIÁM SÁT TRANG TRẠI"}
            </span>
            <h1>
              {user ? "Chăm sóc khu vực được cấp" : "Nhịp sống của trang trại"}
            </h1>
            <p className="muted">
              {user
                ? "Chọn area để điều khiển theo quyền và xem lịch sử."
                : "Thông số công khai. Kết nối thẻ và nhập PIN để thực hiện thao tác."}
            </p>
          </div>
          <span className="environment">
            <span className="live-dot" /> Cập nhật mỗi 10 giây
          </span>
        </div>

        <div className="area-tabs">
          {areas.map((a) => (
            <button
              key={a.id}
              onClick={() => setSelected(a.id)}
              className={selected === a.id ? "active" : ""}
            >
              <Sprout size={20} />
              <span>
                {a.name}
                <small>
                  {a.devices.filter((d) => d.online).length} thiết bị online
                </small>
              </span>
              {selected === a.id && <CheckCircle2 size={18} />}
            </button>
          ))}
        </div>

        {!areas.length ? (
          <Empty
            title={user ? "Bạn chưa được cấp area" : "Chưa có area"}
            text={
              user
                ? "Liên hệ admin để được gán bộ quyền."
                : "Admin cần tạo area trước."
            }
          />
        ) : (
          area && (
            <>
              <SensorGrid readings={area.readings} />

              <div className="kiosk-columns">
                <section className="panel chart-panel">
                  <div className="panel-heading">
                    <div>
                      <h2>Lịch sử cảm biến</h2>
                      <p className="muted">
                        Các mẫu đo gần nhất · {area.name}
                      </p>
                    </div>
                    <select
                      aria-label="Chọn chỉ số biểu đồ"
                      className="metric-select"
                      value={metric}
                      onChange={(e) => setMetric(e.target.value)}
                    >
                      {Object.entries(sensorNames).map(([k, v]) => (
                        <option key={k} value={k}>
                          {v}
                        </option>
                      ))}
                    </select>
                  </div>
                  <Sparkline rows={readings} type={metric} />
                  <div className="chart-axis">
                    <span>
                      {readings.length
                        ? fmt(readings[readings.length - 1].measured_at)
                        : "—"}
                    </span>
                    <span>Hiện tại</span>
                  </div>
                </section>

                <DeviceControlPanel
                  area={area}
                  user={user}
                  busy={busy}
                  onCommand={sendCommand}
                  onOpenModal={setModal}
                />
              </div>

              {user && (
                <>
                  <div className="section-title">
                    <h2>Lịch sử thao tác · {area.name}</h2>
                    <span>Tất cả nhân viên trong area</span>
                  </div>
                  <Logs rows={logs} />
                </>
              )}
            </>
          )
        )}

        {!user && (
          <div className="kiosk-bottom-banner">
            <CreditCard size={26} />
            <div>
              <strong>Mỗi nhân viên, một kết nối riêng</strong>
              <p>
                Kết nối thẻ ảo của bạn để truy cập đúng area và thao tác được
                cấp.
              </p>
            </div>
            <Button onClick={openConnectModal}>
              Bắt đầu phiên <ArrowRight size={17} />
            </Button>
          </div>
        )}
      </main>

      <footer className="kiosk-footer">
        <span>
          <Sprout size={15} /> An Nhiên Farm
        </span>
        <span>JAVA CARD SIMULATOR · FULL VIRTUAL</span>
        <span>Hệ thống trang trại thông minh</span>
      </footer>

      {modal && (
        <KioskActionModal
          modal={modal}
          cards={cards}
          busy={busy}
          setBusy={setBusy}
          notify={notify}
          run={run}
          onLogin={handleCardLogin}
          onCommand={sendCommand}
          onClose={() => setModal(null)}
        />
      )}

      {warning && user && (
        <IdleWarningModal
          seconds={seconds}
          onContinue={recordActivity}
          onLogout={logout}
        />
      )}
    </div>
  );
}
