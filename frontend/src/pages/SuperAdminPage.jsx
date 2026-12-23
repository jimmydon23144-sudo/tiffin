import React, { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api } from "../api/client.js";

const CANADIAN_CITIES = [
  { label: "Toronto, ON (EST)", value: "43.6532,-79.3832,America/Toronto" },
  { label: "Brampton, ON (EST)", value: "43.7315,-79.7624,America/Toronto" },
  { label: "Mississauga, ON (EST)", value: "43.5890,-79.6441,America/Toronto" },
  { label: "Surrey / Vancouver, BC (PST)", value: "49.1913,-122.8490,America/Vancouver" },
  { label: "Calgary, AB (MST)", value: "51.0447,-114.0719,America/Edmonton" },
  { label: "Edmonton, AB (MST)", value: "53.5461,-113.4938,America/Edmonton" },
  { label: "Ottawa, ON (EST)", value: "45.4215,-75.6972,America/Toronto" },
  { label: "Montreal, QC (EST)", value: "45.5017,-73.5673,America/Toronto" },
];

function toSlug(val) {
  return val
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 50);
}

export default function SuperAdminPage() {
  const [authed, setAuthed] = useState(false);
  const [loading, setLoading] = useState(true);
  const [stores, setStores] = useState([]);
  const [toast, setToast] = useState(null);
  const [createdInfo, setCreatedInfo] = useState(null);

  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");

  const [name, setName] = useState("");
  const [slug, setSlug] = useState("");
  const [slugEdited, setSlugEdited] = useState(false);
  const [tagline, setTagline] = useState("");
  const [phone, setPhone] = useState("");
  const [whatsappNumber, setWhatsappNumber] = useState("");
  const [interacEmail, setInteracEmail] = useState("");
  const [address, setAddress] = useState("");
  const [cityPreset, setCityPreset] = useState("43.6532,-79.3832,America/Toronto");
  const [mealMode, setMealMode] = useState("LUNCH_DINNER");
  const [orderCutoffTime, setOrderCutoffTime] = useState("20:00");
  const [color, setColor] = useState("#D95D24");
  const [adminName, setAdminName] = useState("");
  const [adminEmail, setAdminEmail] = useState("");
  const [adminPassword, setAdminPassword] = useState("");

  function notify(msg, type = "info") {
    setToast({ msg, type });
    setTimeout(() => setToast(null), 3500);
  }

  async function checkSession() {
    try {
      const res = await api.get("/api/super-admin/session");
      setAuthed(Boolean(res.authenticated));
      if (res.authenticated) await loadStores();
    } catch (_) {
      setAuthed(false);
    } finally {
      setLoading(false);
    }
  }

  async function loadStores() {
    try {
      const res = await api.get("/api/super-admin/tenants");
      setStores(res.stores || []);
    } catch (err) {
      notify(err.message, "error");
    }
  }

  useEffect(() => {
    checkSession();
  }, []);

  async function handleLogin(e) {
    e.preventDefault();
    try {
      await api.post("/api/super-admin/login", { email, password });
      setAuthed(true);
      notify("Signed in as Super Admin!", "success");
      loadStores();
    } catch (err) {
      notify(err.message, "error");
    }
  }

  async function handleCreateStore(e) {
    e.preventDefault();
    const [latStr, lngStr, tz] = cityPreset.split(",");
    try {
      const res = await api.post("/api/super-admin/tenants", {
        name: name.trim(),
        slug: slug.trim(),
        tagline: tagline.trim(),
        phone: phone.trim(),
        whatsappNumber: (whatsappNumber || phone).trim(),
        interacEmail: (interacEmail || adminEmail).trim(),
        kitchenAddress: address.trim(),
        kitchenLat: parseFloat(latStr),
        kitchenLng: parseFloat(lngStr),
        timezone: tz || "America/Toronto",
        currencySymbol: "$",
        mealMode,
        orderCutoffTime,
        accentColor: color,
        adminName: adminName.trim(),
        adminEmail: adminEmail.trim(),
        adminPassword,
        seedStarterMenu: true,
      });
      setCreatedInfo(res);
      notify(`Created store /${res.tenant.slug}!`, "success");
      setName("");
      setSlug("");
      setSlugEdited(false);
      loadStores();
    } catch (err) {
      notify(err.message, "error");
    }
  }

  const previewSlug = slug || "service-name";

  return (
    <>
      <header className="topbar">
        <div className="container topbar-inner">
          <div className="brand">
            <Link to="/" className="btn btn-secondary btn-xs">&larr; Platform</Link>
            <div className="brand-mark">SA</div>
            <div>
              <div className="brand-title">TiffinHub Super Admin</div>
              <div className="brand-sub">Platform Owner · Create &amp; Manage All Tiffin Stores</div>
            </div>
          </div>
          <div className="nav-links">
            <Link to="/" className="btn btn-secondary btn-sm">Public Showcase</Link>
            {authed && (
              <button
                className="btn btn-secondary btn-sm"
                onClick={async () => {
                  await api.post("/api/super-admin/logout", {});
                  setAuthed(false);
                }}
              >
                Sign Out
              </button>
            )}
          </div>
        </div>
      </header>

      {loading ? (
        <div className="container" style={{ paddingTop: 40 }}>Loading...</div>
      ) : !authed ? (
        <section className="container" style={{ padding: "56px 20px" }}>
          <div className="card" style={{ maxWidth: 440, margin: "0 auto", padding: 30 }}>
            <span className="badge badge-canada" style={{ marginBottom: 10 }}>🍁 Super Admin Access</span>
            <h2 style={{ margin: "0 0 6px", fontFamily: "var(--font-display)" }}>Sign in to Super Admin</h2>
            <p className="muted" style={{ margin: "0 0 18px", fontSize: "0.9rem" }}>
              Provision new tiffin client websites (<code>/&lt;service-name&gt;</code> &amp; <code>/&lt;service-name&gt;/admin</code>) and manage all stores.
            </p>
            <form className="form-grid" onSubmit={handleLogin}>
              <div className="field"><label>Super Admin Email</label><input type="email" required value={email} onChange={(e) => setEmail(e.target.value)} /></div>
              <div className="field"><label>Password</label><input type="password" required value={password} onChange={(e) => setPassword(e.target.value)} /></div>
              <button
                type="button"
                className="btn btn-secondary btn-xs"
                onClick={() => {
                  setEmail("superadmin@tiffinhub.ca");
                  setPassword("super123");
                }}
              >
                Fill Super Admin Credentials
              </button>
              <button type="submit" className="btn btn-primary" style={{ padding: 12 }}>Sign In to Super Admin &rarr;</button>
            </form>
          </div>
        </section>
      ) : (
        <main className="container" style={{ padding: "28px 22px 70px" }}>
          <div className="grid grid-2" style={{ gridTemplateColumns: "1.1fr 0.9fr", alignItems: "start" }}>
            <div className="card" style={{ padding: 26 }}>
              <span className="badge badge-canada" style={{ marginBottom: 8 }}>+ Provision Client Store</span>
              <h2 style={{ margin: "0 0 4px", fontFamily: "var(--font-display)" }}>Create New Tiffin Service</h2>
              <p className="muted" style={{ margin: "0 0 18px", fontSize: "0.88rem" }}>
                Generates <strong>/{previewSlug}</strong> (storefront) and <strong>/{previewSlug}/admin</strong> (kitchen admin).
              </p>
              <form className="form-grid" onSubmit={handleCreateStore}>
                <div className="form-row-2">
                  <div className="field">
                    <label>Tiffin Service Name *</label>
                    <input
                      required
                      value={name}
                      placeholder="e.g. Maple Spice Kitchen"
                      onChange={(e) => {
                        const v = e.target.value;
                        setName(v);
                        if (!slugEdited) setSlug(toSlug(v));
                      }}
                    />
                  </div>
                  <div className="field">
                    <label>Store URL Slug (/{previewSlug}) *</label>
                    <input
                      required
                      value={slug}
                      placeholder="maple-spice"
                      onChange={(e) => {
                        setSlugEdited(true);
                        setSlug(toSlug(e.target.value));
                      }}
                    />
                  </div>
                </div>

                <div className="form-row-2">
                  <div className="field">
                    <label>Meal Structure</label>
                    <select value={mealMode} onChange={(e) => setMealMode(e.target.value)}>
                      <option value="LUNCH_DINNER">Lunch &amp; Dinner (2 Tiffins / Day)</option>
                      <option value="SINGLE">Single Common Tiffin / Day</option>
                    </select>
                  </div>
                  <div className="field">
                    <label>Same-Day Order Cutoff Time</label>
                    <input type="time" value={orderCutoffTime} onChange={(e) => setOrderCutoffTime(e.target.value)} />
                  </div>
                </div>

                <div className="form-row-2">
                  <div className="field"><label>Canadian City Hub</label><select value={cityPreset} onChange={(e) => setCityPreset(e.target.value)}>{CANADIAN_CITIES.map((c) => <option key={c.label} value={c.value}>{c.label}</option>)}</select></div>
                  <div className="field"><label>Kitchen Street Address *</label><input required value={address} onChange={(e) => setAddress(e.target.value)} placeholder="120 Queen St W, Brampton, ON" /></div>
                </div>

                <div className="form-row-2">
                  <div className="field"><label>Tagline</label><input value={tagline} onChange={(e) => setTagline(e.target.value)} placeholder="Fresh Homestyle Tiffins" /></div>
                  <div className="field"><label>Phone / WhatsApp Number</label><input value={phone} onChange={(e) => { setPhone(e.target.value); if (!whatsappNumber) setWhatsappNumber(e.target.value); }} placeholder="+1 (905) 555-0199" /></div>
                </div>

                <div className="form-row-2">
                  <div className="field"><label>Interac e-Transfer Email</label><input type="email" value={interacEmail} onChange={(e) => setInteracEmail(e.target.value)} placeholder="pay@kitchen.ca" /></div>
                  <div className="field"><label>Theme Color</label><input type="color" value={color} onChange={(e) => setColor(e.target.value)} style={{ width: 64, height: 42, padding: 3 }} /></div>
                </div>

                <div className="form-row-2">
                  <div className="field"><label>Client Admin Name *</label><input required value={adminName} onChange={(e) => setAdminName(e.target.value)} placeholder="Simran Kaur" /></div>
                  <div className="field"><label>Client Admin Email *</label><input type="email" required value={adminEmail} onChange={(e) => setAdminEmail(e.target.value)} placeholder="owner@maplespice.ca" /></div>
                </div>

                <div className="form-row-2">
                  <div className="field"><label>Client Admin Password *</label><input type="password" minLength={4} required value={adminPassword} onChange={(e) => setAdminPassword(e.target.value)} /></div>
                  <div className="field" style={{ display: "flex", alignItems: "end" }}>
                    <button type="submit" className="btn btn-primary" style={{ width: "100%", padding: 12 }}>Create Tiffin Store &rarr;</button>
                  </div>
                </div>
              </form>
            </div>

            <div className="card" style={{ padding: 24 }}>
              <h2 style={{ margin: "0 0 12px", fontFamily: "var(--font-display)" }}>All Provisioned Stores ({stores.length})</h2>
              <div style={{ display: "grid", gap: 12 }}>
                {stores.map(({ tenant: t, storefrontUrl, adminUrl, adminEmail: aEmail }) => (
                  <div key={t.id} className="card" style={{ padding: 14, boxShadow: "none", background: t.active ? "#fff" : "#f7f4ef" }}>
                    <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: 8 }}>
                      <div>
                        <strong>{t.name}</strong>
                        <div className="muted" style={{ fontSize: "0.78rem" }}>
                          /{t.slug} · {t.mealMode === "SINGLE" ? "1 Common Tiffin/day" : "Lunch & Dinner"} · Cutoff {t.orderCutoffTime}
                        </div>
                        <div className="muted" style={{ fontSize: "0.76rem" }}>Admin: {aEmail} · {t.customerCount} customers</div>
                      </div>
                      <span className={`badge ${t.active ? "badge-veg" : "badge-cancelled"}`}>{t.active ? "Active" : "Paused"}</span>
                    </div>
                    <div style={{ display: "flex", gap: 8, marginTop: 10, flexWrap: "wrap" }}>
                      <Link to={storefrontUrl} className="btn btn-primary btn-xs" style={{ background: t.accentColor }}>Storefront</Link>
                      <Link to={adminUrl} className="btn btn-secondary btn-xs">Client Admin</Link>
                      <button
                        className="btn btn-secondary btn-xs"
                        onClick={async () => {
                          await api.patch(`/api/super-admin/tenants/${t.id}/status`, { active: !t.active });
                          notify(`${t.name} ${!t.active ? "activated" : "paused"}`, "success");
                          loadStores();
                        }}
                      >
                        {t.active ? "Pause Store" : "Activate Store"}
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </main>
      )}

      {createdInfo && (
        <div className="modal-backdrop">
          <div className="modal-card">
            <span className="badge badge-veg" style={{ marginBottom: 10 }}>Store Created</span>
            <h2 style={{ margin: "0 0 8px", fontFamily: "var(--font-display)" }}>{createdInfo.tenant.name} is Ready!</h2>
            <div className="card" style={{ background: "var(--surface-alt)", marginBottom: 16, padding: 14 }}>
              <div className="muted" style={{ fontSize: "0.82rem" }}>Customer Storefront URL</div>
              <div style={{ fontWeight: 700, marginBottom: 8 }}>{window.location.origin}{createdInfo.storefrontUrl}</div>
              <div className="muted" style={{ fontSize: "0.82rem" }}>Kitchen Admin URL</div>
              <div style={{ fontWeight: 700 }}>{window.location.origin}{createdInfo.adminUrl}</div>
            </div>
            <div style={{ display: "flex", gap: 10 }}>
              <Link to={createdInfo.storefrontUrl} className="btn btn-secondary" style={{ flex: 1 }}>Open Storefront</Link>
              <Link to={createdInfo.adminUrl} className="btn btn-primary" style={{ flex: 1 }}>Open Client Admin</Link>
              <button className="btn btn-dark" onClick={() => setCreatedInfo(null)}>Close</button>
            </div>
          </div>
        </div>
      )}

      {toast && <div className={`toast ${toast.type}`}>{toast.msg}</div>}
    </>
  );
}
