import AddressField from "../AddressField.jsx";
import {CustomerPayments} from "./Payments.jsx";
import React, { useEffect, useState } from "react";
import { Link, useParams, useNavigate, useLocation } from "react-router-dom";
import { api, applyTenantTheme, fmtMoney, getMondayISO, shiftDaysISO } from "../api/client.js";

function whatsappLink(number, text) {
  const digits = (number || "").replace(/\D/g, "");
  if (!digits) return null;
  return `https://wa.me/${digits}?text=${encodeURIComponent(text)}`;
}

function shortDate(date) {
  return date && new Date(date+"T12:00:00").toLocaleDateString("en-CA", {month:"short", day:"numeric"});
}

function CartQuantity({entry, change}) {
  const name = entry.item?.title || entry.addon.name;
  return <div className="qty-control">
    <button aria-label={"Decrease "+name} onClick={()=>change(-1)}>−</button>
    <span>{entry.quantity}</span>
    <button disabled={entry.quantity>=50} aria-label={"Increase "+name} onClick={()=>change(1)}>+</button>
  </div>;
}

function MealExtras({entry, options, slot, price, curr, change, addMeal}) {
  if (!options.length) return null;
  const selected = Object.values(entry?.extras || {});
  const count = selected.reduce((n, x)=>n+x.quantity,0);
  return <details className="meal-extras">
    <summary>
      {count ? `${count} extra${count===1?"":"s"} for ${slot}` : `Add extras to ${slot}`}
    </summary>
    {!entry ? <button className="btn btn-secondary btn-sm" onClick={addMeal}>Add {slot} first · {fmtMoney(price, curr)}</button>
      : entry.quantity>1 && <p>Extra quantities are for all {entry.quantity} boxes combined.</p>}
    {options.map(addon=>{
      const extra = entry?.extras?.[addon.id];
      return <div className="extra-row" key={addon.id}>
        <div>{addon.name}<small>{fmtMoney(addon.price,curr)} · {addon.unitLabel}</small></div>
        {extra ? <CartQuantity entry={extra} change={delta=>change(addon,delta)}/> :
          <button disabled={!entry} className="btn btn-secondary btn-sm" aria-label={"Add "+addon.name+" to "+slot} onClick={()=>change(addon,1)}>+ Add</button>}
      </div>;
    })}
  </details>;
}

function AccountDialog({children, close}) {
  const ref = React.useRef(null);
  useEffect(()=>{
    const dialog = ref.current;
    dialog.showModal();
    return ()=>dialog.close();
  },[]);
  return <dialog ref={ref} aria-label="Customer account" className="modal-card" onCancel={close}>{children}</dialog>;
}

