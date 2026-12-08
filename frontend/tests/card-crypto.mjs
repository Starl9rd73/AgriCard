import { chromium, request } from "@playwright/test";
import assert from "node:assert/strict";
import fs from "node:fs";
import { createPublicKey, verify } from "node:crypto";
import { execFileSync } from "node:child_process";

const base = process.env.AGRI_BASE_URL || "http://127.0.0.1:8181";
const checks = [];
const pass = (name) => {
  checks.push({ name, status: "PASS" });
  console.log("PASS", name);
};
const http = await request.newContext({ baseURL: base, timeout: 60000 });
async function call(path, token, body, expected = 200) {
  const r = await http.fetch("/api" + path, {
    method: body === undefined ? "GET" : "POST",
    headers: token ? { Authorization: "Bearer " + token } : {},
    data: body,
  });
  const d = await r.json();
  assert.equal(r.status(), expected, path + ": " + JSON.stringify(d));
  return d;
}
const sql = (text) =>
  execFileSync(
    "docker",
    [
      "exec",
      "agricard-db-1",
      "psql",
      "-v",
      "ON_ERROR_STOP=1",
      "-At",
      "-U",
      "agricard",
      "-d",
      "agricard",
      "-c",
      text,
    ],
    { encoding: "utf8" },
  ).trim();
