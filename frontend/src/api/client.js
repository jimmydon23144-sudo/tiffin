export async function apiRequest(url, options = {}) {
  const res = await fetch(url, {
    credentials: "include",
    headers: {
      "Content-Type": "application/json",
      ...(options.headers || {}),
    },
    ...options,
  });
  let data = {};
  try {
    data = await res.json();
  } catch (_) {
    data = {};
  }
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

export const api = {
  get: (url) => apiRequest(url, { method: "GET" }),
  post: (url, body) => apiRequest(url, { method: "POST", body: JSON.stringify(body || {}) }),
  put: (url, body) => apiRequest(url, { method: "PUT", body: JSON.stringify(body || {}) }),
  patch: (url, body) => apiRequest(url, { method: "PATCH", body: JSON.stringify(body || {}) }),
  del: (url) => apiRequest(url, { method: "DELETE" }),
};

export function fmtMoney(amount, symbol = "$") {
  const num = Number(amount || 0);
  if (symbol === "$" || symbol === "CA$") {
    return `$${num.toFixed(2)}`;
  }
  return `${symbol}${num % 1 === 0 ? num.toFixed(0) : num.toFixed(2)}`;
}

export function applyTenantTheme(accentColor) {
  if (!accentColor) return;
  document.documentElement.style.setProperty("--accent", accentColor);
  const hex = accentColor.replace("#", "");
  if (hex.length === 6) {
    const r = parseInt(hex.slice(0, 2), 16);
    const g = parseInt(hex.slice(2, 4), 16);
    const b = parseInt(hex.slice(4, 6), 16);
    if (!Number.isNaN(r)) {
      document.documentElement.style.setProperty("--accent-soft", `rgba(${r}, ${g}, ${b}, 0.13)`);
      document.documentElement.style.setProperty("--accent-glow", `rgba(${r}, ${g}, ${b}, 0.25)`);
    }
  }
}

export function getMondayISO(dateObj = new Date()) {
  const d = new Date(dateObj.getTime());
  const day = d.getDay();
  const diff = day === 0 ? -6 : 1 - day;
  d.setDate(d.getDate() + diff);
  return d.toISOString().slice(0, 10);
}

export function shiftDaysISO(isoDate, days) {
  const [y, m, d] = isoDate.split("-").map(Number);
  const dt = new Date(Date.UTC(y, m - 1, d + days));
  return dt.toISOString().slice(0, 10);
}
