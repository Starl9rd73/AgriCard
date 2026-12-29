import React, { useState, useEffect, useCallback, useRef } from "react";
import { createRoot } from "react-dom/client";
import "@fontsource/be-vietnam-pro/400.css";
import "@fontsource/be-vietnam-pro/500.css";
import "@fontsource/be-vietnam-pro/600.css";
import "@fontsource/be-vietnam-pro/700.css";
import "./style.css";
import { api, authToken, setAuthToken, routes } from "./lib/api";
import { Brand } from "./components/Ui";
import { Toast } from "./components/Toast";
import LandingPage from "./features/auth/LandingPage";
import LoginPage from "./features/auth/LoginPage";
import Admin from "./Admin";
import Employee from "./Employee";
import Kiosk from "./Kiosk";

function App() {
  const [user, setUser] = useState(null);
  const [toast, setToast] = useState(null);
  const [loading, setLoading] = useState(!!authToken);
  const toastTimer = useRef();

  const notify = useCallback((message, error = false) => {
    setToast({ message, error });
    clearTimeout(toastTimer.current);
    toastTimer.current = setTimeout(() => setToast(null), 6500);
  }, []);

  const logout = useCallback(async () => {
    try {
      await api("/auth/logout", "POST");
    } catch {}
    setAuthToken(null);
    localStorage.removeItem("agri-" + routes);
    sessionStorage.removeItem("agri-kiosk");
    setUser(null);
  }, []);

  useEffect(() => {
    const expired = () => {
      logout();
      notify("Phiên đã kết thúc. Vui lòng xác thực lại.", true);
    };
    window.addEventListener("sessionexpired", expired);
    if (authToken) {
      api("/me")
        .then((u) =>
          setUser({
            name: u.full_name,
            role: routes === "kiosk" ? "KIOSK" : u.role,
          }),
        )
        .catch(() => logout())
        .finally(() => setLoading(false));
    }
    return () => window.removeEventListener("sessionexpired", expired);
  }, []);

  function signed(data) {
    setAuthToken(data.token);
    if (routes === "kiosk") sessionStorage.setItem("agri-kiosk", data.token);
    else localStorage.setItem("agri-" + routes, data.token);
    setUser(data);
  }

  const run = async (fn) => {
    try {
      return await fn();
    } catch (e) {
      notify(e.message, true);
      return null;
    }
  };

  function renderRoute() {
    if (loading) {
      return (
        <div className="boot">
          <Brand />
          <span className="spinner" />
          Đang kết nối trang trại…
        </div>
      );
    }
    if (routes === "landing") return <LandingPage />;
    if (routes === "kiosk") {
      return (
        <Kiosk
          user={user}
          signed={signed}
          logout={logout}
          notify={notify}
          run={run}
        />
      );
    }
    if (!user) return <LoginPage mode={routes} signed={signed} run={run} />;
    if (routes === "admin") {
      return <Admin user={user} logout={logout} notify={notify} run={run} />;
    }
    return <Employee user={user} logout={logout} notify={notify} run={run} />;
  }

  return (
    <>
      {renderRoute()}
      <Toast toast={toast} onClose={() => setToast(null)} />
    </>
  );
}

createRoot(document.getElementById("root")).render(<App />);
