import React, {useEffect, useState} from "react";
import {api, fmtMoney} from "../api/client.js";
import "./payments.css";

const money = cents => fmtMoney(cents/100);
const date = value => new Date(value.length===10 ? value+"T12:00:00" : value)
  .toLocaleDateString("en-CA",{month:"short",day:"numeric",year:"numeric"});
const method = p => p.method==="CASH" ? "Cash" : "Interac";
const sum = (values,key) => values.reduce((a,v)=>a+v[key],0);
const orderIds = p => Object.keys(p.allocations);
const keyOf = p => p.id ? "report-"+p.id : "checkout-"+orderIds(p)[0];

function Lines({bill}) {
  return <div className="bill-lines">
    {bill.items.map(i=><div key={i.id}>
      <div className="pay-row"><strong>{date(i.deliveryDate)} · {i.mealSlot}</strong>
        {i.deliveryStatus==="cancelled" ? "Cancelled" : fmtMoney(i.subtotal)}</div>
      <div>{i.quantity} × {i.itemTitle}</div>
      {i.addons?.map(a=><div key={a.id}>+ {a.quantity} × {a.name}</div>)}
    </div>)}
  </div>;
}

function Bills({account,record}) {
  return account.bills.map(b=><details key={b.id} className="pay-detail">
    <summary><div className="pay-row">
      <div><strong>Order #{b.id}</strong> · {money(b.total)}
        <small>{date(b.createdAt)} · {sum(b.items,"quantity")} {sum(b.items,"quantity")===1?"tiffin":"tiffins"}</small></div>
      <strong>{b.due ? money(b.due)+" due" : b.pending ? "In review" : b.total ? "Paid" : "Cancelled"}</strong>
    </div></summary>
    <Lines bill={b}/>
    <div className="pay-meta">{money(b.paid)} confirmed · {money(b.pending)} in review · {money(b.due)} due</div>
    {b.credit>0 && <p>Overpayment of {money(b.credit)} needs kitchen review.</p>}
    {record && b.method==="CASH" && b.due===b.total && b.due>0 &&
      !account.history.some(p=>p.allocations[b.id]) &&
      <button className="btn btn-secondary" onClick={()=>record(b)}>Record cash received · {money(b.total)}</button>}
  </details>);
}

function Activity({p, account,admin}) {
  return <details className="pay-detail">
    <summary><div className="pay-row">
      <div><strong>{method(p)} · {money(p.cents)}</strong><small>{date(p.submittedAt)} · {orderIds(p).map(id=>"#"+id).join(", ")}</small></div>
      <span className={"badge "+({PENDING:"badge-pending",APPROVED:"badge-delivered",REJECTED:"badge-nonveg"}[p.status])}>
        {{PENDING:"In review",APPROVED:"Confirmed",REJECTED:"Rejected"}[p.status]}</span>
    </div></summary>
    {p.reviewedAt && <p>Reviewed {new Date(p.reviewedAt).toLocaleString()}</p>}
    {p.note && <p>{p.note}</p>}
    {Object.entries(p.allocations).map(([id,cents])=>{
      const bill=account.bills.find(b=>String(b.id)===id);
      return <div key={id}><strong>#{id} · {money(cents)}</strong>{bill && <Lines bill={bill}/>}</div>;
    })}
    {admin && p.hasProof && <button className="btn btn-secondary" onClick={()=>admin(p)}>View receipt</button>}
  </details>;
}

