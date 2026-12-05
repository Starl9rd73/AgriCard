import { request } from "@playwright/test";
import assert from "node:assert/strict";
import fs from "node:fs";
const http = await request.newContext({ baseURL: (process.env.AGRI_BASE_URL || "http://127.0.0.1:8180") });
let checks = [];
async function api(path, token, body, expected = 200) {
  const r = await http.fetch("/api" + path, {
    method: body === undefined ? "GET" : "POST",
    data: body,
    headers: token ? { Authorization: "Bearer " + token } : {},
  });
  const b = await r.json();
  assert.equal(r.status(), expected, JSON.stringify(b));
  return b;
}
try {
  const a = await api("/auth/login", null, {
    username: "admin",
    password: "AgriAdmin@2026",
  });
  const cards = await api("/kiosk/cards");
  const c = cards.find((c) => c.full_name === "Nguyễn Minh An");
  assert(c);
  const k = await api("/kiosk/login", null, { cardId: c.id, pin: "123456" });
  const read = await api("/admin/cards/" + c.id + "/read", a.token, {});
  assert.match(read.profile, /Nguyen Minh An/);
  assert(read.photo.startsWith("data:image/jpeg;base64,"));
  checks.push("Existing DB and card data survived simulator restart");
  const areas = await api("/kiosk/areas", k.token);
  assert.deepEqual(
    areas.map((a) => a.id),
    [1, 2],
  );
  checks.push("Area grants persist across restart");
  await api("/kiosk/devices/1/command", k.token, {
    action: "AUTO",
    enabled: true,
    threshold: 100,
    duration: 1,
  });
  console.log("Waiting for real automatic irrigation cycle");
  await new Promise((r) => setTimeout(r, 19000));
  const logs = await api("/kiosk/logs/1", k.token);
  assert(logs.some((l) => l.action === "AUTO_START"));
  assert(logs.some((l) => l.action === "AUTO_END"));
  await api("/kiosk/devices/1/command", k.token, {
    action: "AUTO",
    enabled: false,
    threshold: 30,
    duration: 10,
  });
  checks.push(
    "Autonomous irrigation starts and ends from simulated sensor threshold",
  );
  console.log("Waiting for server-side expiry without client logout");
  await new Promise((r) => setTimeout(r, 136000));
  const res = await api("/kiosk/areas", k.token, undefined, 401);
  assert.match(res.error, /hết hạn/);
  checks.push("Server independently expires idle token after 135 seconds");
  fs.writeFileSync(
    "../test-results/runtime-report.json",
    JSON.stringify({ status: "PASS", checks }, null, 2),
  );
  console.log("RUNTIME PASS", checks.length);
} finally {
  await http.dispose();
}