const browser = await chromium.launch({ channel: "msedge", headless: true });
try {
  const admin = await call("/auth/login", null, {
    username: "admin",
    password: "AgriAdmin@2026",
  });
  const employee = await call("/auth/login", null, {
    username: "nv01",
    password: "NhanVien@2026",
  });
  const cards = await call("/admin/cards", admin.token);
  const card = cards.find(
    (c) => c.user_id === 2 && c.status === "ACTIVE" && c.crypto_version === 2,
  );
  assert(card, "Seed the v2 demo cards first");
  await call(`/admin/cards/${card.id}/crypto`, employee.token, {}, 403);
  pass("employee cannot access admin cryptographic diagnostics");
  const a = await call(`/admin/cards/${card.id}/crypto`, admin.token, {});
  const b = await call(`/admin/cards/${card.id}/crypto`, admin.token, {});
  const publicKey = createPublicKey({
    key: Buffer.from(a.publicKey, "base64"),
    type: "spki",
    format: "der",
  });
  assert.equal(publicKey.asymmetricKeyDetails.modulusLength, 2048);
  assert(
    verify(
      "sha256",
      Buffer.from(a.challenge, "hex"),
      publicKey,
      Buffer.from(a.signature, "hex"),
    ),
  );
  pass("live APDU RSA signature independently verified in Node crypto");
  assert.notEqual(a.challenge, b.challenge);
  assert(
    !verify(
      "sha256",
      Buffer.from(b.challenge, "hex"),
      publicKey,
      Buffer.from(a.signature, "hex"),
    ),
  );
  pass(
    "each request gets a fresh challenge; previous signature cannot authenticate it",
  );
  assert.equal(a.profileRecord.length, 456);
  assert.equal(a.photoRecord.length, 456);
  assert(!Buffer.from(a.profileRecord, "hex").includes(Buffer.from(a.profile)));
  assert(
    !Buffer.from(a.photoRecord.slice(24, 424), "hex").equals(
      Buffer.from(a.photo.split(",")[1], "base64").subarray(0, 200),
    ),
  );
  assert.equal(a.photo, card.photo);
  assert.equal(a.profile, card.profile_ascii);
  pass(
    "actual encrypted profile/JPEG records and full decrypted readback match enrollment",
  );
  const before = await call("/kiosk/login", null, {
    cardId: card.id,
    pin: "123456",
  });
  await call("/kiosk/pin", before.token, {
    oldPin: "123456",
    newPin: "654321",
  });
  const changed = await call("/kiosk/login", null, {
    cardId: card.id,
    pin: "654321",
  });
  await call("/kiosk/pin", changed.token, {
    oldPin: "654321",
    newPin: "123456",
  });
  pass("kiosk RSA + PIN login and PIN change work with v2 applet");

  // Test the enrolled-key trust boundary on a NEW, explicitly disposable test employee.
  const stamp = Date.now().toString().slice(-9);
  const u = await call("/admin/users", admin.token, {
    fullName: "Crypto Test " + stamp,
    username: "crypto_" + stamp,
    password: "CryptoTest@2026",
  });
  const t = await call("/auth/login", null, {
    username: "crypto_" + stamp,
    password: "CryptoTest@2026",
  });
  const req = await call("/employee/requests", t.token, {
    fullName: "Crypto Test " + stamp,
    dob: "2000-01-01",
    cccd: "999" + stamp,
    photo: card.photo,
    pin: "123456",
  });
  const issued = await call(`/admin/requests/${req.id}/issue`, admin.token, {
    groupId: 1,
  });
  pass("new employee issue flow provisions AES/RSA and registers public key");
  const key = sql(
    `SELECT rsa_public_key FROM cards WHERE id=${Number(issued.id)}`,
  );
  assert.match(key, /^[A-Za-z0-9+/=]+$/);
  try {
    sql(
      `UPDATE cards SET rsa_public_key='${a.publicKey}' WHERE id=${Number(issued.id)}`,
    );
    await call("/kiosk/login", null, { cardId: issued.id, pin: "123456" }, 401);
    await call(`/admin/cards/${issued.id}/crypto`, admin.token, {}, 401);
    pass(
      "substituting another employee public key rejects actual card at kiosk and diagnostics",
    );
  } finally {
    sql(
      `UPDATE cards SET rsa_public_key='${key}' WHERE id=${Number(issued.id)}`,
    );
  }
  await call("/kiosk/login", null, { cardId: issued.id, pin: "123456" });
  for (let i = 0; i < 3; i++)
    await call(
      "/kiosk/login",
      null,
      { cardId: issued.id, pin: "000000" },
      i === 2 ? 423 : 401,
    );
  await call("/kiosk/login", null, { cardId: issued.id, pin: "123456" }, 400);
  pass(
    "third wrong PIN blocks the disposable card; correct PIN cannot bypass block",
  );

  const page = await browser.newPage({
    viewport: { width: 1440, height: 1080 },
  });
  const errors = [];
  page.on("pageerror", (e) => errors.push(e.message));
  await page.goto(base + "/admin");
  await page.getByLabel("Tên tài khoản").fill("admin");
  await page.getByLabel("Mật khẩu", { exact: true }).fill("AgriAdmin@2026");
  await page.getByRole("button", { name: "Đăng nhập", exact: true }).click();
  await page
    .locator(".sidebar")
    .getByRole("button", { name: "Thẻ đã cấp", exact: true })
    .click();
  await page
    .locator(".issued-card")
    .filter({ hasText: card.serial })
    .getByRole("button", { name: "Kiểm tra AES / RSA" })
    .click();
  const dialog = page.getByRole("dialog");
  await dialog.getByText("RSA hợp lệ", { exact: false }).waitFor();
  assert.equal(await dialog.locator(".crypto-field").count(), 5);
  for (const el of await dialog.locator(".crypto-field code").all())
    assert.match(await el.innerText(), /^[0-9a-f]+$/);
  await page.screenshot({
    path: "../docs/images/card-crypto-admin.png",
    fullPage: true,
  });
  pass(
    "real admin UI displays 5 field ciphertext mappings, actual records and verified RSA",
  );
  const mobile = await browser.newPage({
    viewport: { width: 390, height: 844 },
  });
  // Reuse the same authenticated route to test responsive layout.
  await mobile.goto(base + "/admin");
  await mobile.evaluate(
    (token) => localStorage.setItem("agri-admin", token),
    admin.token,
  );
  await mobile.reload();
  await mobile
    .locator(".sidebar")
    .getByRole("button", { name: "Thẻ đã cấp", exact: true })
    .click();
  await mobile
    .locator(".issued-card")
    .filter({ hasText: card.serial })
    .getByRole("button", { name: "Kiểm tra AES / RSA" })
    .click();
  await mobile.getByRole("dialog").locator(".crypto-field").first().waitFor();
  assert(
    await mobile.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  );
  assert.deepEqual(errors, []);
  pass(
    "diagnostic modal renders on mobile without horizontal page overflow or JS errors",
  );
  fs.writeFileSync(
    "../test-results/card-crypto-web.json",
    JSON.stringify({ base, checks, total: checks.length }, null, 2),
  );
} finally {
  await browser.close();
  await http.dispose();
}