function PayForm({account,tenant,onSuccess,cancel}) {
  const [mode,setMode]=useState(account.cashStatus==="APPROVED"?"CASH":"INTERAC");
  const [amount,setAmount]=useState("");
  const [proof,setProof]=useState("");
  const [error,setError]=useState("");
  const [busy,setBusy]=useState(false);
  const [requestId]=useState(()=>crypto.randomUUID());
  const [copied,setCopied]=useState(false);
  const address=tenant.interacEmail || tenant.email;
  const reader=React.useRef(null);
  useEffect(()=>()=>reader.current?.abort(),[]);
  useEffect(()=>{if(account.cashStatus!=="APPROVED")setMode("INTERAC");},[account.cashStatus]);
  const cents=Math.round(Number(amount)*100);
  const cash=mode==="CASH";
  const valid=/^\d+(\.\d{1,2})?$/.test(amount) && cents>0 && cents<=account.due;
  function upload(e) {
    reader.current?.abort();
    const file=e.target.files[0];
    setProof("");setError("");
    if(!file) return;
    if(file.size>2500000 || !["image/jpeg","image/png","image/webp"].includes(file.type)){
      setError("Choose a JPEG, PNG or WebP under 2.5 MB.");return;
    }
    reader.current=new FileReader();
    reader.current.onload=()=>setProof(reader.current.result);
    reader.current.onerror=()=>setError("Could not read this file. Try another image.");
    reader.current.readAsDataURL(file);
  }
  async function send(e) {
    e.preventDefault();
    if(!valid || busy) return;
    setBusy(true);setError("");
    try {
      await api.post("/api/t/"+tenant.slug+"/payments",{amount,method:mode,proof:cash?null:proof,requestId});
      onSuccess();
    } catch(err){ setError(err.message);setBusy(false); }
  }
  return <form className="card pay-form" onSubmit={send}>
    <div className="pay-row"><h3>Report a payment</h3><button className="btn btn-secondary btn-sm" type="button" disabled={busy} onClick={cancel}>Cancel</button></div>
    <div className="pay-switch">
      {account.cashStatus==="APPROVED" && <button type="button" aria-pressed={cash} onClick={()=>{reader.current?.abort();setProof("");setMode("CASH");setError("");}}>Cash</button>}
      <button type="button" aria-pressed={!cash} onClick={()=>setMode("INTERAC")}>Interac e-Transfer</button>
    </div>
    <div className="field"><label htmlFor="payment-amount"><strong>{cash?"Cash already given":"Amount transferred"} (CAD)</strong></label>
      <div className="pay-row">
        <input id="payment-amount" inputMode="decimal" required placeholder="0.00" value={amount} onChange={e=>setAmount(e.target.value.replace(",","."))}/>
        <button className="btn btn-secondary" type="button" onClick={()=>setAmount((account.due/100).toFixed(2))}>Full balance</button>
      </div>
    </div>
    {amount && !valid && <span role="alert">Enter $0.01 to {money(account.due)} with up to two decimals.</span>}
    {!cash && <div className="receipt-box">
      <p>Send the transfer in your banking app, then attach the receipt here.</p>
      <div className="pay-row transfer-address">
        <strong>{address}</strong>
        <button type="button" className="btn btn-secondary btn-sm" onClick={async()=>{
          try { await navigator.clipboard.writeText(address);setCopied(true); }
          catch { setError("Select the email address above to copy it."); }
        }}>{copied?"Copied":"Copy email"}</button>
      </div>
      <label className="field">Transfer receipt · up to 2.5 MB<input type="file" required accept="image/png,image/jpeg,image/webp" onChange={upload}/></label>
      {proof && <img src={proof} alt="Your receipt"/>}
    </div>}
    <p>{cash?"Report only cash you’ve handed to the kitchen or driver. ":""}The kitchen confirms payments before your balance changes. Oldest orders are paid first.</p>
    {error && <strong role="alert">{error}</strong>}
    <button disabled={!valid || busy || (!cash && !proof)} className="btn btn-primary">{busy?"Submitting…":"Submit"+(valid?" "+money(cents):"")+" for review"}</button>
  </form>;
}

