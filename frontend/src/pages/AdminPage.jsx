import {directions, routeLinks} from "../routeLinks.js";
import {KitchenPayments} from "./Payments.jsx";
import React, { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { apiRequest, api, applyTenantTheme, fmtMoney, getMondayISO, shiftDaysISO } from "../api/client.js";

const DAY_NAMES = ["Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"];

function PackingExtras({items}) {
  return items?.map(a=><small key={a.id} className="packing-extra">+ {a.quantity} × {a.name}</small>);
}

function DailyExtras({items}) {
  const totals = new Map();
  for (const meal of items) {
    if (meal.deliveryStatus==="cancelled") continue;
    for (const extra of meal.addons || []) {
      const label = meal.mealSlot+" · "+extra.name;
      totals.set(label,(totals.get(label)||0)+extra.quantity);
    }
  }
  return Array.from(totals, ([label,qty])=><small className="packing-extra" key={label}>{label} × {qty}</small>);
}

function weekLabel(start,end) {
  const format = date => date && new Date(date+"T12:00:00").toLocaleDateString("en-CA", {month:"short", day:"numeric"});
  return [format(start),format(end)].join(" – ");
}

function SevenDayChart({ days, curr }) {
  if (!days || !days.length) return null;
  const width = 660, height = 260, padL = 44, padR = 58, padT = 26, padB = 42;
  const plotW = width - padL - padR, plotH = height - padT - padB;
  const maxOrders = Math.max(4, ...days.map((d) => d.orders));
  const maxRev = Math.max(20, ...days.map((d) => d.revenue));
  const stepX = plotW / days.length;
  const barW = Math.min(40, stepX * 0.44);

  const coords = days.map((d, idx) => {
    const cx = padL + stepX * idx + stepX / 2;
    const revY = padT + plotH - (d.revenue / maxRev) * plotH;
    return { cx, revY, d };
  });
  const linePts = coords.map((p) => `${p.cx.toFixed(1)},${p.revY.toFixed(1)}`).join(" ");
  const areaPts = `${coords[0].cx.toFixed(1)},${(padT + plotH).toFixed(1)} ${linePts} ${coords[coords.length - 1].cx.toFixed(1)},${(padT + plotH).toFixed(1)}`;

  return (
    <svg viewBox={`0 0 ${width} ${height}`} style={{ width: "100%", minWidth: 460, height: "auto", display: "block" }}>
      <defs>
        <linearGradient id="revAreaGrad" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#1b6b48" stopOpacity="0.24" />
          <stop offset="100%" stopColor="#1b6b48" stopOpacity="0.01" />
        </linearGradient>
      </defs>
      {[0, 1, 2, 3, 4].map((i) => {
        const y = padT + (plotH * i) / 4;
        const ordVal = Math.round(maxOrders * (1 - i / 4));
        const revVal = Math.round(maxRev * (1 - i / 4));
        return (
          <g key={i}>
            <line x1={padL} y1={y} x2={width - padR} y2={y} stroke="#ece4d8" strokeDasharray="3,3" />
            <text x={padL - 8} y={y + 4} textAnchor="end" fontSize="10" fill="#6e645b">{ordVal}</text>
            <text x={width - padR + 8} y={y + 4} textAnchor="start" fontSize="10" fill="#1b6b48">{curr}{revVal}</text>
          </g>
        );
      })}
      <polygon points={areaPts} fill="url(#revAreaGrad)" />
      {coords.map(({ cx, d }) => {
        const barH = (d.orders / maxOrders) * plotH;
        const barY = padT + plotH - barH;
        return (
          <g key={d.date}>
            <rect x={cx - barW / 2} y={barY} width={barW} height={Math.max(3, barH)} rx="7" fill={d.isToday ? "var(--accent)" : "rgba(217,93,36,0.42)"}>
              <title>{`${d.date}: ${d.orders} orders (${d.tiffins} tiffins) · ${fmtMoney(d.revenue, curr)} CAD`}</title>
            </rect>
            <text x={cx} y={Math.max(padT + 10, barY - 6)} textAnchor="middle" fontSize="11" fontWeight="700" fill="#1c1815">{d.orders}</text>
            <text x={cx} y={height - 16} textAnchor="middle" fontSize="11" fontWeight={d.isToday ? "800" : "600"} fill={d.isToday ? "var(--accent)" : "#6e645b"}>{d.shortLabel}</text>
          </g>
        );
      })}
      <polyline fill="none" stroke="#1b6b48" strokeWidth="2.8" strokeLinecap="round" strokeLinejoin="round" points={linePts} />
      {coords.map(({ cx, revY, d }) => (
        <circle key={`dot-${d.date}`} cx={cx} cy={revY} r="4.8" fill="#1b6b48" stroke="#fff" strokeWidth="2">
          <title>{`${d.date} Income: ${fmtMoney(d.revenue, curr)} CAD`}</title>
        </circle>
      ))}
    </svg>
  );
}

function RoutingOptions({plan, calculate}) {
  const road = plan.routingSource === "ROAD";
  return <section className="card" style={{padding:16, marginBottom:16}} aria-live="polite">
    <strong>{road ? "Road travel times" : "Local distance estimate"}</strong>
    {road && <div style={{marginTop:6}}>OSRM · <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noreferrer">© OpenStreetMap contributors</a></div>}
    {plan.routingSource==="COOLDOWN" && <p role="status">Wait five seconds before retrying. Showing a local estimate.</p>}
    {plan.routingSource==="UNAVAILABLE" && <p role="status">Local road server unavailable or a stop could not be reached. Showing a coordinate estimate.</p>}
    {plan.routingHost && plan.totalStops>24 ? <p>Choose a smaller meal batch for road routing, up to 24 stops.</p> :
      plan.routingHost && <>
        <p className="muted" style={{fontSize:"0.88rem",overflowWrap:"anywhere"}}>
          Uses a local OSRM road server. Times exclude live traffic.
        </p>
        <button className="btn btn-primary" style={{minHeight:44}} onClick={()=>calculate("ROAD")}>
          {road ? "Refresh road route" : "Optimize by road"}
        </button>
      </>}
  </section>;
}

function RouteSvgMap({ plan, hoveredStop, onHover }) {
  const stops = plan?.stops || [];
  if (!stops.length) {
    return <div style={{ display: "grid", placeItems: "center", height: 450 }} className="muted">No pending delivery stops for this filter.</div>;
  }
  const w = 680, h = 450, pad = 56;
  const allPts = [plan.depot, ...stops];
  const lats = allPts.map((p) => Number(p.lat));
  const lngs = allPts.map((p) => Number(p.lng));
  const minLat = Math.min(...lats), maxLat = Math.max(...lats);
  const minLng = Math.min(...lngs), maxLng = Math.max(...lngs);
  const midLat = (minLat + maxLat) / 2;
  const midLng = (minLng + maxLng) / 2;
  const lonScale = Math.cos(midLat * Math.PI / 180);
  const scale = Math.min((w - 2*pad) / Math.max(0.0001, (maxLng - minLng)*lonScale),
                         (h - 2*pad) / Math.max(0.0001, maxLat - minLat));
  const project = (lat, lng) => ({
    x: w/2 + (lng - midLng)*lonScale*scale,
    y: h/2 - (lat - midLat)*scale,
  });

  const depotPt = project(plan.depot.lat, plan.depot.lng);
  const stopPts = stops.map((s) => ({ ...s, ...project(s.lat, s.lng) }));

  return (
    <svg className="route-map-svg" viewBox={`0 0 ${w} ${h}`}>
      <defs>
        <marker id="arrow" viewBox="0 0 10 10" refX="18" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
          <path d="M 0 1 L 10 5 L 0 9 z" fill="var(--accent)" />
        </marker>
        <marker id="arrow-muted" viewBox="0 0 10 10" refX="18" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
          <path d="M 0 1 L 10 5 L 0 9 z" fill="#6e645b" />
        </marker>
      </defs>
      {[1, 2, 3, 4, 5].map((i) => (
        <g key={i}>
          <line x1={(w * i) / 6} y1={0} x2={(w * i) / 6} y2={h} stroke="#e6ddd0" />
          <line x1={0} y1={(h * i) / 6} x2={w} y2={(h * i) / 6} stroke="#e6ddd0" />
        </g>
      ))}
      {stopPts.map((sp, i) => {
        const prev = i === 0 ? depotPt : stopPts[i - 1];
        const mx = (prev.x + sp.x) / 2;
        const my = (prev.y + sp.y) / 2;
        return (
          <g key={`seg-${sp.sequence}`}>
            <line x1={prev.x} y1={prev.y} x2={sp.x} y2={sp.y} stroke="var(--accent)" strokeWidth="3.2" markerEnd="url(#arrow)" />
            <rect x={mx - 22} y={my - 9} width="44" height="18" rx="6" fill="#fff" stroke="#e7dfd3" />
            <text x={mx} y={my + 3.5} textAnchor="middle" fontSize="9.5" fontWeight="700" fill="#1c1815">{sp.distanceFromPrevKm}km</text>
          </g>
        );
      })}
      {plan.returnToDepot && stopPts.length > 0 && (
        <line x1={stopPts[stopPts.length - 1].x} y1={stopPts[stopPts.length - 1].y} x2={depotPt.x} y2={depotPt.y} stroke="#6e645b" strokeWidth="2" strokeDasharray="6,5" markerEnd="url(#arrow-muted)" />
      )}
      <g>
        <rect x={depotPt.x - 18} y={depotPt.y - 18} width="36" height="36" rx="10" fill="#191512" stroke="#fff" strokeWidth="2.5" />
        <text x={depotPt.x} y={depotPt.y + 4} textAnchor="middle" fontSize="11" fontWeight="800" fill="#fff">HUB</text>
        <text x={depotPt.x} y={depotPt.y + 32} textAnchor="middle" fontSize="10.5" fontWeight="800" fill="#191512">Kitchen Depot</text>
      </g>
      {stopPts.map((sp) => {
        const isHovered = hoveredStop?.sequence === sp.sequence;
        return (
          <g key={`pin-${sp.sequence}`} style={{ cursor: "pointer" }} onMouseEnter={() => onHover(sp)} onClick={() => onHover(sp)}>
            {isHovered && <circle cx={sp.x} cy={sp.y} r="22" fill="var(--accent-soft)" />}
            <circle cx={sp.x} cy={sp.y} r="15.5" fill={sp.allDelivered ? "#1b6b48" : "var(--accent)"} stroke="#fff" strokeWidth="2.5" />
            <text x={sp.x} y={sp.y + 4.5} textAnchor="middle" fontSize="12" fontWeight="800" fill="#fff">{sp.sequence}</text>
            <text x={sp.x} y={sp.y + 29} textAnchor="middle" fontSize="10.5" fontWeight="700" fill="#1c1815">{sp.customerName.split(" ")[0]} ({sp.totalTiffins})</text>
          </g>
        );
      })}
    </svg>
  );
}

export default function AdminPage() {
  const { slug } = useParams();
  const [tenant, setTenant] = useState(null);
  const [isAdmin, setIsAdmin] = useState(false);
  const [view, setView] = useState("analytics");
  const [toast, setToast] = useState(null);

  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");

  const [analytics, setAnalytics] = useState(null);
  const [weekStart, setWeekStart] = useState(getMondayISO());
  const [weeklyData, setWeeklyData] = useState(null);
  const [menuWeekStart, setMenuWeekStart] = useState(getMondayISO());
  const [menuData, setMenuData] = useState({ weekStart: "", weekEnd: "", mealMode: "LUNCH_DINNER", items: [], addons: [], specials: [] });
  const [menuForm, setMenuForm] = useState({ id: null, dayOfWeek: 0, mealSlot: "Lunch", title: "", itemsDescription: "", price: "", dietType: "Veg", available: true });
  const [addonForm, setAddonForm] = useState({ id: null, name: "", price: "", unitLabel: "per pc", available: true });
  const [specialForm, setSpecialForm] = useState({ id: null, specialDate: new Date().toISOString().slice(0, 10), title: "", description: "", price: "", dietType: "Veg", available: true });

  const [paymentsData, setPaymentsData] = useState({cashRequests: []});
  const [selectedAccount,setSelectedAccount]=useState(null);
  const [refreshKey,setRefreshKey]=useState(0);
  const [previewScreenshot, setPreviewScreenshot] = useState(null);

  const [routeDate, setRouteDate] = useState(new Date().toLocaleDateString("sv-SE"));
  const [routeSlot, setRouteSlot] = useState("All");
  const [returnToDepot, setReturnToDepot] = useState(true);
  const [includeDelivered, setIncludeDelivered] = useState(false);
  const [routePlan, setRoutePlan] = useState(null);
  const [hoveredStop, setHoveredStop] = useState(null);

  const [customers, setCustomers] = useState([]);
  const [settingsForm, setSettingsForm] = useState(null);

  function notify(msg, type = "info") {
    setToast({ msg, type });
    setTimeout(() => setToast(null), 2400);
  }

  useEffect(() => {
    api.get(`/api/t/${slug}/info`).then((info) => {
      setTenant(info.tenant);
      setIsAdmin(Boolean(info.isAdmin));
      setWeekStart(info.currentWeekStart);
      setMenuWeekStart(info.currentWeekStart);
      setSettingsForm(info.tenant);
      setMenuForm((f) => ({ ...f, mealSlot: info.tenant.mealMode === "SINGLE" ? "Tiffin" : "Lunch" }));
      applyTenantTheme(info.tenant.accentColor);
    }).catch((err) => notify(err.message, "error"));
  }, [slug]);

  useEffect(() => {
    if (!isAdmin) return;
    if (view === "analytics") loadAnalytics();
    if (view === "weekly") loadWeekly(weekStart);
    if (view === "menu") loadMenu(menuWeekStart);
    if (view === "cash") loadPayments();
    if (view !== "payments") setSelectedAccount(null);
    window.scrollTo(0,0);

    if (view === "customers") loadCustomers();
  }, [isAdmin, view]);

  async function loadAnalytics() {
    const res = await api.get(`/api/t/${slug}/admin/analytics`);
    setAnalytics(res);
    setRefreshKey(k=>k+1);
  }

  async function loadWeekly(wk) {
    const res = await api.get(`/api/t/${slug}/admin/weekly-tiffins?weekStart=${wk}`);
    setWeekStart(res.weekStart);
    setWeeklyData(res);
  }

  async function loadMenu(wk) {
    const res = await api.get(`/api/t/${slug}/admin/menu?weekStart=${wk}`);
    setMenuWeekStart(res.weekStart);
    setMenuData(res);
  }

  async function loadPayments() {
    try {
      setPaymentsData(await api.get(`/api/t/${slug}/admin/cash-requests`));
    } catch(err) { notify(err.message,"error"); }
  }

  const routeRequest = React.useRef(0);
  useEffect(() => {
    if (isAdmin && view === "route") loadRoute();
    return () => { routeRequest.current++; };
  }, [isAdmin, view, slug, routeDate, routeSlot, returnToDepot, includeDelivered]);

  const [routing, setRouting] = useState(false);
  async function loadRoute(mode="ESTIMATE") {
    setRouting(true);
    const request = ++routeRequest.current;
    setHoveredStop(null);
    setRoutePlan(null);
    try {
      const url = `/api/t/${slug}/admin/delivery-route?date=${routeDate}&slot=${routeSlot}&returnToDepot=${returnToDepot}&includeDelivered=${includeDelivered}`;
      const res = mode==="ESTIMATE" ? await api.get(url) :
        await apiRequest(url, {method:"POST", headers:{"X-Route-Mode":mode}});
      if (request === routeRequest.current) setRoutePlan(res);
    } catch (err) {
      if (request === routeRequest.current) notify(err.message,"error");
    } finally {
      if (request === routeRequest.current) setRouting(false);
    }
  }

  async function loadCustomers() {
    const res = await api.get(`/api/t/${slug}/admin/customers`);
    setCustomers(res.customers || []);
  }

  async function handleLogin(e) {
    e.preventDefault();
    try {
      const res = await api.post(`/api/t/${slug}/admin/login`, { email, password });
      setTenant(res.tenant);
      setSettingsForm(res.tenant);
      setIsAdmin(true);
      setView("analytics");
      
    } catch (err) {
      notify(err.message, "error");
    }
  }

  if (!tenant) return <div className="container" style={{ paddingTop: 40 }}>Loading...</div>;
  const curr = tenant.currencySymbol || "$";
  const initials = tenant.name.split(/\s+/).slice(0, 2).map((w) => w[0]?.toUpperCase() || "").join("");
  const isSingleMode = tenant.mealMode === "SINGLE";

  return (
    <>
      <header className="topbar">
        <div className="container topbar-inner">
          <div className="brand">
            <Link to="/" className="btn btn-secondary btn-xs">&larr; Hub</Link>
            <div className="brand-mark">{initials}</div>
            <div>
              <div className="brand-title">{tenant.name} · Admin</div>
              <div className="brand-sub">/{tenant.slug}/admin · Cutoff {tenant.orderCutoffTime}</div>
            </div>
          </div>
          <div className="nav-links">
            <Link to={`/${tenant.slug}`} className="btn btn-secondary btn-sm">Storefront</Link>
            {isAdmin && (
              <button
                className="btn btn-secondary btn-sm"
                onClick={async () => {
                  await api.post(`/api/t/${slug}/admin/logout`, {});
                  setIsAdmin(false);
                }}
              >
                Sign Out
              </button>
            )}
          </div>
        </div>
      </header>

      {!isAdmin ? (
        <section className="container" style={{ padding: "56px 20px" }}>
          <div className="card" style={{ maxWidth: 440, margin: "0 auto", padding: 30 }}>
            <span className="badge badge-canada" style={{ marginBottom: 10 }}>🍁 Kitchen Owner Portal</span>
            <h2 style={{ margin: "0 0 6px", fontFamily: "var(--font-display)" }}>Sign in to {tenant.name}</h2>
            <p className="muted" style={{ margin: "0 0 18px", fontSize: "0.9rem" }}>
              Manage weekly menus, add-ons, specials, Interac &amp; Cash approvals, revenue analytics, and delivery routes.
            </p>
            <form className="form-grid" onSubmit={handleLogin}>
              <div className="field"><label>Admin Email</label><input type="email" required value={email} onChange={(e) => setEmail(e.target.value)} /></div>
              <div className="field"><label>Password</label><input type="password" required value={password} onChange={(e) => setPassword(e.target.value)} /></div>
              {(slug === "maa-annapurna" || slug === "royal-dabba") && (
                <button
                  type="button"
                  className="btn btn-secondary btn-xs"
                  onClick={() => {
                    setEmail(slug === "maa-annapurna" ? "admin@maa-annapurna.com" : "admin@royal-dabba.com");
                    setPassword("admin123");
                  }}
                >
                  Fill Demo Admin Credentials
                </button>
              )}
              <button type="submit" className="btn btn-primary" style={{ padding: 12 }}>Sign In to Analytics &rarr;</button>
            </form>
          </div>
        </section>
      ) : (
        <div className="admin-shell">
          <select className="admin-switch" aria-label="Kitchen management" value={view} onChange={e=>setView(e.target.value)}>
            <option value="analytics">Analytics</option>
            <option value="payments">Payments &amp; balances</option>
            <option value="cash">Cash approvals</option>
            <option value="weekly">Weekly tiffins</option>
            <option value="route">Delivery route</option>
            <option value="menu">Menu, extras &amp; specials</option>
            <option value="customers">Customers</option>
            <option value="settings">Kitchen settings</option>
          </select>
          <aside className="admin-sidebar">
            <div className="sidebar-section-label">Operations</div>
            <button className={`sidebar-btn ${view === "analytics" ? "active" : ""}`} onClick={() => setView("analytics")}>📊 Analytics Dashboard</button>
            <button className={`sidebar-btn ${view === "payments" ? "active" : ""}`} onClick={() => setView("payments")}>💳 Payments &amp; balances</button>
            <button className={`sidebar-btn ${view === "cash" ? "active" : ""}`} onClick={() => setView("cash")}>Cash approvals</button>
            <button className={`sidebar-btn ${view === "weekly" ? "active" : ""}`} onClick={() => setView("weekly")}>🍱 Weekly Tiffins</button>
            <button className={`sidebar-btn ${view === "route" ? "active" : ""}`} onClick={() => setView("route")}>🚚 Optimum Delivery Path</button>
            <div className="sidebar-section-label">Menu &amp; Kitchen</div>
            <button className={`sidebar-btn ${view === "menu" ? "active" : ""}`} onClick={() => setView("menu")}>📋 Menu, Add-Ons &amp; Specials</button>
            <button className={`sidebar-btn ${view === "customers" ? "active" : ""}`} onClick={() => setView("customers")}>👥 Customers</button>
            <button className={`sidebar-btn ${view === "settings" ? "active" : ""}`} onClick={() => setView("settings")}>⚙️ Kitchen Settings</button>
          </aside>

          <main className="admin-main">
            {view === "analytics" && analytics && (
              <>
                <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 18, flexWrap: "wrap", gap: 10 }}>
                  <div>
                    <h1 style={{ margin: 0, fontFamily: "var(--font-display)", fontSize: "1.85rem" }}>Analytics Overview</h1>
                    <p className="muted" style={{ margin: "3px 0 0" }}>Real-time CAD performance for <strong>{analytics.today}</strong></p>
                  </div>
                  <button className="btn btn-secondary btn-sm" onClick={loadAnalytics}>↻ Refresh Analytics</button>
                </div>

                <KitchenPayments compact slug={slug} refreshKey={refreshKey} go={id=>{setSelectedAccount(id);setView("payments");}}/>
                <button className="btn btn-secondary" style={{marginBottom:18,width:"100%",minHeight:46}} onClick={()=>setView("cash")}>
                  Cash permission requests · {analytics.pendingCashRequestsCount} pending →
                </button>

                <div className="grid grid-4" style={{ marginBottom: 20 }}>
                  <div className="kpi-card">
                    <div className="kpi-top"><span className="kpi-label">Today&apos;s Revenue</span><span className="kpi-icon">$</span></div>
                    <div className="kpi-value">{fmtMoney(analytics.todayRevenue, curr)}</div>
                    <div className="kpi-sub">CAD · Avg {fmtMoney(analytics.todayOrders ? analytics.todayRevenue / analytics.todayOrders : 0, curr)} / order</div>
                  </div>
                  <div className="kpi-card">
                    <div className="kpi-top"><span className="kpi-label">Today&apos;s Orders</span><span className="kpi-icon">📦</span></div>
                    <div className="kpi-value">{analytics.todayOrders}</div>
                    <div className="kpi-sub">{analytics.todayTiffins} tiffin boxes scheduled today</div>
                  </div>
                  <div className="kpi-card">
                    <div className="kpi-top"><span className="kpi-label">Total Income (7 Days)</span><span className="kpi-icon">📈</span></div>
                    <div className="kpi-value">{fmtMoney(analytics.last7DaysIncome, curr)}</div>
                    <div className="kpi-sub">CAD · {analytics.last7DaysOrders} orders · {analytics.last7DaysTiffins} tiffins</div>
                  </div>
                  <div className="kpi-card">
                    <div className="kpi-top"><span className="kpi-label">This Week&apos;s Tiffins</span><span className="kpi-icon">🍱</span></div>
                    <div className="kpi-value">{analytics.thisWeekTiffins}</div>
                    <div className="kpi-sub">{fmtMoney(analytics.thisWeekRevenue, curr)} across {analytics.thisWeekCustomers} customers</div>
                  </div>
                </div>

                <div className="grid grid-2" style={{ gridTemplateColumns: "1.55fr 1fr", marginBottom: 20 }}>
                  <div className="card">
                    <div style={{ display: "flex", justifyContent: "space-between", marginBottom: 12, flexWrap: "wrap", gap: 8 }}>
                      <div>
                        <h3 style={{ margin: 0, fontFamily: "var(--font-display)" }}>Last 7 Days Orders &amp; Revenue</h3>
                        <div className="muted" style={{ fontSize: "0.82rem" }}>Daily order count (bars) &amp; CAD income trend (shaded line)</div>
                      </div>
                      <div style={{ display: "flex", gap: 12, fontSize: "0.78rem", fontWeight: 700 }}>
                        <span style={{ color: "var(--accent)" }}>&#9632; Orders</span>
                        <span style={{ color: "var(--success)" }}>&#9679; Revenue (CAD)</span>
                      </div>
                    </div>
                    <SevenDayChart days={analytics.last7Days} curr={curr} />
                  </div>

                  <div className="card">
                    <h3 style={{ margin: "0 0 14px", fontFamily: "var(--font-display)" }}>Today&apos;s Kitchen &amp; Dispatch</h3>
                    <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 10, marginBottom: 16 }}>
                      <div className="card" style={{ background: "var(--surface-alt)", padding: 13, boxShadow: "none" }}>
                        <div className="muted" style={{ fontSize: "0.76rem", fontWeight: 700 }}>{isSingleMode ? "🍱 TIFFINS" : "☀️ LUNCH"}</div>
                        <div style={{ fontSize: "1.6rem", fontWeight: 800 }}>
                          {isSingleMode ? (analytics.todaySlotBreakdown?.Tiffin || 0) : (analytics.todaySlotBreakdown?.Lunch || 0)}
                        </div>
                      </div>
                      <div className="card" style={{ background: "var(--surface-alt)", padding: 13, boxShadow: "none" }}>
                        <div className="muted" style={{ fontSize: "0.76rem", fontWeight: 700 }}>{isSingleMode ? "⭐ SPECIALS" : "🌙 DINNER"}</div>
                        <div style={{ fontSize: "1.6rem", fontWeight: 800 }}>
                          {isSingleMode ? (analytics.todaySlotBreakdown?.Special || 0) : (analytics.todaySlotBreakdown?.Dinner || 0)}
                        </div>
                      </div>
                    </div>
                    <div style={{ display: "grid", gap: 8, fontSize: "0.86rem" }}>
                      <div style={{ display: "flex", justifyContent: "space-between" }}><span>Pending</span><strong>{analytics.todayStatusBreakdown?.pending || 0}</strong></div>
                      <div style={{ display: "flex", justifyContent: "space-between" }}><span>Preparing</span><strong>{analytics.todayStatusBreakdown?.preparing || 0}</strong></div>
                      <div style={{ display: "flex", justifyContent: "space-between" }}><span>Out for Delivery</span><strong>{analytics.todayStatusBreakdown?.out_for_delivery || 0}</strong></div>
                      <div style={{ display: "flex", justifyContent: "space-between", color: "var(--success)" }}><span>Delivered</span><strong>{analytics.todayStatusBreakdown?.delivered || 0}</strong></div>
                    </div>
                    <div style={{ display: "flex", gap: 8, marginTop: 18, flexWrap: "wrap" }}>
                      <button className="btn btn-primary btn-sm" onClick={() => setView("route")}>Plan Optimum Path &rarr;</button>
                      <button className="btn btn-secondary btn-sm" onClick={() => setView("payments")}>Review Payments</button>
                    </div>
                  </div>
                </div>

                <div className="card">
                  <h3 style={{ margin: "0 0 12px", fontFamily: "var(--font-display)" }}>Recent Customer Bookings</h3>
                  <div className="table-wrap">
                    <table>
                      <thead><tr><th>Order #</th><th>Customer</th><th>Phone</th><th>Tiffins</th><th>Payment</th><th>Total (CAD)</th></tr></thead>
                      <tbody>
                        {analytics.recentOrders.map((o) => (
                          <tr key={o.id}>
                            <td data-label="Order #"><strong>#{o.id}</strong></td>
                            <td data-label="Customer">{o.customerName}</td>
                            <td data-label="Phone">{o.customerPhone}</td>
                            <td data-label="Tiffins">{o.tiffins}</td>
                            <td data-label="Payment">
                              <span className={`badge ${o.paymentStatus === "PAID" ? "badge-delivered" : "badge-pending"}`}>
                                {o.paymentMethod} · {o.paymentStatus.replace(/_/g, " ")}
                              </span>
                            </td>
                            <td data-label="Total (CAD)"><strong>{fmtMoney(o.totalAmount, curr)}</strong></td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </div>
              </>
            )}

            {/* PAYMENTS & CASH APPROVALS */}
            {view === "payments" && <KitchenPayments slug={slug} initialId={selectedAccount} preview={setPreviewScreenshot} notify={notify}/>}
            {view === "cash" && (
              <>
                <div className="pay-row" style={{marginBottom:18}}>
                  <div><h1 style={{margin:0,fontFamily:"var(--font-display)"}}>Cash approvals</h1>
                    <p className="muted">Choose who can order with cash. Confirm money received in Payments.</p>
                  </div>
                  <button className="btn btn-secondary" onClick={loadPayments}>Refresh</button>
                </div>

                <div className="card" style={{ marginBottom: 20 }}>
                  <h3 style={{ margin: "0 0 12px", fontFamily: "var(--font-display)" }}>Customer Cash Permission Requests</h3>
                  {paymentsData.cashRequests.length === 0 ? (
                    <div className="muted">No cash payment requests yet.</div>
                  ) : (
                    <div className="table-wrap">
                      <table>
                        <thead><tr><th>Customer</th><th>Phone / WhatsApp</th><th>Note</th><th>Status</th><th>Action</th></tr></thead>
                        <tbody>
                          {paymentsData.cashRequests.map((c) => (
                            <tr key={c.id}>
                              <td data-label="Customer"><strong>{c.name}</strong><div className="muted" style={{ fontSize: "0.78rem" }}>{c.email}</div></td>
                              <td data-label="Phone / WhatsApp">{c.phone}</td>
                              <td data-label="Note">{c.cashRequestNote || "—"}</td>
                              <td data-label="Status"><span className={`badge ${c.cashApprovalStatus === "APPROVED" ? "badge-delivered" : c.cashApprovalStatus === "REJECTED" ? "badge-nonveg" : "badge-pending"}`}>{c.cashApprovalStatus}</span></td>
                              <td data-label="Action">
                                <div style={{ display: "flex", gap: 6 }}>
                                  {["APPROVED","REJECTED"].filter(status=>status!==c.cashApprovalStatus).map(status=>
                                    <button key={status} className={"btn btn-xs "+(status==="APPROVED"?"btn-success":"btn-danger")}
                                      onClick={async()=>{
                                        try {
                                          await api.patch(`/api/t/${slug}/admin/customers/${c.id}/cash-approval`,{status});
                                          notify("Cash permission updated for "+c.name);
                                          loadPayments();
                                        } catch(e){notify(e.message,"error");}
                                      }}>{status==="APPROVED"?"Allow cash":c.cashApprovalStatus==="APPROVED"?"Revoke":"Decline"}</button>)}
                                </div>
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                </div>

              </>
            )}

            {view === "weekly" && weeklyData && (
              <>
                <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 18, flexWrap: "wrap", gap: 10 }}>
                  <div>
                    <h1 style={{ margin: 0, fontFamily: "var(--font-display)" }}>Total Week Tiffins</h1>
                    <p className="muted" style={{ margin: "3px 0 0" }}>Weekly kitchen prep quantities &amp; live delivery statuses</p>
                  </div>
                  <div className="week-tools" style={{ display: "flex", gap: 8, alignItems: "center" }}>
                    <button className="btn btn-secondary btn-sm" onClick={() => loadWeekly(shiftDaysISO(weekStart, -7))}>&larr; Prev</button>
                    <strong>{weekLabel(weeklyData.weekStart, weeklyData.weekEnd)}</strong>
                    <button className="btn btn-secondary btn-sm" onClick={() => loadWeekly(shiftDaysISO(weekStart, 7))}>Next &rarr;</button>
                  </div>
                </div>
                <div className="grid grid-3" style={{ marginBottom: 18 }}>
                  <div className="kpi-card"><div className="kpi-label">Total Week Tiffins</div><div className="kpi-value">{weeklyData.totalWeekTiffins}</div></div>
                  <div className="kpi-card"><div className="kpi-label">Total Week Revenue (CAD)</div><div className="kpi-value">{fmtMoney(weeklyData.totalWeekRevenue, curr)}</div></div>
                  <div className="kpi-card">
                    <div className="kpi-label">Peak Delivery Day</div>
                    <div className="kpi-value" style={{ fontSize: "1.45rem" }}>
                      {(() => {
                        const peak = [...weeklyData.days].sort((a, b) => b.totalTiffins - a.totalTiffins)[0];
                        return peak && peak.totalTiffins > 0 ? `${peak.dayName} (${peak.totalTiffins})` : "--";
                      })()}
                    </div>
                  </div>
                </div>
                <div className="grid grid-4" style={{ marginBottom: 20 }}>
                  {weeklyData.days.map((d) => {
                    const maxDay = Math.max(1, ...weeklyData.days.map((x) => x.totalTiffins));
                    const pct = Math.round((d.totalTiffins / maxDay) * 100);
                    return (
                      <div key={d.date} className="card" style={{ padding: 15 }}>
                        <div style={{ display: "flex", justifyContent: "space-between" }}><strong>{d.dayName.slice(0, 3)}</strong><span className="muted">{d.date.slice(5)}</span></div>
                        <div style={{ fontSize: "1.55rem", fontWeight: 800, margin: "6px 0 2px" }}>{d.totalTiffins} <span className="muted" style={{ fontSize: "0.8rem" }}>tiffins</span></div>
                        <div className="muted" style={{ fontSize: "0.8rem" }}>
                          {isSingleMode ? `Tiffins: ${d.lunchTiffins}` : `Lunch: ${d.lunchTiffins} · Dinner: ${d.dinnerTiffins}`}
                          {d.specialTiffins > 0 ? ` · Sp: ${d.specialTiffins}` : ""}
                        </div>
                        <DailyExtras items={d.items}/>
                        <div className="progress-track"><div className="progress-fill" style={{ width: `${pct}%` }} /></div>
                        <div style={{ fontSize: "0.82rem", fontWeight: 700, color: "var(--success)", marginTop: 6 }}>{fmtMoney(d.revenue, curr)} CAD</div>
                      </div>
                    );
                  })}
                </div>
                <div className="card">
                  <div className="table-wrap">
                    <table>
                      <thead><tr><th>Date</th><th>Slot</th><th>Customer</th><th>Meal</th><th>Qty</th><th>Amount</th><th>Status</th></tr></thead>
                      <tbody>
                        {weeklyData.days.flatMap((d) => d.items).map((it) => (
                          <tr key={it.id}>
                            <td data-label="Date"><strong>{it.deliveryDate}</strong></td>
                            <td data-label="Slot">{it.mealSlot}</td>
                            <td data-label="Customer"><strong>{it.customerName}</strong><div className="muted" style={{ fontSize: "0.78rem" }}>{it.customerAddress}</div></td>
                            <td data-label="Meal"><div>{it.itemTitle}<PackingExtras items={it.addons}/></div></td>
                            <td data-label="Qty">{it.quantity}</td>
                            <td data-label="Amount">{fmtMoney(it.subtotal, curr)}</td>
                            <td data-label="Status">
                              <select
                                value={it.deliveryStatus}
                                style={{ padding: "5px 8px", borderRadius: 8, border: "1px solid var(--border)" }}
                                onChange={async (e) => {
                                  await api.patch(`/api/t/${slug}/admin/order-items/status`, { ids: [it.id], status: e.target.value });
                                  notify("Status updated", "success");
                                  loadWeekly(weekStart);
                                }}
                              >
                                {["pending", "preparing", "out_for_delivery", "delivered", "cancelled"].map((s) => (
                                  <option key={s} value={s}>{s.replace(/_/g, " ")}</option>
                                ))}
                              </select>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </div>
              </>
            )}

            {/* MENU, ADD-ONS & SPECIALS MANAGER */}
            {view === "menu" && (
              <>
                <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 18, flexWrap: "wrap", gap: 10 }}>
                  <div>
                    <h1 style={{ margin: 0, fontFamily: "var(--font-display)" }}>Menu, Sub-Items &amp; Specials</h1>
                    <p className="muted" style={{ margin: "3px 0 0" }}>
                      Mode: <strong>{isSingleMode ? "1 Common Tiffin / Day" : "Lunch & Dinner (2 / Day)"}</strong> · Configure weekly menu, extra rotis/add-ons, and any-day specials
                    </p>
                  </div>
                  <div className="week-tools" style={{ display: "flex", gap: 8, alignItems: "center", flexWrap: "wrap" }}>
                    <button
                      className="btn btn-secondary btn-sm"
                      onClick={async () => {
                        const nextMode = isSingleMode ? "LUNCH_DINNER" : "SINGLE";
                        const res = await api.put(`/api/t/${slug}/admin/settings`, { mealMode: nextMode });
                        setTenant(res.tenant);
                        setSettingsForm(res.tenant);
                        setMenuForm((f) => ({ ...f, mealSlot: nextMode === "SINGLE" ? "Tiffin" : "Lunch" }));
                        notify(`Switched to ${nextMode === "SINGLE" ? "Single Common Tiffin" : "Lunch & Dinner"} mode`, "success");
                        loadMenu(menuWeekStart);
                      }}
                    >
                      Switch to {isSingleMode ? "Lunch & Dinner" : "1 Common Tiffin"}
                    </button>
                    <button className="btn btn-secondary btn-sm" onClick={() => loadMenu(shiftDaysISO(menuWeekStart, -7))}>&larr; Prev</button>
                    <strong>{weekLabel(menuData.weekStart, menuData.weekEnd)}</strong>
                    <button className="btn btn-secondary btn-sm" onClick={() => loadMenu(shiftDaysISO(menuWeekStart, 7))}>Next &rarr;</button>
                    <button
                      className="btn btn-secondary btn-sm"
                      onClick={async () => {
                        try {
                          const res = await api.post(`/api/t/${slug}/admin/menu/copy-previous`, { weekStart: menuWeekStart });
                          notify(`Copied ${res.copiedCount} meal(s)`, "success");
                          loadMenu(menuWeekStart);
                        } catch (err) { notify(err.message, "error"); }
                      }}
                    >
                      Copy Previous Week
                    </button>
                  </div>
                </div>

                {/* WEEKLY MENU SECTION */}
                <div className="grid grid-2" style={{ gridTemplateColumns: "360px 1fr", alignItems: "start", marginBottom: 24 }}>
                  <div className="card">
                    <h3 style={{ margin: "0 0 14px", fontFamily: "var(--font-display)" }}>{menuForm.id ? "Edit Weekly Meal" : "Add / Update Weekly Meal"}</h3>
                    <form
                      className="form-grid"
                      onSubmit={async (e) => {
                        e.preventDefault();
                        await api.post(`/api/t/${slug}/admin/menu`, {
                          ...menuForm,
                          weekStart: menuWeekStart,
                          price: parseFloat(menuForm.price),
                        });
                        notify("Menu item saved!", "success");
                        setMenuForm({ id: null, dayOfWeek: 0, mealSlot: isSingleMode ? "Tiffin" : "Lunch", title: "", itemsDescription: "", price: "", dietType: "Veg", available: true });
                        loadMenu(menuWeekStart);
                      }}
                    >
                      <div className="form-row-2">
                        <div className="field">
                          <label>Day</label>
                          <select value={menuForm.dayOfWeek} onChange={(e) => setMenuForm({ ...menuForm, dayOfWeek: Number(e.target.value) })}>
                            {DAY_NAMES.map((n, idx) => <option key={n} value={idx}>{n}</option>)}
                          </select>
                        </div>
                        <div className="field">
                          <label>Slot</label>
                          <select value={menuForm.mealSlot} onChange={(e) => setMenuForm({ ...menuForm, mealSlot: e.target.value })}>
                            {isSingleMode ? (
                              <option value="Tiffin">Common Tiffin</option>
                            ) : (
                              <>
                                <option value="Lunch">Lunch</option>
                                <option value="Dinner">Dinner</option>
                              </>
                            )}
                          </select>
                        </div>
                      </div>
                      <div className="field"><label>Title *</label><input required value={menuForm.title} onChange={(e) => setMenuForm({ ...menuForm, title: e.target.value })} /></div>
                      <div className="field"><label>Dishes Included *</label><textarea rows={2} required value={menuForm.itemsDescription} onChange={(e) => setMenuForm({ ...menuForm, itemsDescription: e.target.value })} /></div>
                      <div className="form-row-2">
                        <div className="field"><label>Price (CAD $) *</label><input type="number" step="0.01" min="0.5" required value={menuForm.price} onChange={(e) => setMenuForm({ ...menuForm, price: e.target.value })} /></div>
                        <div className="field">
                          <label>Diet</label>
                          <select value={menuForm.dietType} onChange={(e) => setMenuForm({ ...menuForm, dietType: e.target.value })}>
                            <option value="Veg">Veg</option>
                            <option value="Non-Veg">Non-Veg</option>
                            <option value="Jain">Jain</option>
                          </select>
                        </div>
                      </div>
                      <button type="submit" className="btn btn-primary">Save Weekly Meal</button>
                    </form>
                  </div>
                  <div className="card">
                    <h3 style={{ margin: "0 0 12px", fontFamily: "var(--font-display)" }}>Weekly Menu ({menuData.items.length})</h3>
                    <div className="table-wrap">
                      <table>
                        <thead><tr><th>Day</th><th>Slot</th><th>Meal</th><th>Price</th><th>Actions</th></tr></thead>
                        <tbody>
                          {menuData.items.map((it) => (
                            <tr key={it.id}>
                              <td data-label="Day"><strong>{DAY_NAMES[it.dayOfWeek]}</strong></td>
                              <td data-label="Slot">{it.mealSlot}</td>
                              <td data-label="Meal"><strong>{it.title}</strong><div className="muted" style={{ fontSize: "0.78rem" }}>{it.itemsDescription}</div></td>
                              <td data-label="Price">{fmtMoney(it.price, curr)}</td>
                              <td data-label="Actions">
                                <div style={{ display: "flex", gap: 6 }}>
                                  <button className="btn btn-secondary btn-xs" onClick={() => setMenuForm({ ...it })}>Edit</button>
                                  <button className="btn btn-danger btn-xs" onClick={async () => { await api.del(`/api/t/${slug}/admin/menu/${it.id}`); loadMenu(menuWeekStart); }}>Delete</button>
                                </div>
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  </div>
                </div>

                {/* SUB-ITEMS / ADD-ONS & ANY-DAY SPECIALS */}
                <div className="grid grid-2" style={{ alignItems: "start" }}>
                  <div className="card">
                    <h3 style={{ margin: "0 0 12px", fontFamily: "var(--font-display)" }}>🫓 Sub-Items / Add-Ons (Extra Roti, Rice, etc.)</h3>
                    <form
                      className="form-grid"
                      style={{ marginBottom: 16 }}
                      onSubmit={async (e) => {
                        e.preventDefault();
                        await api.post(`/api/t/${slug}/admin/addons`, { ...addonForm, price: parseFloat(addonForm.price) });
                        notify("Add-on saved!", "success");
                        setAddonForm({ id: null, name: "", price: "", unitLabel: "per pc", available: true });
                        loadMenu(menuWeekStart);
                      }}
                    >
                      <div className="form-row-2">
                        <div className="field"><label>Sub-Item Name *</label><input required placeholder="e.g. Extra Phulka Roti" value={addonForm.name} onChange={(e) => setAddonForm({ ...addonForm, name: e.target.value })} /></div>
                        <div className="field"><label>Price (CAD $) *</label><input type="number" step="0.25" min="0.25" required placeholder="1.00" value={addonForm.price} onChange={(e) => setAddonForm({ ...addonForm, price: e.target.value })} /></div>
                      </div>
                      <div className="form-row-2">
                        <div className="field"><label>Unit Label</label><input value={addonForm.unitLabel} onChange={(e) => setAddonForm({ ...addonForm, unitLabel: e.target.value })} placeholder="per pc / per bowl" /></div>
                        <div className="field" style={{ display: "flex", alignItems: "end" }}>
                          <button type="submit" className="btn btn-primary" style={{ width: "100%" }}>{addonForm.id ? "Update Sub-Item" : "+ Add Sub-Item"}</button>
                        </div>
                      </div>
                    </form>
                    <div className="table-wrap">
                      <table>
                        <thead><tr><th>Item</th><th>Price</th><th>Unit</th><th>Actions</th></tr></thead>
                        <tbody>
                          {(menuData.addons || []).map((a) => (
                            <tr key={a.id}>
                              <td data-label="Item"><strong>{a.name}</strong></td>
                              <td data-label="Price">{fmtMoney(a.price, curr)}</td>
                              <td data-label="Unit" className="muted">{a.unitLabel}</td>
                              <td data-label="Actions">
                                <div style={{ display: "flex", gap: 6 }}>
                                  <button className="btn btn-secondary btn-xs" onClick={() => setAddonForm({ ...a })}>Edit</button>
                                  <button className="btn btn-danger btn-xs" onClick={async () => { await api.del(`/api/t/${slug}/admin/addons/${a.id}`); loadMenu(menuWeekStart); }}>Del</button>
                                </div>
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  </div>

                  <div className="card">
                    <h3 style={{ margin: "0 0 12px", fontFamily: "var(--font-display)" }}>⭐ Chef&apos;s Specials (Sell on Any Specific Date)</h3>
                    <form
                      className="form-grid"
                      style={{ marginBottom: 16 }}
                      onSubmit={async (e) => {
                        e.preventDefault();
                        await api.post(`/api/t/${slug}/admin/specials`, { ...specialForm, price: parseFloat(specialForm.price) });
                        notify("Special dish posted!", "success");
                        setSpecialForm({ id: null, specialDate: new Date().toISOString().slice(0, 10), title: "", description: "", price: "", dietType: "Veg", available: true });
                        loadMenu(menuWeekStart);
                      }}
                    >
                      <div className="form-row-2">
                        <div className="field"><label>Sell Date *</label><input type="date" required value={specialForm.specialDate} onChange={(e) => setSpecialForm({ ...specialForm, specialDate: e.target.value })} /></div>
                        <div className="field"><label>Price (CAD $) *</label><input type="number" step="0.01" min="1" required placeholder="17.49" value={specialForm.price} onChange={(e) => setSpecialForm({ ...specialForm, price: e.target.value })} /></div>
                      </div>
                      <div className="field"><label>Special Dish Title *</label><input required placeholder="e.g. Sunday Undhiyu Feast" value={specialForm.title} onChange={(e) => setSpecialForm({ ...specialForm, title: e.target.value })} /></div>
                      <div className="field"><label>Description</label><input placeholder="Includes puri, jalebi, chaas..." value={specialForm.description} onChange={(e) => setSpecialForm({ ...specialForm, description: e.target.value })} /></div>
                      <div className="form-row-2">
                        <div className="field">
                          <label>Diet</label>
                          <select value={specialForm.dietType} onChange={(e) => setSpecialForm({ ...specialForm, dietType: e.target.value })}>
                            <option value="Veg">Veg</option>
                            <option value="Non-Veg">Non-Veg</option>
                            <option value="Jain">Jain</option>
                          </select>
                        </div>
                        <div className="field" style={{ display: "flex", alignItems: "end" }}>
                          <button type="submit" className="btn btn-primary" style={{ width: "100%" }}>{specialForm.id ? "Update Special" : "+ Post Special"}</button>
                        </div>
                      </div>
                    </form>
                    <div className="table-wrap">
                      <table>
                        <thead><tr><th>Date</th><th>Dish</th><th>Price</th><th>Actions</th></tr></thead>
                        <tbody>
                          {(menuData.specials || []).map((s) => (
                            <tr key={s.id}>
                              <td data-label="Date"><strong>{s.specialDate}</strong></td>
                              <td data-label="Dish"><strong>{s.title}</strong><div className="muted" style={{ fontSize: "0.78rem" }}>{s.description}</div></td>
                              <td data-label="Price">{fmtMoney(s.price, curr)}</td>
                              <td data-label="Actions">
                                <div style={{ display: "flex", gap: 6 }}>
                                  <button className="btn btn-secondary btn-xs" onClick={() => setSpecialForm({ ...s })}>Edit</button>
                                  <button className="btn btn-danger btn-xs" onClick={async () => { await api.del(`/api/t/${slug}/admin/specials/${s.id}`); loadMenu(menuWeekStart); }}>Del</button>
                                </div>
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  </div>
                </div>
              </>
            )}

            {/* OPTIMUM DELIVERY PATH */}
            {view === "route" && (
              <>
                <div style={{ display: "flex", justifyContent: "space-between", alignItems: "end", gap: 12, marginBottom: 18, flexWrap: "wrap" }}>
                  <div>
                    <h1 style={{ margin: 0, fontFamily: "var(--font-display)" }}>Optimum Delivery Path</h1>
                    <p className="muted" style={{ margin: "3px 0 0" }}>Choose a departure route for this delivery batch. Open Google Maps for driving directions.</p>
                  </div>
                  <div style={{ display: "flex", gap: 10, alignItems: "center", flexWrap: "wrap" }}>
                    <input type="date" value={routeDate} onChange={(e) => setRouteDate(e.target.value)} style={{ padding: "8px 10px", border: "1px solid var(--border)", borderRadius: 9 }} />
                    <select value={routeSlot} onChange={(e) => setRouteSlot(e.target.value)} style={{ padding: "8px 10px", border: "1px solid var(--border)", borderRadius: 9 }}>
                      <option value="All">All Meals</option>
                      {isSingleMode ? <option value="Tiffin">Daily Tiffin</option> : <><option value="Lunch">Lunch Only</option><option value="Dinner">Dinner Only</option></>}
                      <option value="Special">Specials Only</option>
                    </select>
                    <label style={{ fontSize: "0.84rem", fontWeight: 600 }}><input type="checkbox" checked={returnToDepot} onChange={(e) => setReturnToDepot(e.target.checked)} /> Return to Kitchen</label>
                    <label style={{ fontSize: "0.84rem", fontWeight: 600 }}><input type="checkbox" checked={includeDelivered} onChange={(e) => setIncludeDelivered(e.target.checked)} /> Include Delivered</label>
                    <button className="btn btn-primary btn-sm" disabled={routing} onClick={()=>loadRoute()}>Quick estimate</button>
                  </div>
                </div>

                {routing && <p role="status">Calculating delivery order…</p>}
                {routePlan?.totalStops>0 && <RoutingOptions plan={routePlan} calculate={loadRoute}/>}
                {routePlan?.unmatched?.length>0 && <section className="card address-alert">
                  <h3>Address check needed · {routePlan.unmatched.length}</h3>
                  <p>These deliveries are outside the route. Ask each customer to select their street in Profile, then optimize again.</p>
                  {routePlan.unmatched.map(stop=><div className="address-stop" key={stop.userId}>
                    <strong>{stop.customerName}</strong>
                    <p>{stop.address} {stop.landmark}</p>
                    {stop.items.map(i=><div className="pack-line" key={i.id}>
                      {i.mealSlot} · {i.quantity} × {i.itemTitle}<PackingExtras items={i.addons}/>
                    </div>)}
                    <a className="btn btn-secondary btn-sm" href={"tel:"+stop.phone.replace(/[^+0-9]/g,"")}>Call {stop.phone}</a>
                  </div>)}
                </section>}
                {routePlan?.demoLocations && <p className="address-hint">This route includes sample locations for demo customers.</p>}
                {routePlan && routePlan.totalStops===0 && <p>No matched stops for these filters.</p>}
                {routePlan?.totalStops>0 && (
                  <>
                    <div className="grid grid-4" style={{ marginBottom: 18 }}>
                      <div className="kpi-card"><div className="kpi-label">Route distance</div><div className="kpi-value">{routePlan.totalDistanceKm} km</div><div className="kpi-sub">{routePlan.checkedAt ? "Optimized for drive time" : "Estimated from coordinates"}</div></div>
                      <div className="kpi-card"><div className="kpi-label">Original distance</div><div className="kpi-value">{routePlan.naiveDistanceKm} km</div><div className="kpi-sub">Before reordering stops</div></div>
                      <div className="kpi-card"><div className="kpi-label">Estimated Time</div><div className="kpi-value">{routePlan.estimatedDurationMinutes} min</div><div className="kpi-sub">Incl. 3 min/stop drop-off</div></div>
                      <div className="kpi-card"><div className="kpi-label">Stops &amp; Tiffins</div><div className="kpi-value">{routePlan.totalStops} Stops</div><div className="kpi-sub">{routePlan.totalTiffins} tiffin boxes</div></div>
                    </div>

                    <div className="route-layout">
                      <div className="card" style={{ padding: 16 }}>
                        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 12, gap: 8, flexWrap: "wrap" }}>
                          <strong>Delivery order</strong>
                          <div style={{ display: "flex", gap: 8 }}>
                            <button
                              className="btn btn-secondary btn-xs"
                              onClick={async () => {
                                const ids = routePlan.stops.filter(s=>!s.allDelivered).flatMap(s=>s.items.filter(i=>i.deliveryStatus!=="delivered").map(i=>i.id));
                                if (!ids.length) return;
                                await api.patch(`/api/t/${slug}/admin/order-items/status`, { ids, status: "out_for_delivery" });
                                notify("Routed stops dispatched", "success");
                              }}
                            >
                              Dispatch routed stops
                            </button>
                          </div>
                        </div>
                        <div style={{display:"flex",gap:8,flexWrap:"wrap",marginBottom:12}}>
                          {routeLinks(routePlan).map(({label,url},i,links) => (
                            <a key={i} href={url} target="_blank" rel="noreferrer" className="btn btn-primary" style={{minHeight:44}}>
                              {links.length > 1 ? (i+1) + ". " : ""}Google Maps · {label} ↗
                            </a>
                          ))}
                        </div>
                        <div className="muted" style={{marginBottom:10}}>Kitchen · {routePlan.depot.address}</div>
                        <div className="route-map-wrap">
                          <RouteSvgMap plan={routePlan} hoveredStop={hoveredStop} onHover={setHoveredStop} />
                        </div>
                        <div className="muted" style={{ fontSize: "0.82rem", marginTop: 8 }}>
                          {hoveredStop
                            ? `Stop #${hoveredStop.sequence}: ${hoveredStop.customerName} · ${hoveredStop.address} · ${hoveredStop.totalTiffins} tiffin(s)`
                            : "Tap a pin to see delivery details. Lines show stop order only."}
                        </div>
                      </div>

                      <div className="card" style={{ padding: 16 }}>
                        <h3 style={{ margin: "0 0 12px", fontFamily: "var(--font-display)" }}>Delivery stops</h3>
                        <div style={{ maxHeight: 470, overflowY: "auto" }}>
                          {routePlan.stops.map((s) => (
                            <div key={s.userId} className={`stop-card ${s.allDelivered ? "delivered" : ""}`} onMouseEnter={() => setHoveredStop(s)}>
                              <div className="stop-num">{s.sequence}</div>
                              <div style={{ flex: 1 }}>
                                <div style={{ display: "flex", justifyContent: "space-between", gap: 6 }}>
                                  <strong>{s.customerName}</strong>
                                  <span className={`badge ${s.allDelivered ? "badge-delivered" : "badge-out_for_delivery"}`}>
                                    {s.allDelivered ? "Delivered" : `${s.totalTiffins} Tiffin(s)`}
                                  </span>
                                </div>
                                <div style={{ fontSize: "0.83rem", margin: "2px 0" }}>{s.address}</div>
                                {s.landmark && <strong className="pack-line">{s.landmark}</strong>}
                                <div className="muted" style={{ fontSize: "0.78rem" }}>+{s.distanceFromPrevKm} km · ETA {s.etaMinutes}m · {s.phone}</div>
                                {s.items?.map(i=><div className="pack-line" key={i.id}>
                                  {i.mealSlot} · {i.quantity} × {i.itemTitle}
                                  <PackingExtras items={i.addons}/>
                                </div>)}
                                <a href={directions(s)} target="_blank" rel="noreferrer" className="btn btn-secondary btn-sm" style={{margin:"7px 8px 0 0",minHeight:44}}>Directions ↗</a>
                                {!s.allDelivered && (
                                  <button
                                    className="btn btn-success btn-xs"
                                    style={{ marginTop: 7 }}
                                    onClick={async () => {
                                      await api.patch(`/api/t/${slug}/admin/order-items/status`, { ids: s.orderItemIds, status: "delivered" });
                                      notify("Stop marked delivered!", "success");
                                      if (routePlan.checkedAt) {
                                        setRoutePlan(current=>current===routePlan ? {...current,stops:current.stops.map(stop=>stop===s ? {...stop,allDelivered:true} : stop)} : current);
                                      } else loadRoute();
                                    }}
                                  >
                                    ✓ Mark Delivered
                                  </button>
                                )}
                              </div>
                            </div>
                          ))}
                        </div>
                      </div>
                    </div>
                  </>
                )}
              </>
            )}

            {/* CUSTOMERS */}
            {view === "customers" && (
              <div className="card">
                <h2 style={{ margin: "0 0 12px", fontFamily: "var(--font-display)" }}>Registered Customers</h2>
                <div className="table-wrap">
                  <table>
                    <thead><tr><th>Name</th><th>Email</th><th>Phone</th><th>Canadian Address</th><th>Cash Status</th><th>Total Tiffins</th></tr></thead>
                    <tbody>
                      {customers.map((c) => (
                        <tr key={c.id}>
                          <td data-label="Name"><strong>{c.name}</strong></td>
                          <td data-label="Email">{c.email}</td>
                          <td data-label="Phone">{c.phone}</td>
                          <td data-label="Canadian Address"><div>{c.address}{!c.addressSource && <small className="address-hint">Street match needed</small>}</div></td>
                          <td data-label="Cash Status"><span className={`badge ${c.cashApprovalStatus === "APPROVED" ? "badge-delivered" : c.cashApprovalStatus === "PENDING" ? "badge-pending" : "badge-cancelled"}`}>{c.cashApprovalStatus}</span></td>
                          <td data-label="Total Tiffins"><strong>{c.totalTiffins}</strong></td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            )}

            {/* SETTINGS */}
            {view === "settings" && settingsForm && (
              <div className="card" style={{ maxWidth: 760 }}>
                <h2 style={{ margin: "0 0 14px", fontFamily: "var(--font-display)" }}>Canadian Kitchen Settings</h2>
                <form
                  className="form-grid"
                  onSubmit={async (e) => {
                    e.preventDefault();
                    const res = await api.put(`/api/t/${slug}/admin/settings`, settingsForm);
                    setTenant(res.tenant);
                    setSettingsForm(res.tenant);
                    applyTenantTheme(res.tenant.accentColor);
                    notify("Settings saved!", "success");
                  }}
                >
                  <div className="form-row-2">
                    <div className="field"><label>Kitchen Name</label><input value={settingsForm.name} onChange={(e) => setSettingsForm({ ...settingsForm, name: e.target.value })} /></div>
                    <div className="field"><label>Phone</label><input value={settingsForm.phone} onChange={(e) => setSettingsForm({ ...settingsForm, phone: e.target.value })} /></div>
                  </div>
                  <div className="form-row-2">
                    <div className="field">
                      <label>Meal Structure</label>
                      <select value={settingsForm.mealMode} onChange={(e) => setSettingsForm({ ...settingsForm, mealMode: e.target.value })}>
                        <option value="LUNCH_DINNER">Lunch &amp; Dinner (2 Tiffins / Day)</option>
                        <option value="SINGLE">1 Common Tiffin / Day</option>
                      </select>
                    </div>
                    <div className="field">
                      <label>Same-Day Order Cutoff Time</label>
                      <input type="time" value={settingsForm.orderCutoffTime} onChange={(e) => setSettingsForm({ ...settingsForm, orderCutoffTime: e.target.value })} />
                    </div>
                  </div>
                  <div className="form-row-2">
                    <div className="field"><label>Interac e-Transfer Email</label><input type="email" value={settingsForm.interacEmail} onChange={(e) => setSettingsForm({ ...settingsForm, interacEmail: e.target.value })} /></div>
                    <div className="field"><label>WhatsApp Number (for Cash Requests)</label><input value={settingsForm.whatsappNumber} onChange={(e) => setSettingsForm({ ...settingsForm, whatsappNumber: e.target.value })} placeholder="+19055550142" /></div>
                  </div>
                  <div className="field">
                    <label>Kitchen Timezone</label>
                    <select value={settingsForm.timezone} onChange={(e) => setSettingsForm({ ...settingsForm, timezone: e.target.value })}>
                      <option value="America/Toronto">Eastern (Toronto / Brampton / Ottawa)</option>
                      <option value="America/Vancouver">Pacific (Vancouver / Surrey)</option>
                      <option value="America/Edmonton">Mountain (Calgary / Edmonton)</option>
                      <option value="America/Winnipeg">Central (Winnipeg)</option>
                    </select>
                  </div>
                  <div className="field"><label>Tagline</label><input value={settingsForm.tagline} onChange={(e) => setSettingsForm({ ...settingsForm, tagline: e.target.value })} /></div>
                  <div className="field"><label>Kitchen Address &amp; Postal Code</label><input value={settingsForm.kitchenAddress} onChange={(e) => setSettingsForm({ ...settingsForm, kitchenAddress: e.target.value })} /></div>
                  <div className="form-row-2">
                    <div className="field"><label>Kitchen Lat</label><input type="number" step="0.000001" value={settingsForm.kitchenLat} onChange={(e) => setSettingsForm({ ...settingsForm, kitchenLat: parseFloat(e.target.value) })} /></div>
                    <div className="field"><label>Kitchen Lng</label><input type="number" step="0.000001" value={settingsForm.kitchenLng} onChange={(e) => setSettingsForm({ ...settingsForm, kitchenLng: parseFloat(e.target.value) })} /></div>
                  </div>
                  <button type="submit" className="btn btn-primary" style={{ justifySelf: "end" }}>Save Settings</button>
                </form>
              </div>
            )}
          </main>
        </div>
      )}

      {previewScreenshot && (
        <div className="modal-backdrop" onClick={() => setPreviewScreenshot(null)}>
          <div className="modal-card" onClick={(e) => e.stopPropagation()}>
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 12 }}>
              <h3 style={{ margin: 0, fontFamily: "var(--font-display)" }}>Interac e-Transfer Screenshot</h3>
              <button className="btn btn-secondary btn-xs" onClick={() => setPreviewScreenshot(null)}>&times;</button>
            </div>
            <img src={previewScreenshot} alt="Interac proof" style={{ width: "100%", borderRadius: 12, border: "1px solid var(--border)" }} />
          </div>
        </div>
      )}

      {toast && <div className={`toast ${toast.type}`}>{toast.msg}</div>}
    </>
  );
}