export default function StorefrontPage() {
  const { slug } = useParams();
  const [tenant, setTenant] = useState(null);
  const [customer, setCustomer] = useState(null);
  const [notFound, setNotFound] = useState(false);
  const [tab, setTab] = useState("menu");
  const [weekStart, setWeekStart] = useState(getMondayISO());
  const [weekEnd, setWeekEnd] = useState("");
  const [days, setDays] = useState([]);
  const [addons, setAddons] = useState([]);
  const [specials, setSpecials] = useState([]);
  const [todayOrderOpen, setTodayOrderOpen] = useState(true);
  const [dayFilter, setDayFilter] = useState("all");

  const navigate = useNavigate();
  const location = useLocation();
  const review = !!location.state?.review;
  const [placing, setPlacing] = useState(false);
  const menuY = React.useRef(null);

  function showReview(open) {
    if (open) {
      menuY.current = window.scrollY;
      navigate(location.pathname, {state:{review:true}});
    } else if (menuY.current != null) {
      navigate(-1);
    } else {
      navigate(location.pathname, {replace:true});
    }
  }

  useEffect(()=>{
    if (!review && menuY.current == null) return;
    const frame = requestAnimationFrame(()=>window.scrollTo(0, review ? 0 : menuY.current));
    return ()=>cancelAnimationFrame(frame);
  },[review]);

  useEffect(()=>{ window.scrollTo(0,0); },[tab]);
  const [cart, setCart] = useState({}); // key: "m_<id>" or "s_<id>" -> { type, item, dayName, date, quantity }
  const [notes, setNotes] = useState("");
  const [paymentMethod, setPaymentMethod] = useState("INTERAC");
  const [paymentScreenshot, setPaymentScreenshot] = useState("");
  const [paymentNote, setPaymentNote] = useState("");
  const [cashReqNote, setCashReqNote] = useState("");

  const [myOrders, setMyOrders] = useState([]);
  const [scheduledItems, setScheduledItems] = useState([]);
  const [toast, setToast] = useState(null);

  const [authModal, setAuthModal] = useState(null);
  const [loginEmail, setLoginEmail] = useState("");
  const [loginPassword, setLoginPassword] = useState("");
  const [regForm, setRegForm] = useState({ name: "", phone: "", email: "", password: "", address: "", landmark: "" });
  const [profileForm, setProfileForm] = useState({ name: "", phone: "", email: "", address: "", landmark: "" });

  function notify(msg, type = "info") {
    setToast({ msg, type });
    setTimeout(() => setToast(null), 3800);
  }

  async function loadInfo() {
    try {
      const info = await api.get(`/api/t/${slug}/info`);
      setTenant(info.tenant);
      setCustomer(info.customer);
      setTodayOrderOpen(Boolean(info.todayOrderOpen));
      if (info.customer) {
        setProfileForm({
          name: info.customer.name || "",
          phone: info.customer.phone || "",
          email: info.customer.email || "",
          address: info.customer.address || "",
          landmark: info.customer.landmark || "",
          addressSource: info.customer.addressSource,
        });
      }
      applyTenantTheme(info.tenant.accentColor);
      setWeekStart(info.currentWeekStart);
      await loadMenu(info.currentWeekStart);
    } catch (_) {
      setNotFound(true);
    }
  }

  async function loadMenu(wk) {
    const res = await api.get(`/api/t/${slug}/menu?weekStart=${wk}`);
    setWeekStart(res.weekStart);
    setWeekEnd(res.weekEnd);
    setDays(res.days || []);
    const first = res.days?.find(d=>d.canOrder && d.meals.length);
    setDayFilter(first?.dayOfWeek ?? "all");
    setAddons(res.addons || []);
    setSpecials(res.specials || []);
    setTodayOrderOpen(Boolean(res.todayOrderOpen));
  }

  async function loadOrders() {
    if (!customer) return;
    try {
      const res = await api.get(`/api/t/${slug}/orders`);
      setMyOrders(res.orders || []);
      setScheduledItems(res.scheduledItems || []);
    } catch (err) {
      notify(err.message, "error");
    }
  }

  useEffect(() => {
    loadInfo();
  }, [slug]);

  useEffect(() => {
    if (tab === "orders" && customer) loadOrders();
  }, [tab, customer]);

  function updateMealCart(meal, day, delta) {
    if (!day.canOrder) {
      notify(day.isPast ? "Cannot order from past days" : `Today's order cutoff (${tenant.orderCutoffTime}) has passed`, "error");
      return;
    }
    const key = `m_${meal.id}`;
    setCart((prev) => {
      const curr = prev[key]?.quantity || 0;
      const next = Math.min(50, curr + delta);
      const copy = { ...prev };
      if (next <= 0) delete copy[key];
      else copy[key] = { ...prev[key], type: "menu", item: meal, dayName: day.dayName, date: day.date, quantity: next };
      return copy;
    });
  }

  function updateSpecialCart(sp, delta) {
    if (!sp.canOrder) {
      notify(`Today's order cutoff (${tenant.orderCutoffTime}) has passed`, "error");
      return;
    }
    const key = `s_${sp.id}`;
    setCart((prev) => {
      const curr = prev[key]?.quantity || 0;
      const next = Math.min(50, curr + delta);
      const copy = { ...prev };
      if (next <= 0) delete copy[key];
      else copy[key] = { ...prev[key], type: "special", item: sp, dayName: "Special", date: sp.specialDate, quantity: next };
      return copy;
    });
  }

  function updateExtra(key, addon, delta) {
    setCart(prev=>{
      const meal = prev[key];
      if (!meal) return prev;
      const extras = {...meal.extras};
      const quantity = Math.min(50, (extras[addon.id]?.quantity || 0) + delta);
      if (quantity <= 0) delete extras[addon.id];
      else extras[addon.id] = {addon, quantity};
      return {...prev, [key]:{...meal, extras}};
    });
  }

  function quickSelect(maxDayIdx) {
    const next = { ...cart };
    let count = 0;
    for (const d of days) {
      if (d.dayOfWeek <= maxDayIdx && d.canOrder) {
        const meal = d.meals.find((m) => m.mealSlot === "Lunch" || m.mealSlot === "Tiffin") || d.meals[0];
        if (meal) {
          const key = `m_${meal.id}`;
          next[key] = { ...next[key], type: "menu", item: meal, dayName: d.dayName, date: d.date, quantity: Math.max(1, next[key]?.quantity || 1) };
          count++;
        }
      }
    }
    setCart(next);
    if (count) notify(`Added ${count} available day(s) to your box!`, "success");
    else notify("No open days left in this range (past/cutoff days skipped)", "error");
  }

  function handleScreenshotFile(e) {
    const file = e.target.files?.[0];
    if (!file) return;
    setPaymentScreenshot("");
    if (file.size > 2_500_000) {
      notify("Screenshot must be under 2.5 MB", "error");
      return;
    }
    const reader = new FileReader();
    reader.onload = () => setPaymentScreenshot(String(reader.result || ""));
    reader.readAsDataURL(file);
  }

  async function requestCashApproval() {
    if (!customer) {
      setAuthModal("login");
      return;
    }
    try {
      const res = await api.post(`/api/t/${slug}/cash-request`, { note: cashReqNote });
      setCustomer(res.customer);
      notify("Cash request submitted! Please also message the kitchen on WhatsApp for quick approval.", "success");
    } catch (err) {
      notify(err.message, "error");
    }
  }

  async function placeOrder() {
    const entries = Object.values(cart);
    if (!entries.length) {
      notify("Select at least one day meal or special first", "error");
      return;
    }
    if (!customer) {
      setAuthModal("register");
      notify("Please sign in or register to complete your order");
      return;
    }
    if (paymentMethod === "INTERAC" && !paymentScreenshot) {
      notify("Please upload your Interac e-Transfer screenshot before placing the order", "error");
      return;
    }
    if (paymentMethod === "CASH" && customer.cashApprovalStatus !== "APPROVED") {
      notify("Cash payment requires kitchen admin approval first", "error");
      return;
    }

    if (placing) return;
    setPlacing(true);
    try {
      const res = await api.post(`/api/t/${slug}/orders`, {
        notes,
        paymentMethod,
        paymentScreenshot: paymentMethod === "INTERAC" ? paymentScreenshot : null,
        paymentNote,
        items: entries.map(e=>({
          [e.type==="special" ? "specialItemId" : "menuItemId"]:e.item.id,
          quantity:e.quantity,
          addons:Object.values(e.extras || {}).map(({addon,quantity})=>({addonId:addon.id,quantity}))
        })),
      });
      setCart({});
      
      setNotes("");
      setPaymentScreenshot("");
      setPaymentNote("");
      notify(
        `Order #${res.orderId} submitted (${res.paymentStatus.replace(/_/g, " ")})!`,
        "success"
      );
      if (review) navigate(location.pathname, {replace:true});
      setTab("orders");
    } catch (err) {
      notify(err.message, "error");
    } finally {
      setPlacing(false);
    }
  }

  async function handleLogin(e) {
    e.preventDefault();
    try {
      const res = await api.post(`/api/t/${slug}/auth/login`, { email: loginEmail, password: loginPassword });
      setCustomer(res.customer);
      setProfileForm(res.customer);
      setAuthModal(null);
      setToast(null);
      if(tab!=="payments" && tab!=="profile") notify(`Welcome back, ${res.customer.name}!`, "success");
    } catch (err) {
      notify(err.message, "error");
    }
  }

  async function handleRegister(e) {
    e.preventDefault();
    try {
      const res = await api.post(`/api/t/${slug}/auth/register`, regForm);
      setCustomer(res.customer);
      setProfileForm(res.customer);
      setAuthModal(null);
      notify("Account created & signed in!", "success");
    } catch (err) {
      notify(err.message, "error");
    }
  }

  async function handleProfileSave(e) {
    e.preventDefault();
    try {
      const res = await api.put(`/api/t/${slug}/profile`, profileForm);
      setCustomer(res.customer);
      setProfileForm(res.customer);
      notify("Profile updated successfully!", "success");
    } catch (err) {
      notify(err.message, "error");
    }
  }

  if (notFound) {
    return (
      <div className="container" style={{ paddingTop: 40 }}>
        <div className="card">
          <h2>Tiffin Service Not Found</h2>
          <Link to="/" className="btn btn-primary">Back to TiffinHub</Link>
        </div>
      </div>
    );
  }
  if (!tenant) return <div className="container" style={{ paddingTop: 40 }}>Loading...</div>;

  const curr = tenant.currencySymbol || "$";
  const cartEntries = Object.values(cart).sort((a, b) => a.date.localeCompare(b.date));
  const addonEntries = cartEntries.flatMap(e=>Object.values(e.extras || {}));
  const itemCount = [...cartEntries,...addonEntries].reduce((n,e)=>n+e.quantity,0);
  const cartQty = cartEntries.reduce((a, e) => a + e.quantity, 0);
  const mealsTotal = cartEntries.reduce((a, e) => a + e.quantity * Number(e.item.price), 0);
  const addonsTotal = addonEntries.reduce((a, e) => a + e.quantity * Number(e.addon.price), 0);
  const cartTotal = mealsTotal + addonsTotal;
  const cartDates = new Set(cartEntries.map((c) => c.date));
  const visibleDays = dayFilter === "all" ? days : days.filter((d) => d.dayOfWeek === dayFilter);

  const waUrl = whatsappLink(
    tenant.whatsappNumber || tenant.phone,
    `Hi ${tenant.name}, I am ${customer?.name || "a customer"} (${customer?.email || ""}). I would like to request Cash payment approval for my tiffin orders.`
  );

  return (
    <>
      <header className="topbar shop-head">
        <div className="container topbar-inner">
          <Link to="/" className="back-link">← Kitchens</Link>
          <nav className="shop-tabs" aria-label="Storefront">
            {[["menu","Menu"],["orders","Orders"],["payments","Payments"],["profile","Profile"]].map(([id,label])=>
              <button key={id} className={`nav-pill ${tab===id?"active":""}`} aria-current={tab===id?"page":undefined}
                onClick={()=>{setTab(id);
                  if (review && id==="menu") showReview(false);
                  else if (review) navigate(location.pathname,{replace:true});}}>{label}</button>)}
          </nav>
          <div className="account">
            {customer ? (
              <>
                <button
                  className="btn btn-secondary btn-xs"
                  onClick={async () => {
                    await api.post(`/api/t/${slug}/auth/logout`, {});
                    setCustomer(null);
                    setPaymentScreenshot(""); setPaymentNote(""); setNotes("");
                    setMyOrders([]); setScheduledItems([]); setLoginPassword(""); setRegForm({name:"",phone:"",email:"",password:"",address:"",landmark:""});
                    notify("Signed out");
                  }}
                >
                  Sign Out
                </button>
              </>
            ) : (
              <button className="btn btn-primary btn-sm" onClick={() => setAuthModal("login")}>Sign in</button>
            )}
          </div>
        </div>
      </header>

      <main className={`container shop ${review?"review":""} ${itemCount?"has-items":""}`}>
        {tab === "menu" && (
          <>
            <section className="shop-intro">
              <h1>{tenant.name}</h1>
              <div className="shop-info">
                <span>{todayOrderOpen ? "Order today by "+tenant.orderCutoffTime : "Closed for today"} · {tenant.timezone?.split("/").pop().replaceAll("_"," ")} time</span>
                <details><summary>Kitchen details</summary>
                  <p>{tenant.description}</p>
                  <p>{tenant.kitchenAddress}</p>
                  {waUrl && <a href={whatsappLink(tenant.whatsappNumber || tenant.phone, "Hi, I have a question about your menu.")}>WhatsApp the kitchen</a>}
                  <Link to={`/${tenant.slug}/admin`}>Kitchen admin</Link>
                </details>
              </div>
            </section>
            <div className="storefront-layout">
              <div className="menu-list">
                <div className="week-switch">
                  <button className="btn btn-secondary" aria-label="Previous week" onClick={()=>loadMenu(shiftDaysISO(weekStart,-7))}>←</button>
                  <strong aria-live="polite">{shortDate(weekStart)} – {shortDate(weekEnd)}</strong>
                  <button className="btn btn-secondary" aria-label="Next week" onClick={()=>loadMenu(shiftDaysISO(weekStart,7))}>→</button>
                </div>
                <div className="day-tabs">
                  {days.map(d=><button key={d.date} aria-pressed={dayFilter===d.dayOfWeek}
                    aria-label={d.dayName+" "+shortDate(d.date)+(d.canOrder?"":", closed")}
                    className={`day-chip ${dayFilter===d.dayOfWeek?"selected":""} ${cartDates.has(d.date)?"has-cart":""} ${!d.canOrder?"closed":""}`}
                    onClick={()=>setDayFilter(d.dayOfWeek)}>
                    <small>{d.dayName.slice(0,3)}</small><strong>{Number(d.date.slice(-2))}</strong>
                  </button>)}
                </div>
                <div className="menu-actions">
                  <button aria-pressed={dayFilter==="all"} onClick={()=>setDayFilter("all")}>All days</button>
                  {specials.length>0 && <a href="#specials">Specials</a>}
                  <details><summary>Quick add</summary>
                    <div>
                      <p>One meal per available day, starting with lunch if offered.</p>
                      <button className="btn btn-secondary" onClick={e=>{quickSelect(4); e.currentTarget.closest("details").open=false;}}>Mon – Fri</button>
                      <button className="btn btn-secondary" onClick={e=>{quickSelect(6); e.currentTarget.closest("details").open=false;}}>Mon – Sun</button>
                    </div>
                  </details>
                </div>
                {visibleDays.map((day) => (
                  <div key={day.dayOfWeek} className="day-section" style={!day.canOrder ? { opacity: 0.72, background: "#faf7f2" } : undefined}>
                    <div className="day-section-header">
                      <div>
                        <strong style={{ fontSize: "1.08rem" }}>{day.dayName}</strong>
                        <span className="muted" style={{ marginLeft: 8, fontSize: "0.86rem" }}>{shortDate(day.date)}</span>
                      </div>
                      {day.isPast ? (
                        <span className="badge badge-cancelled">Past Date (Closed)</span>
                      ) : day.cutoffPassed ? (
                        <span className="badge badge-pending">Cutoff ({tenant.orderCutoffTime}) Passed</span>
                      ) : day.isToday ? (
                        <span className="badge badge-out_for_delivery">Today · Open till {tenant.orderCutoffTime}</span>
                      ) : null}
                    </div>
                    {day.meals.length === 0 ? (
                      <div className="muted" style={{ fontSize: "0.9rem" }}>No meals posted for {day.dayName}.</div>
                    ) : (
                      <div className="meal-cards">
                        {day.meals.map((m) => {
                          const key = `m_${m.id}`;
                          const qty = cart[key]?.quantity || 0;
                          const dietCls = m.dietType === "Non-Veg" ? "badge-nonveg" : m.dietType === "Jain" ? "badge-jain" : "badge-veg";
                          const slotText = m.mealSlot === "Dinner" ? "Dinner" : m.mealSlot === "Tiffin" ? "Daily tiffin" : "Lunch";
                          return (
                            <div key={m.id} className={`meal-card ${qty > 0 ? "in-cart" : ""}`}>
                              <div>
                                <div className="meal-card-banner">
                                  <span className={`badge ${dietCls}`}>{m.dietType}</span>
                                  <span style={{ fontSize: "0.78rem", fontWeight: 700, color: "var(--text-muted)" }}>{slotText}</span>
                                </div>
                                <div className="meal-card-body">
                                  <h4>{m.title}</h4>
                                  <p>{m.itemsDescription}</p>
                                </div>
                              </div>
                              <div className="meal-card-footer">
                                <div>
                                  <span className="price-tag">{fmtMoney(m.price, curr)}</span>
                                  <span className="price-unit">CAD</span>
                                </div>
                                {!day.canOrder ? (
                                  <span className="muted" style={{ fontSize: "0.8rem", fontWeight: 700 }}>Locked</span>
                                ) : qty > 0 ? (
                                  <div className="qty-control">
                                    <button aria-label="Decrease quantity" onClick={() => updateMealCart(m, day, -1)}>-</button>
                                    <span>{qty}</span>
                                    <button aria-label="Increase quantity" disabled={qty>=50} onClick={() => updateMealCart(m, day, 1)}>+</button>
                                  </div>
                                ) : (
                                  <button className="btn btn-primary btn-sm" disabled={qty>=50} onClick={() => updateMealCart(m, day, 1)}>+ Add</button>
                                )}
                              </div>
                              {day.canOrder && <MealExtras entry={cart[key]} options={addons}
                                curr={curr} price={m.price} slot={m.mealSlot.toLowerCase()}
                                addMeal={()=>updateMealCart(m, day, 1)} change={(addon,delta)=>updateExtra(key,addon,delta)}/>}
                            </div>
                          );
                        })}
                      </div>
                    )}
                  </div>
                ))}

                {/* CHEF'S SPECIALS SECTION */}
                {specials.length > 0 && (
                  <div id="specials" className="day-section">
                    <div className="day-section-header">
                      <div>
                        <strong style={{ fontSize: "1.08rem" }}>Chef&apos;s specials</strong>
                        <span className="muted" style={{ marginLeft: 8, fontSize: "0.85rem" }}>Limited-day special dishes posted by the kitchen</span>
                      </div>

                    </div>
                    <div className="meal-cards">
                      {specials.map((sp) => {
                        const key = `s_${sp.id}`;
                        const qty = cart[key]?.quantity || 0;
                        const dietCls = sp.dietType === "Non-Veg" ? "badge-nonveg" : sp.dietType === "Jain" ? "badge-jain" : "badge-veg";
                        return (
                          <div key={sp.id} className={`meal-card ${qty > 0 ? "in-cart" : ""}`}>
                            <div>
                              <div className="meal-card-banner">
                                <span className={`badge ${dietCls}`}>{sp.dietType}</span>
                                <span style={{ fontSize: "0.78rem", fontWeight: 700, color: "var(--accent)" }}>{shortDate(sp.specialDate)}</span>
                              </div>
                              <div className="meal-card-body">
                                <h4>{sp.title}</h4>
                                <p>{sp.description}</p>
                              </div>
                            </div>
                            <div className="meal-card-footer">
                              <div>
                                <span className="price-tag">{fmtMoney(sp.price, curr)}</span>
                                <span className="price-unit">CAD</span>
                              </div>
                              {!sp.canOrder ? (
                                <span className="badge badge-cancelled">Cutoff Passed</span>
                              ) : qty > 0 ? (
                                <div className="qty-control">
                                  <button aria-label="Decrease quantity" onClick={() => updateSpecialCart(sp, -1)}>-</button>
                                  <span>{qty}</span>
                                  <button aria-label="Increase quantity" disabled={qty>=50} onClick={() => updateSpecialCart(sp, 1)}>+</button>
                                </div>
                              ) : (
                                <button className="btn btn-primary btn-sm" disabled={qty>=50} onClick={() => updateSpecialCart(sp, 1)}>+ Add</button>
                              )}
                            </div>
                            {sp.canOrder && <MealExtras entry={cart[key]} options={addons}
                                curr={curr} price={sp.price} slot={"this special"}
                                addMeal={()=>updateSpecialCart(sp, 1)} change={(addon,delta)=>updateExtra(key,addon,delta)}/>}
                          </div>
                        );
                      })}
                    </div>
                  </div>
                )}

              </div>
              {itemCount>0 && <div className="cart-dock">
                <button className="btn btn-primary" onClick={()=>showReview(true)}>
                  <span aria-live="polite">{itemCount} {itemCount===1?"item":"items"} · {fmtMoney(cartTotal,curr)}</span>
                  Review order →
                </button>
              </div>}
              <aside className="sticky-cart card">
                <button className="back-menu btn btn-secondary" onClick={()=>showReview(false)}>← Back to menu</button>
                <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 12 }}>
                  <h3 style={{ margin: 0, fontFamily: "var(--font-display)" }}>Your order</h3>
                  <span className="badge badge-veg">{cartQty} Tiffin{cartQty === 1 ? "" : "s"}</span>
                </div>

                <div className="card" style={{ background: "var(--surface-alt)", padding: "11px 13px", marginBottom: 12, fontSize: "0.82rem", boxShadow: "none" }}>
                  {customer ? (
                    <>
                      <div><strong>Deliver to:</strong> {customer.name}</div>
                      <div className="muted">{customer.address}</div>
                      {customer.landmark && <div>{customer.landmark}</div>}
                      {!customer.addressSource && <button className="btn btn-secondary btn-sm" onClick={()=>{setTab("profile");navigate(location.pathname,{replace:true});}}>Confirm street in Profile</button>}
                      <div className="muted">{customer.phone}</div>
                    </>
                  ) : (
                    <div>Sign in to add your delivery address and choose how to pay.</div>
                  )}
                </div>

                <div className="order-lines">
                  {!cartEntries.length && <p className="muted">Add a meal, then choose extras for that meal.</p>}
                  {cartEntries.map(e=>{
                    const key = (e.type==="menu"?"m_":"s_")+e.item.id;
                    return <section key={key} className="cart-meal">
                      <div className="extra-row">
                        <div>{shortDate(e.date)} · {e.item.mealSlot || "Special"}
                          <small>{e.item.title} · {fmtMoney(e.quantity*e.item.price,curr)}</small>
                        </div>
                        <CartQuantity entry={e} change={delta=>e.type==="menu"
                          ? updateMealCart(e.item,{...e,canOrder:true},delta)
                          : updateSpecialCart(e.item,delta)}/>
                      </div>
                      {Object.values(e.extras || {}).map(a=>
                        <div key={a.addon.id} className="extra-row cart-extra">
                          <div>+ {a.addon.name}<small>{fmtMoney(a.quantity*a.addon.price,curr)}</small></div>
                          <CartQuantity entry={a} change={delta=>updateExtra(key,a.addon,delta)}/>
                        </div>)}
                    </section>;
                  })}
                </div>

                {itemCount>0 && <button className="remove" onClick={()=>{setCart({});setPaymentScreenshot("");setPaymentNote("");if(review) showReview(false);}}>Clear order</button>}
                {!cartQty ? null : !customer ?
                  <button className="btn btn-primary checkout" onClick={()=>setAuthModal("login")}>Sign in or register · {fmtMoney(cartTotal,curr)}</button> : <>
                <p><strong>Order total · {fmtMoney(cartTotal,curr)} CAD</strong></p>
                <div style={{ borderTop: "1px solid var(--border)", paddingTop: 12, marginBottom: 12 }}>
                  <label style={{ display: "block", fontSize: "0.82rem", fontWeight: 700, marginBottom: 8 }}>Payment Method</label>
                  <div style={{ display: "grid", gridTemplateColumns: "1fr 1fr", gap: 8, marginBottom: 10 }}>
                    <button
                      type="button"
                      className={`btn btn-sm ${paymentMethod === "INTERAC" ? "btn-primary" : "btn-secondary"}`}
                      onClick={() => setPaymentMethod("INTERAC")}
                    >
                      Interac e-Transfer
                    </button>
                    <button
                      type="button"
                      className={`btn btn-sm ${paymentMethod === "CASH" ? "btn-primary" : "btn-secondary"}`}
                      onClick={() => setPaymentMethod("CASH")}
                    >
                      Cash
                    </button>
                  </div>

                  {paymentMethod === "INTERAC" ? (
                    <div className="card" style={{ background: "#fdfaf5", padding: 11, boxShadow: "none", fontSize: "0.81rem" }}>
                      <div>Send Interac e-Transfer to:</div>
                      <div style={{ fontWeight: 800, margin: "3px 0 8px", wordBreak: "break-all" }}>{tenant.interacEmail || tenant.email}</div>
                      <div className="field" style={{ marginBottom: 8 }}>
                        <label style={{ fontSize: "0.78rem" }}>Payment screenshot · up to 2.5 MB</label>
                        <input type="file" accept="image/*" onChange={handleScreenshotFile} style={{ padding: 6, fontSize: "0.78rem" }} />
                      </div>
                      {paymentScreenshot && (
                        <img src={paymentScreenshot} alt="Payment screenshot preview" style={{ width: "100%", maxHeight: 110, objectFit: "cover", borderRadius: 8, marginBottom: 6, border: "1px solid var(--border)" }} />
                      )}
                      <input
                        value={paymentNote}
                        onChange={(e) => setPaymentNote(e.target.value)}
                        placeholder="Interac ref / sender name (optional)"
                        style={{ width: "100%", padding: "7px 9px", border: "1px solid var(--border)", borderRadius: 8, fontSize: "0.8rem" }}
                      />
                      <div className="muted" style={{ fontSize: "0.75rem", marginTop: 6 }}>
                        The kitchen will review your screenshot before confirming payment.
                      </div>
                    </div>
                  ) : (
                    <div className="card" style={{ background: "#fdfaf5", padding: 11, boxShadow: "none", fontSize: "0.81rem" }}>
                      {!customer ? (
                        <div>Sign in first to check or request Cash payment approval.</div>
                      ) : customer.cashApprovalStatus === "APPROVED" ? (
                        <div style={{ color: "var(--success)", fontWeight: 700 }}>
                          Cash approved. After you give cash to the kitchen or driver, enter the amount in <strong>Payments</strong> for confirmation.
                        </div>
                      ) : (
                        <>
                          <div style={{ marginBottom: 6 }}>
                            Status:{" "}
                            <span className={`badge ${customer.cashApprovalStatus === "PENDING" ? "badge-pending" : "badge-cancelled"}`}>
                              {customer.cashApprovalStatus.replace(/_/g, " ")}
                            </span>
                          </div>
                          <div className="muted" style={{ marginBottom: 8 }}>
                            Cash requires admin approval. Contact our kitchen on WhatsApp and submit a request:
                          </div>
                          {waUrl && (
                            <a href={waUrl} target="_blank" rel="noreferrer" className="btn btn-success btn-xs" style={{ width: "100%", marginBottom: 8 }}>
                              💬 WhatsApp Kitchen ({tenant.whatsappNumber || tenant.phone})
                            </a>
                          )}
                          {customer.cashApprovalStatus !== "PENDING" && (
                            <div style={{ display: "grid", gap: 6 }}>
                              <input
                                value={cashReqNote}
                                onChange={(e) => setCashReqNote(e.target.value)}
                                placeholder="Note (e.g. Will pay on Monday delivery)"
                                style={{ padding: "7px 9px", border: "1px solid var(--border)", borderRadius: 8, fontSize: "0.8rem" }}
                              />
                              <button type="button" className="btn btn-secondary btn-xs" onClick={requestCashApproval}>
                                Request Cash Payment Approval
                              </button>
                            </div>
                          )}
                        </>
                      )}
                    </div>
                  )}
                </div>

                <div className="field" style={{ marginBottom: 12 }}>
                  <label>Delivery Instructions / Buzzer</label>
                  <input value={notes} onChange={(e) => setNotes(e.target.value)} placeholder="e.g. Buzz #402, leave at concierge" />
                </div>

                <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", borderTop: "1px solid var(--border)", paddingTop: 12, marginBottom: 14 }}>
                  <div>
                    <strong>Total Payable</strong>
                    <div className="muted" style={{ fontSize: "0.75rem" }}>CAD</div>
                  </div>
                  <span style={{ fontFamily: "var(--font-display)", fontSize: "1.55rem", fontWeight: 700 }}>{fmtMoney(cartTotal, curr)}</span>
                </div>

                <button className="btn btn-primary" style={{ width: "100%", padding: 12 }} disabled={placing} onClick={placeOrder}>
                  {placing ? "Submitting…" : "Confirm order →"}
                </button></>}
              </aside>
            </div>
          </>
        )}

        {tab === "payments" && <CustomerPayments key={slug+"-"+customer?.id} tenant={tenant}
          customer={customer} setCustomer={setCustomer} signIn={()=>setAuthModal("login")}/>}
        {tab === "orders" && (
          <div style={{ margin: "24px 0 60px", display: "grid", gap: 20 }}>
            <div className="card">
              <h2 style={{ margin: "0 0 14px", fontFamily: "var(--font-display)" }}>My orders</h2>
              {customer && <button className="btn btn-secondary" style={{marginBottom:14}} onClick={()=>setTab("payments")}>View balance &amp; payments →</button>}
              {!customer ? (
                <button className="btn btn-primary btn-sm" onClick={() => setAuthModal("login")}>Sign In to View Orders</button>
              ) : myOrders.length === 0 ? (
                <div className="muted">No orders placed yet.</div>
              ) : (
                <div className="table-wrap">
                  <table>
                    <thead><tr><th>Order #</th><th>Week</th><th>Add-Ons</th><th>Total (CAD)</th><th>At checkout</th><th>Payment status</th></tr></thead>
                    <tbody>
                      {myOrders.map((o) => (
                        <tr key={o.id}>
                          <td data-label="Order #"><strong>#{o.id}</strong></td>
                          <td data-label="Week">{o.weekStart}</td>
                          <td data-label="Add-Ons">{o.addons?.length ? o.addons.map(a=>{
                            const meal = scheduledItems.find(i=>i.id===a.orderItemId);
                            return <div key={a.id}>{meal ? shortDate(meal.deliveryDate)+" · "+meal.mealSlot : "Order extra"} · {a.quantity} × {a.name}</div>;
                          }) : "—"}</td>
                          <td data-label="Total (CAD)"><strong>{fmtMoney(o.totalAmount, curr)}</strong></td>
                          <td data-label="At checkout">{o.paymentMethod}</td>
                          <td data-label="Payment Status">
                            <span className={`badge ${o.paymentStatus === "PAID" ? "badge-delivered" : o.paymentStatus === "REJECTED" ? "badge-nonveg" : "badge-pending"}`}>
                              {o.paymentStatus.replace(/_/g, " ")}
                            </span>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              )}
            </div>

            {customer && scheduledItems.length > 0 && (
              <div className="card">
                <h3 style={{ margin: "0 0 12px", fontFamily: "var(--font-display)" }}>Scheduled Daily Tiffins</h3>
                <div className="table-wrap">
                  <table>
                    <thead><tr><th>Delivery Date</th><th>Slot</th><th>Tiffin Item</th><th>Qty</th><th>Subtotal</th><th>Delivery Status</th></tr></thead>
                    <tbody>
                      {scheduledItems.map((it) => (
                        <tr key={it.id}>
                          <td data-label="Delivery Date"><strong>{it.deliveryDate}</strong></td>
                          <td data-label="Slot">{it.mealSlot}</td>
                          <td data-label="Tiffin Item"><div>{it.itemTitle}{it.addons?.map(a=><small key={a.id} className="packing-extra">+ {a.quantity} × {a.name}</small>)}</div></td>
                          <td data-label="Qty">{it.quantity}</td>
                          <td data-label="Subtotal">{fmtMoney(it.subtotal, curr)}</td>
                          <td data-label="Delivery Status"><span className={`badge badge-${it.deliveryStatus}`}>{it.deliveryStatus.replace(/_/g, " ")}</span></td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>
            )}
          </div>
        )}

        {tab === "profile" && (
          <div className="card" style={{ maxWidth: 740, margin: "24px auto 60px" }}>
            <h2 style={{ margin: "0 0 6px", fontFamily: "var(--font-display)" }}>My profile</h2>
            <p className="muted" style={{ margin: "0 0 18px" }}>Choose your street from the suggestions. Add apartment and entry details separately.</p>
            {!customer ? (
              <button className="btn btn-primary btn-sm" onClick={() => setAuthModal("login")}>Sign in</button>
            ) : (
              <form className="form-grid" onSubmit={handleProfileSave}>
                <div className="form-row-2">
                  <div className="field"><label>Full Name *</label><input required value={profileForm.name} onChange={(e) => setProfileForm({ ...profileForm, name: e.target.value })} /></div>
                  <div className="field"><label>Phone Number *</label><input required value={profileForm.phone} onChange={(e) => setProfileForm({ ...profileForm, phone: e.target.value })} /></div>
                </div>
                <div className="field"><label>Email Address *</label><input type="email" required value={profileForm.email} onChange={(e) => setProfileForm({ ...profileForm, email: e.target.value })} /></div>
                <AddressField slug={slug} kitchenAddress={tenant.kitchenAddress} form={profileForm} setForm={setProfileForm}/>
                <div className="field"><label>Buzzer / Unit / Landmark</label><input value={profileForm.landmark} onChange={(e) => setProfileForm({ ...profileForm, landmark: e.target.value })} /></div>
                <button type="submit" className="btn btn-primary" style={{ justifySelf: "end" }}>Save Profile Changes</button>
              </form>
            )}
          </div>
        )}
      </main>

      {authModal && (
        <AccountDialog close={()=>setAuthModal(null)}>
            <div style={{ display: "flex", justifyContent: "space-between", marginBottom: 14 }}>
              <div style={{ display: "flex", gap: 8 }}>
                <button className={`nav-pill ${authModal === "login" ? "active" : ""}`} onClick={() => setAuthModal("login")}>Sign In</button>
                <button className={`nav-pill ${authModal === "register" ? "active" : ""}`} onClick={() => setAuthModal("register")}>Register</button>
              </div>
              <button className="btn btn-secondary btn-xs" aria-label="Close" onClick={() => setAuthModal(null)}>&times;</button>
            </div>
            {authModal === "login" ? (
              <form className="form-grid" onSubmit={handleLogin}>
                <div className="field"><label>Email</label><input type="email" required value={loginEmail} onChange={(e) => setLoginEmail(e.target.value)} /></div>
                <div className="field"><label>Password</label><input type="password" required value={loginPassword} onChange={(e) => setLoginPassword(e.target.value)} /></div>
                {(slug === "maa-annapurna" || slug === "royal-dabba") && (
                  <button
                    type="button"
                    className="btn btn-secondary btn-xs"
                    onClick={() => {
                      setLoginEmail(slug === "maa-annapurna" ? "priya@example.com" : "maya@example.com");
                      setLoginPassword("customer123");
                    }}
                  >
                    Fill Demo Customer
                  </button>
                )}
                <button type="submit" className="btn btn-primary">Sign In</button>
              </form>
            ) : (
              <form className="form-grid" onSubmit={handleRegister}>
                <div className="form-row-2">
                  <div className="field"><label>Full Name *</label><input required value={regForm.name} onChange={(e) => setRegForm({ ...regForm, name: e.target.value })} /></div>
                  <div className="field"><label>Phone *</label><input type="tel" autoComplete="tel" required value={regForm.phone} onChange={(e) => setRegForm({ ...regForm, phone: e.target.value })} /></div>
                </div>
                <div className="form-row-2">
                  <div className="field"><label>Email *</label><input type="email" required value={regForm.email} onChange={(e) => setRegForm({ ...regForm, email: e.target.value })} /></div>
                  <div className="field"><label>Password *</label><input type="password" minLength={4} required value={regForm.password} onChange={(e) => setRegForm({ ...regForm, password: e.target.value })} /></div>
                </div>
                <AddressField slug={slug} kitchenAddress={tenant.kitchenAddress} form={regForm} setForm={setRegForm}/>
                <div className="field"><label>Unit / Buzzer / Landmark</label><input value={regForm.landmark} onChange={(e) => setRegForm({ ...regForm, landmark: e.target.value })} /></div>
                <button type="submit" className="btn btn-primary">Create Account &amp; Continue</button>
              </form>
            )}
          {toast && <p role="status">{toast.msg}</p>}
        </AccountDialog>
      )}

      {!authModal && toast && <div role="status" className={`toast ${toast.type}`}>{toast.msg}</div>}
    </>
  );
}