export function CustomerPayments({tenant,customer,setCustomer,signIn}) {
  const [account,setAccount]=useState(null);
  const [form,setForm]=useState(false);
  const [section,setSection]=useState("Tiffins");
  const [message,setMessage]=useState("");
  const [error,setError]=useState("");
  const path="/api/t/"+tenant.slug;
  async function load(){
    setError("");
    try {
      const next=await api.get(path+"/payments");
      setAccount(next);
      setCustomer(c=>c?.id===next.id ? {...c,cashApprovalStatus:next.cashStatus} : c);
    } catch(e){setError(e.message);}
  }
  useEffect(()=>{if(customer)load();},[customer?.id,path]);
  const a=account?.id===customer?.id ? account : null;
  async function request(){
    try {
      const res=await api.post(path+"/cash-request",{});
      setCustomer(res.customer);await load();
    }catch(e){setError(e.message);}
  }
  return <div className="pay-page customer-pay">
    <div className="pay-row"><h2>Payments</h2>{customer && <button className="btn btn-secondary btn-sm" onClick={()=>{setMessage("");load();}}>Refresh</button>}</div>
    {!customer && <div className="card"><p>Sign in to see your balance, tiffins and payment history.</p><button className="btn btn-primary" onClick={signIn}>Sign in</button></div>}
    {error && <div role="alert">{error}</div>}
    {message && <div className="pay-message" role="status">{message}</div>}
    {customer && !a && !error && <p>Loading payments…</p>}
    {a && <>
      <section className="pay-hero">
        <small>Outstanding balance · CAD</small>
        <strong>{money(a.bills.reduce((total,b)=>total+Math.max(0,b.total-b.paid),0))}</strong>
        <div className="pay-row"><span>Under review <b>{money(a.pending)}</b></span><span>Left to pay <b>{money(a.due)}</b></span></div>
        {!!a.due && !form && <button className="btn" onClick={()=>{setForm(true);setMessage("");}}>{a.cashStatus==="APPROVED"?"Pay or report cash":"Pay by Interac"} →</button>}
        {!a.due && <p>{a.pending?"Waiting for kitchen confirmation. No further payment needed now.":"You’re all caught up."}</p>}
      </section>
      {!!a.credit && <p>Contact the kitchen about {money(a.credit)} in overpayments on cancelled items.</p>}
      {form && a.due>0 && <PayForm account={a} tenant={tenant} cancel={()=>setForm(false)} onSuccess={()=>{
        window.scrollTo(0,0);setForm(false);setAccount(null);setSection("History");setMessage("Payment submitted. The kitchen will review it.");load();
      }}/>}
      <div className="card pay-row">
        <div><strong>Cash permission</strong><small>{{APPROVED:"Approved for cash orders",PENDING:"Waiting for kitchen approval",NOT_REQUESTED:"Request before ordering with cash",REJECTED:"Request declined"}[a.cashStatus]}</small></div>
        {["NOT_REQUESTED","REJECTED"].includes(a.cashStatus) && <button className="btn btn-secondary btn-sm" onClick={request}>Request</button>}
      </div>
      <section className="card">
        <div className="pay-switch">{["Tiffins","History"].map(s=><button key={s} aria-pressed={section===s} onClick={()=>setSection(s)}>{s}</button>)}</div>
        {section==="Tiffins" ? <>
          {!a.bills.length && <p>No tiffin orders yet.</p>}
          <Bills account={{...a,bills:[...a.bills].sort((x,y)=>Number(!!(y.due+y.pending))-Number(!!(x.due+x.pending)))}}/>
        </> : <>
          {!a.history.length && <p>No payments submitted yet.</p>}
          {a.history.map(p=><Activity key={keyOf(p)} p={p} account={a}/>)}
        </>}
      </section>
    </>}
  </div>;
}

