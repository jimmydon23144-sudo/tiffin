// Street names only, adapted from Statistics Canada, Road Network File 2025.
// https://open.canada.ca/data/en/dataset/9260360b-bf21-436d-bd59-ac050cdd74f6
// Open Government Licence – Canada. Never use these rows for delivery coordinates.
import streetFile from "./streets.tsv?url";

const aliases = new Map(Object.entries({
  street:"st",avenue:"ave",road:"rd",drive:"dr",boulevard:"blvd",crescent:"cres",
  court:"crt",ct:"crt",place:"pl",parkway:"pky",lane:"lane",terrace:"terr",
  north:"n",south:"s",west:"w",east:"e",highway:"hwy",circle:"cir"
}));
function clean(s){
  return s.toLowerCase().normalize("NFD").replace(/[\u0300-\u036f'.]/g,"")
    .replace(/[^a-z0-9]+/g," ").trim().split(" ").map(w=>aliases.get(w)||w).join(" ");
}
const cities=new Set();
let loading;
export function loadStreets(){
  if(!loading) loading=fetch(streetFile).then(response=>{
    if(!response.ok)throw new Error("Street list unavailable");
    return response.text();
  }).then(parse);
  return loading;
}
function parse(data){
  const streets=data.trim().split("\n").map(line=>{
    const [city,province,street,count]=line.split("\t");
    const area=clean(city);
    cities.add(area);
    return {street,city,province,area,key:clean(street),weight:Math.min(7,Math.log2(1+Number(count)))};
  });
  return {sameStreet, suggest:(query,kitchen,rows)=>suggest(streets,query,kitchen,rows)};
}
const postal=/\b[a-z]\d[a-z] ?\d[a-z]\d$/i;
const number=/^(\d{1,7}[a-z]?)\s+/i;

export function sameStreet(a,b){
  const canonical=value=>clean(value.replace(postal,"").replace(/\bCity Of /ig,"")
    .replace(/\bOntario\b/ig,"ON").replace(/\bBritish Columbia\b/ig,"BC"));
  return canonical(a)===canonical(b);
}

// A missing, extra, transposed or mistyped character in the street prefix.
function near(word,street){
  let i=0;
  while(i<word.length && word[i]===street[i]) i++;
  if(i===word.length)return true;
  return street.startsWith(word.slice(i+1),i) || street.startsWith(word.slice(i+1),i+1)
    || street.startsWith(word.slice(i),i+1)
    || (word[i+1]===street[i] && word[i]===street[i+1] && street.startsWith(word.slice(i+2),i+2));
}

function suggest(streets,query,kitchen="",rows=[]){
  query=query.replace(/^(\d+)(?=[a-z]{2,})/i,"$1 ");
  const house=query.match(number)?.[1] || "";
  const suffix=query.match(postal)?.[0] || "";
  const raw=query.replace(number,"").replace(postal,"").trim();
  const normalized=clean(raw.replace(/\bCity Of /ig,"")).replace(/ (on|bc|ontario|british columbia)$/,"");
  const city=[...cities].find(c=>normalized.endsWith(" "+c));
  const term=city?normalized.slice(0,-city.length-1):clean(raw.split(",")[0]);
  if(term.length<2 || (!house && /^\d+$/.test(term)))return rows;
  const kitchenKey=" "+clean(kitchen)+" ";
  const home=[...cities].find(c=>kitchenKey.includes(" "+c+" "));
  const region=/\b(BC|British Columbia)\b/i.test(kitchen)?"BC":/\b(ON|Ontario)\b/i.test(kitchen)?"ON":"";
  const first=term.split(" ")[0];
  const matches=[];
  const cityHint=!city && raw.includes(",") ? clean(raw.split(",")[1]) : "";
  // Rank both sources together so a later response can't promote a weaker match.
  function scoreStreet(key,area,province){
    let score;
    if(key===term)score=150;
    else if(key.startsWith(term+" "))score=125;
    else if(key.startsWith(term))score=110;
    else if(key.includes(" "+term))score=85;
    else if(first.length>=4 && near(first,key)){
      const rest=term.slice(first.length);
      score=rest && key.includes(rest)?75:55;
    }else if(first.length>=3 && key.startsWith(first))score=53;
    else if(first.length>=5 && key.startsWith(first.slice(0,3)) && (city || area===home))score=18;
    else return 0;
    if(city && area===city)score+=200;
    if(cityHint && area.startsWith(cityHint))score+=100;
    if(area===home)score+=12;
    if(province===region)score+=2;
    return score;
  }
  for(const s of streets){
    if(city && s.area!==city)continue;
    const score=scoreStreet(s.key,s.area,s.province);
    if(!score)continue;
    const label=(house?house+" ":"")+s.street+", "+s.city+", "+s.province+(suffix?" "+suffix:"");
    matches.push({label,house,score:score+s.weight});
  }
  const ranked=matches.sort((a,b)=>b.score-a.score).slice(0,6);
  for(const row of rows){
    const existing=ranked.findIndex(c=>sameStreet(c.label,row.label));
    if(existing>=0){
      if(!ranked[existing].token)ranked[existing]={...row,score:ranked[existing].score+1};
      continue;
    }
    const [street,area="",province=""]=row.label.replace(postal,"").split(/,\s*/);
    const score=scoreStreet(clean(street.replace(number,"")),clean(area.replace(/^City Of /i,"")),province.trim());
    ranked.push({...row,score:score+1});
  }
  return ranked.sort((a,b)=>b.score-a.score).slice(0,8);
}
