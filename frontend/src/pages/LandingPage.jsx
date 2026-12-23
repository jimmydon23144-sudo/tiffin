import React, { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { api } from "../api/client.js";
import Thali from "../Thali.jsx";

function ShareHome() {
  const [status, setStatus] = useState("");
  const url = new URL("/", window.location.origin).href;
  const local = ["localhost", "127.0.0.1", "[::1]"].includes(window.location.hostname);

  async function share() {
    const title = "TiffinHub Canada";
    if (navigator.share && !local) {
      try {
        await navigator.share({title, text:"Explore local kitchens and order home-style tiffins.", url});
        return;
      } catch (err) {
        if (err.name === "AbortError") return;
      }
    }
    try {
      await navigator.clipboard.writeText(url);
      setStatus(local ? "Local link copied. It only opens on this computer." : "Homepage link copied.");
    } catch {
      setStatus(local ? "Copy this local link. It only opens on this computer." : "Copy the homepage link below.");
    }
  }

  return <div className="share-home">
    <button className="btn btn-secondary" onClick={share}>
      <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
        <circle cx="5" cy="12" r="3"/><circle cx="19" cy="5" r="3"/><circle cx="19" cy="19" r="3"/><path d="M8 11l8-5M8 13l8 5"/>
      </svg>Share
    </button>
    {status && <div className="share-note">
      <button aria-label="Close share message" onClick={()=>setStatus("")}>×</button>
      <span role="status">{status}</span>
      <input aria-label="Homepage link" readOnly onFocus={e=>e.target.select()} value={url}/>
    </div>}
  </div>;
}

const steps = [
  ["Choose a kitchen", "Search by city, compare weekly menus and check the kitchen’s local cutoff time."],
  ["Plan your meals", "Pick one day or several. Choose a daily tiffin or lunch and dinner, then add extras or chef’s specials."],
  ["Pay and follow your order", "Upload your Interac e-Transfer receipt or request cash approval. Check Orders for payment and delivery updates."]
];

function Kitchen({ kitchen: t }) {
  const location = t.kitchenAddress.split(",").slice(1).join(",").trim() || t.kitchenAddress;
  return <article className="kitchen" style={{"--ink": t.accentColor}}>
    <Link to={"/"+t.slug} className="kitchen-link">
      <div className="kitchen-line">
        <svg width="52" height="52" viewBox="0 0 52 52" fill="var(--ink)" aria-hidden="true">
          <rect width="52" height="52" rx="15" opacity=".11"/>
          <path d="M12 25v15h28V25h-4v12h-6V27h-8v10h-6V25z"/>
          {[0,1,2,3,4].map(i=><path key={i} opacity={i%2 ? .46 : 1} d={`M${13.5+i*5} 12h5l${i-1.5} 8a3 3 0 0 1-6 0z`}/>)}
        </svg>
        <div><h3>{t.name}</h3><span className="muted">{location}</span></div>
      </div>
      <p>{t.tagline}</p>
      <div className="kitchen-meta">{t.mealMode==="SINGLE" ? "One tiffin daily" : "Lunch & dinner"} · Order by {t.orderCutoffTime} local time</div>
      <strong>View menu <span>→</span></strong>
    </Link>
    <Link className="admin-link" to={"/"+t.slug+"/admin"}>Kitchen admin</Link>
  </article>;
}

export default function LandingPage() {
  const [tenants, setTenants] = useState(null);
  const [error, setError] = useState(false);
  const [query, setQuery] = useState("");
  function load() {
    setError(false);
    api.get("/api/tenants").then(res=>setTenants(res.tenants || [])).catch(()=>setError(true));
  }
  useEffect(()=>{ load(); window.scrollTo(0,0); },[]);
  const results = tenants?.filter(t=>[t.name,t.kitchenAddress,t.tagline,t.description].join(" ").toLowerCase().includes(query.toLowerCase().trim()));
  return <div className="home">
    <header className="container home-head">
      <Link to="/" className="wordmark">
        <svg width="37" height="40" viewBox="0 0 40 40" fill="none" stroke="currentColor" strokeWidth="3" aria-hidden="true">
          <rect x="4" y="10" width="32" height="26" rx="7"/><path d="M13 10V8a7 5 0 0 1 14 0v2M4 18h32M4 27h32"/>
          <rect x="16" y="14" width="8" height="17" rx="3" fill="#faf9f4"/>
        </svg>TiffinHub <small>Canada</small>
      </Link>
      <ShareHome/>
    </header>
    <main className="container">
      <section className="welcome">
        <Thali/>
        <h1>Home-style meals,<br/><em>made locally.</em></h1>
        <p>Order home-style tiffins from independent kitchens across Canada, one day or a week at a time.</p>
        <a className="btn find-link" href="#kitchens">Browse kitchens →</a>
      </section>
      <nav aria-label="Explore TiffinHub" className="home-nav">
        <a href="#how">How it works</a>
        <a href="#owners">For kitchen owners</a>
      </nav>
      <section id="how" className="overview">
        <h2>How it works</h2>
        <ol>{steps.map(([title,detail],index)=>
          <li key={title}><span aria-hidden="true">{index+1}</span>
            <div><h3>{title}</h3><p>{detail}</p></div>
          </li>)}</ol>
      </section>
      <section id="kitchens" className="directory">
        <h2>Find a kitchen</h2>
        <label className="search">
          <svg width="21" height="21" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true"><circle cx="10" cy="10" r="7"/><path d="m15 15 6 6"/></svg>
          <input type="search" aria-label="Search by city or kitchen" placeholder="Search by city or kitchen" value={query} onChange={e=>setQuery(e.target.value)}/>
        </label>
      </section>
      {error ? <button className="btn btn-secondary" onClick={load}>Couldn’t load kitchens. Try again</button>
        : !results ? <p role="status">Loading kitchens…</p>
        : !results.length ? <p role="status">{query ? <>No matches. <button className="btn btn-secondary" onClick={()=>setQuery("")}>Show all kitchens</button></> : "No kitchens are available yet."}</p>
        : <div className="grid grid-2">{results.map(t=><Kitchen key={t.id} kitchen={t}/>)}</div>}
      <section className="overview owners" id="owners">
        <h2>For kitchen owners</h2>
        <p>Each kitchen gets its own storefront link, weekly menu and private dashboard. Share your menu with customers and manage orders from your phone.</p>
        <details><summary>Menus and ordering</summary><p>Set your prices, daily cutoff and meal options. Copy last week’s menu, change availability and post specials for specific dates.</p></details>
        <details><summary>Payments and sales</summary><p>Review transfer receipts, approve cash requests and see daily orders, meal counts and seven-day sales trends.</p></details>
        <details><summary>Preparation and delivery</summary><p>See how many meals to prepare, group deliveries by meal time, plan a route and update each order as it goes out.</p></details>
        <p>Already have a kitchen? <a href="#kitchens">Find your listing</a> and select <strong>Kitchen admin</strong> to sign in.</p>
      </section>
      <footer className="home-foot">TiffinHub Canada<Link to="/admin" className="admin-link">Super admin</Link></footer>
    </main>
  </div>;
}