function BalanceSummary({accounts,open}) {
  const cash=accounts.filter(a=>a.cashOutstanding>0).sort((a,b)=>b.cashOutstanding-a.cashOutstanding);
  const pending=accounts.flatMap(a=>a.history.filter(p=>p.status==="PENDING" && p.method==="CASH"));
  return <section className="pay-hero">
    <small>Cash orders outstanding · CAD</small>
    <strong>{money(sum(cash,"cashOutstanding"))}</strong>
    <div className="pay-row"><span>{cash.length} {cash.length===1?"customer":"customers"}</span><span>{money(sum(pending,"cents"))} cash reported for review</span></div>
    {cash.length>0 && <div className="debt-list">{cash.map(a=>
      <button key={a.id} onClick={()=>open(a)}>
        <span>{a.name}<small>{a.phone}</small></span><b>{money(a.cashOutstanding)} →</b>
      </button>)}</div>}
  </section>;
}

function Review({p,a,review,receipt,busy}) {
  const [decision,setDecision]=useState("");
  return <div className="card pay-review">
    <div className="pay-row"><div><strong>{a.name}</strong><small>{a.phone} · {new Date(p.submittedAt).toLocaleString("en-CA",{month:"short",day:"numeric",hour:"numeric",minute:"2-digit"})}</small></div>
      <strong>{method(p)} · {money(p.cents)}</strong></div>
    <details className="pay-detail">
      <summary>Orders {orderIds(p).map(id=>"#"+id).join(", ")}</summary>
      {orderIds(p).map(id=><div key={id}>
        <strong>#{id} · {money(p.allocations[id])}</strong>
        <Lines bill={a.bills.find(b=>b.id===Number(id))}/>
      </div>)}
    </details>
    {p.note && <p>{p.note}</p>}
    {p.hasProof ? <button className="btn btn-secondary" onClick={()=>receipt(p)}>View Interac receipt</button> :
      p.method==="INTERAC" && <p>No receipt attached. Check the transfer directly.</p>}
    {!decision ? <div className="pay-actions">
      <button className="btn btn-success" onClick={()=>setDecision("APPROVED")}>Approve</button>
      <button className="btn btn-danger" onClick={()=>setDecision("REJECTED")}>Reject</button>
    </div> : <>
      <p>{decision==="APPROVED"?"Confirm you received":"Reject this report of"} {money(p.cents)} from {a.name}?</p>
      <div className="pay-actions">
        <button className={"btn "+(decision==="APPROVED"?"btn-success":"btn-danger")} disabled={busy} onClick={()=>review(a,p,decision)}>Confirm {decision==="APPROVED"?"receipt":"rejection"}</button>
        <button className="btn btn-secondary" onClick={()=>setDecision("")}>Cancel</button>
      </div>
    </>}
  </div>;
}

