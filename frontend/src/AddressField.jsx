import React, {useEffect,useId,useRef,useState} from "react";
import {apiRequest} from "./api/client.js";

export default function AddressField({slug,form,setForm,kitchenAddress}) {
  const id=useId();
  const [manual,setManual]=useState(false);
  const [searching,setSearching]=useState(false);
  const [retry,setRetry]=useState(0);
  const [choices,setChoices]=useState([]);
  const [status,setStatus]=useState("");
  const [active,setActive]=useState(-1);
  const query=form.address.trim();
  const matched=form.addressSource==="NRCAN" || !!form.addressToken;

  const field=useRef(null);
  const [picked,setPicked]=useState("");
  const [index,setIndex]=useState(null);
  const [busy,setBusy]=useState(false);
  const [retryable,setRetryable]=useState(false);
  const hasNumber=/^\d+[a-z]?\s+/i.test(query);
  const suggest=searching && !manual && !picked;

  useEffect(()=>{
    import("./streetSearch.js").then(module=>module.loadStreets()).then(setIndex).catch(()=>setIndex(null));
  },[]);

  useEffect(()=>{
    if(!suggest && !picked) return;
    const local=suggest ? (index?.suggest(query,kitchenAddress) || []) : [];
    const checking=!!picked || (hasNumber && query.length>=6);
    setActive(-1);setChoices(local);setBusy(checking);setRetryable(false);
    setStatus(picked ? "Checking the house number…" :
      local.length ? "Suggested streets · check the city and direction" :
      checking ? "Finding addresses…" : "Type a street name, with or without a house number.");
    if(!checking)return;

    const controller=new AbortController();
    const timer=setTimeout(async()=>{
      try {
        const rows=await apiRequest("/api/t/"+slug+"/addresses",{
          method:"POST",body:JSON.stringify({query}),signal:controller.signal
        });
        if(controller.signal.aborted)return;
        const exact=picked && rows.find(row=>index?.sameStreet(row.label,picked));
        if(exact){
          setForm(f=>({...f,address:exact.label,addressToken:exact.token,addressSource:null}));
          setChoices([]);setSearching(false);setPicked("");setActive(-1);
          return;
        }
        if(picked){
          setStatus("We couldn’t confirm this house number. Edit it or choose Enter manually to keep this address.");
          return;
        }
        const list=index?.suggest(query,kitchenAddress,rows) ?? rows;
        setChoices(list);setActive(-1);
        setStatus(rows.length ? "Select your address. Check the city and direction." :
          list.length ? "Did you mean one of these streets?" : "Add the city and check the spelling, or enter manually.");
      } catch {
        if(controller.signal.aborted)return;
        setRetryable(true);
        setStatus("Address check unavailable. Retry or enter manually.");
      } finally {
        if(!controller.signal.aborted)setBusy(false);
      }
    },picked ? 0 : 520);
    return ()=>{controller.abort();clearTimeout(timer);};
  },[slug,query,suggest,retry,index,picked,kitchenAddress,setForm]);

  useEffect(()=>{
    field.current?.setCustomValidity(!manual && !matched && query && !hasNumber ? "Add the house number at the start or enter manually." : picked ? (busy ? "Checking the house number…" : "Check the number or choose Enter manually.") : suggest?"Choose an address or select Enter manually.":"");
  },[suggest,manual,matched,query,hasNumber,picked,busy]);

  function select(choice){
    setChoices([]);setActive(-1);setSearching(false);setRetryable(false);setBusy(false);
    if(choice.token){
      setForm(f=>({...f,address:choice.label,addressToken:choice.token,addressSource:null}));
      setPicked("");
    } else if(choice.house){
      setForm(f=>({...f,address:choice.label,addressToken:null,addressSource:null}));
      setPicked(choice.label);setStatus("Checking the house number…");setBusy(true);
    } else {
      setForm(f=>({...f,address:" "+choice.label,addressToken:null,addressSource:null}));
      setSearching(false);setPicked("");setStatus("");setBusy(false);
      field.current.focus();
      requestAnimationFrame(()=>field.current?.setSelectionRange(0,0));
    }
  }

  function change(address) {
    setForm(f=>({...f,address,addressToken:null,addressSource:null}));
    setPicked("");setChoices([]);setActive(-1);setSearching(!manual);
    if(address.trim()===query)setRetry(n=>n+1);
  }
  function toggle(){
    setPicked("");setActive(-1);
    if(manual || (!picked && !searching && query && hasNumber)){
      setManual(false);setSearching(true);setRetry(n=>n+1);
    } else {
      setManual(true);setSearching(false);setChoices([]);setBusy(false);
      setForm(f=>({...f,addressToken:null,addressSource:null}));
    }
  }
  function keys(e) {
    if (!choices.length) return;
    let next=active;
    if(e.key==="ArrowDown")next=(active+1)%choices.length;
    else if(e.key==="ArrowUp")next=active<=0?choices.length-1:active-1;
    else if(e.key==="Enter" && active>=0){e.preventDefault();select(choices[active]);return;}
    else if(e.key==="Escape"){e.preventDefault();setChoices([]);setStatus("Edit your address to search again.");return;}
    else return;
    e.preventDefault();setActive(next);
    document.getElementById(id+"-"+next)?.scrollIntoView({block:"nearest"});
  }
  const action=picked || (!manual && !hasNumber) ? "Enter manually" : manual ? "Search again" : !searching && query ? (matched ? "Search again" : "Find address") : "Enter manually";
  return <div className="field address-picker">
    <label htmlFor={id}>Street address and city *</label>
    <input id={id} role="combobox" aria-autocomplete="list" aria-expanded={suggest && choices.length>0}
      aria-controls={id+"-matches"} aria-describedby={id+"-help"}
      aria-activedescendant={active>=0?id+"-"+active:undefined}
      ref={field}
      autoComplete={manual?"street-address":"off"} required maxLength={manual?500:180}
      placeholder="100 Queen St W, Toronto, ON" value={form.address}
      onChange={e=>change(e.target.value)} onKeyDown={keys}/>
    <div id={id+"-help"} className="address-hint" role="status">
      {suggest || picked ? status : matched ? "✓ Street address confirmed" :
        manual ? "Include your postal code. The kitchen will need to confirm this address before routing." :
        query && !hasNumber ? "Add your house number at the start of the street." :
        query ? "Choose a street match to include this address in delivery planning." :
        "Add your unit or buzzer separately below."}
    </div>
    <div id={id+"-matches"} role="listbox" aria-label="Canadian street matches" aria-busy={busy} hidden={!suggest || !choices.length}>
      {choices.map((choice,i)=><button key={choice.token||choice.label} type="button" role="option" id={id+"-"+i}
        aria-selected={i===active} onClick={()=>select(choice)}>
          <span>{choice.label}</span>
          <small>{choice.token?"Select address":choice.house?"Check number":"Add house number"}</small>
        </button>)}
    </div>
    <div className="address-tools">
      <small>{manual?"Manual entry":"Streets · Statistics Canada. Address check · Natural Resources Canada."}</small>
      {(suggest || picked) && retryable && <button type="button" onClick={()=>setRetry(n=>n+1)}>Retry</button>}
      <button type="button" onClick={toggle}>{action}</button>
    </div>
  </div>;
}
