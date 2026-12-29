export const routes = location.pathname.startsWith("/admin")
  ? "admin"
  : location.pathname.startsWith("/employee")
    ? "employee"
    : location.pathname.startsWith("/kiosk")
      ? "kiosk"
      : "landing";

export let authToken =
  routes === "kiosk"
    ? sessionStorage.getItem("agri-kiosk")
    : localStorage.getItem("agri-" + routes);

export function setAuthToken(token) {
  authToken = token;
}

export async function api(path, method = "GET", body) {
  const res = await fetch("/api" + path, {
    method,
    headers: {
      "Content-Type": "application/json",
      ...(authToken ? { Authorization: "Bearer " + authToken } : {}),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });

  let data;
  try {
    data = await res.json();
  } catch {
    throw Error("Máy chủ chưa sẵn sàng. Vui lòng thử lại.");
  }

  if (!res.ok) {
    if (
      res.status === 401 &&
      authToken &&
      !path.includes("login") &&
      !path.endsWith("/pin")
    ) {
      window.dispatchEvent(new Event("sessionexpired"));
    }
    throw Error(data.error || "Không thể thực hiện thao tác");
  }
  return data;
}
