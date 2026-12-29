import { useState, useEffect, useCallback, useRef } from "react";
import { api } from "../../lib/api";

const IDLE_WARNING_MS = 120_000;
const IDLE_LOGOUT_MS = 135_000;
const TOUCH_THROTTLE_MS = 10_000;

/** Tracks kiosk user interactions, renews server session via /kiosk/touch, and triggers auto-logout. */
export function useIdleSession(isSignedIn, onLogout, notify) {
  const [warning, setWarning] = useState(false);
  const [seconds, setSeconds] = useState(15);
  const lastActivity = useRef(Date.now());
  const lastTouchSent = useRef(0);
  const trailingTouch = useRef(null);

  const recordActivity = useCallback(() => {
    if (!isSignedIn) return;
    lastActivity.current = Date.now();
    setWarning(false);

    const ping = () => {
      lastTouchSent.current = Date.now();
      api("/kiosk/touch", "POST").catch((e) => notify(e.message, true));
    };

    clearTimeout(trailingTouch.current);
    if (Date.now() - lastTouchSent.current > TOUCH_THROTTLE_MS) {
      ping();
    } else {
      trailingTouch.current = setTimeout(ping, 300);
    }
  }, [isSignedIn]);

  useEffect(() => {
    if (!isSignedIn) return;
    lastActivity.current = Date.now();

    function onInteraction() {
      if (Date.now() - lastActivity.current < IDLE_WARNING_MS) {
        recordActivity();
      }
    }

    window.addEventListener("pointerdown", onInteraction);
    window.addEventListener("keydown", onInteraction);

    const timer = setInterval(() => {
      const idle = Date.now() - lastActivity.current;
      if (idle >= IDLE_LOGOUT_MS) {
        onLogout();
        setWarning(false);
        notify("Phiên đã kết thúc do không hoạt động.");
      } else if (idle >= IDLE_WARNING_MS) {
        setWarning(true);
        setSeconds(Math.ceil((IDLE_LOGOUT_MS - idle) / 1000));
      }
    }, 1000);

    return () => {
      clearInterval(timer);
      clearTimeout(trailingTouch.current);
      window.removeEventListener("pointerdown", onInteraction);
      window.removeEventListener("keydown", onInteraction);
    };
  }, [isSignedIn, recordActivity]);

  return { warning, seconds, recordActivity };
}