export function KitchenPayments({slug,compact=false,initialId=null,go,preview,notify,refreshKey}) {
  const [accounts,setAccounts]=useState(null);
  const [section,setSection]=useState(initialId?"Balances":"Review");
  const [query,setQuery]=useState("");
  const [error,setError]=useState("");
  const [busy,setBusy]=useState(false);
  const [selected,setSelected]=useState(initialId);
  const path="/api/t/"+slug+"/admin";
  async function load(){
    setError("");
    try { setAccounts(await api.get(path+"/balances")); }
    catch(e){setError(e.message);}
  }
  useEffect(()=>{load();},[slug,refreshKey]);
  async function receipt(p){
    try {
      const url=p.id ? "/payments/"+p.id : "/orders/"+orderIds(p)[0];
      preview((await api.get(path+url+"/proof")).proof);
    }catch(e){notify(e.message,"error");}
  }
  async function review(a,p,status) {
    if(busy)return;
    setBusy(true);
    try{
      if (p.id) await api.patch(path+"/customers/"+a.id+"/payments/"+p.id,{status});
      else await api.patch(path+"/orders/"+orderIds(p)[0]+"/payment",{status:status==="APPROVED"?"PAID":"REJECTED"});
      notify(status==="APPROVED"?"Payment confirmed":"Report rejected. Balance reopened.");
    }catch(e){notify(e.message,"error");}
    await load();setBusy(false);
  }

  if(error) return <button className="btn btn-secondary" onClick={load}>{error} · Retry</button>;
  if(!accounts) return <p>Loading balances…</p>;
  const reviews=accounts.flatMap(a=>a.history.filter(p=>p.status==="PENDING").map(p=>({a,p})))
    .sort((x,y)=>x.p.submittedAt.localeCompare(y.p.submittedAt));
  const match=a=>[a.name,a.email,a.phone].join(" ").toLowerCase().includes(query.trim().toLowerCase());
  const filtered=accounts.filter(match).sort((x,y)=>y.due-x.due);
  const active=accounts.find(a=>a.id===selected);
  const history=filtered.flatMap(a=>a.history.map(p=>({a,p}))).sort((x,y)=>y.p.submittedAt.localeCompare(x.p.submittedAt));
  const open=a=>{setSelected(a.id);setSection("Balances");setQuery("");window.scrollTo(0,0);};
  if(compact) return <div className="pay-page compact-pay">
    <BalanceSummary accounts={accounts} open={a=>go(a.id)}/>
    <button className="btn btn-secondary" onClick={()=>go(null)}>Review payments ({reviews.length}) · {money(sum(accounts,"pending"))}</button>
  </div>;
  return <div className="pay-page">
    <div className="pay-row"><h2>Payments</h2><button className="btn btn-secondary" onClick={load}>Refresh</button></div>
    {active ? <>
      <button className="btn btn-secondary" onClick={()=>setSelected(null)}>← All balances</button>
      <div className="card">
        <h3>{active.name}</h3><p>{active.phone} · {active.email}</p>
        <div className="pay-row"><strong>{money(active.due)} due</strong><span>{money(active.pending)} in review</span></div>
        {active.credit>0 && <p>{money(active.credit)} paid above current order totals. Check cancelled items.</p>}
      </div>
      {reviews.filter(r=>r.a.id===active.id).map(({a,p})=><Review key={keyOf(p)} {...{a,p,review,receipt,busy}}/>)}
      <div className="card"><h3>Tiffin orders</h3>
        <Bills account={active} record={b=>{
          if(window.confirm("Confirm you received "+money(b.total)+" in cash from "+active.name+" for order #"+b.id+"?"))
            review(active,{allocations:{[b.id]:b.total}},"APPROVED");
        }}/>
      </div>
      <div className="card"><h3>Payment history</h3>
        {active.history.map(p=><Activity p={p} account={active} key={keyOf(p)} admin={receipt}/>)}
      </div>
    </> : <>
      <BalanceSummary accounts={accounts} open={open}/>
      <div className="pay-switch">{["Review","Balances","History"].map(s=>
        <button key={s} aria-pressed={section===s} onClick={()=>{setSection(s);setQuery("");}}>
          {s}{s==="Review"?" ("+reviews.length+")":""}
        </button>)}</div>
      {section==="Review" ? <>
        {!reviews.length && <div className="card">All payment reports reviewed.</div>}
        {reviews.map(({a,p})=><Review key={keyOf(p)} {...{a,p,review,receipt,busy}}/>)}
      </> : <>
        <input type="search" className="pay-search" aria-label="Find customer" placeholder="Search by name, email or phone" value={query} onChange={e=>setQuery(e.target.value)}/>
        {section==="Balances" ? <section className="card">
          <h3>All payment methods</h3>
          <p>{money(sum(filtered,"due"))} left to pay · {money(sum(filtered,"pending"))} in review</p>
          {filtered.map(a=><button className="account-line pay-row" key={a.id} onClick={()=>open(a)}>
            <span>{a.name}<small>{a.phone}</small></span>
            <span>{money(a.due)} due →<small>{money(a.pending)} in review</small></span>
          </button>)}
          {!filtered.length && <p>No matching customers.</p>}
        </section> : <section className="card">
          {history.map(({a,p})=><div className="history-entry" key={keyOf(p)}><strong>{a.name}</strong><Activity p={p} account={a} admin={receipt}/></div>)}
          {!history.length && <p>No payments found.</p>}
        </section>}
      </>}
    </>}
  </div>;
}
