/* Optional, local Lovelace card for the History overview API. */
// Modified 2026-12-14: private standalone History panels.
const frontendVersion="0.1.27";
const panelModes=[["overview","Full overview"],["totals","Total playback"],["trend","Viewing over time"],["habits","Viewing habits"],["provider","Apps used"],["device","Devices used"],["type","Content types"],["genre","All genres"],["recent","Recent activity"],["heatmap","Viewing heatmap"],["ranked","Viewing statistics"],["comparison","Period comparison"],["insights","Viewing insights"],["music","Listening statistics"],["film_genres","Film genres"],["tv_genres","TV show genres"]];
// Share only in-flight requests within the same authenticated HA connection.
// Never retain household history after a request completes; Refresh stays fresh.
const pendingOverview=new WeakMap();
function requestOverview(hass,args){
  const connection=hass?.connection;
  if(!connection||typeof connection!=="object"||!hass.user?.id)return Promise.resolve().then(()=>hass.callWS(args));
  let pending=pendingOverview.get(connection);
  if(!pending){pending=new Map();pendingOverview.set(connection,pending);}
  const key=JSON.stringify([hass.user.id,args.entry_id||null,args.query]);
  if(pending.has(key))return pending.get(key);
  const request=Promise.resolve().then(()=>hass.callWS(args));
  pending.set(key,request);
  const clear=()=>{if(pending.get(key)===request)pending.delete(key);};
  request.then(clear,clear);
  return request;
}
const layoutLibrary=panelModes.filter(([id])=>id!=="overview");
const historyCardTitle=id=>layoutLibrary.find(([key])=>key===id)?.[1]||"AvoCARDo History";
const defaultLayout=()=>["totals","trend","habits","provider","device","type","film_genres","tv_genres","genre","recent"].map((panel,i)=>({panel,size:["totals","trend","habits","recent"].includes(panel)?"full":"half"}));
function cleanLayout(input){
 if(!Array.isArray(input))return defaultLayout();
 return input.filter((x,i,all)=>x&&layoutLibrary.some(([id])=>id===x.panel)&&all.findIndex(y=>y?.panel===x.panel)===i).slice(0,40).map(x=>({panel:x.panel,size:["xs","small","half","full"].includes(x.size)?x.size:"half",rowStart:x.rowStart===true,title:typeof x.title==="string"?x.title.slice(0,80):"",color:typeof x.color==="string"&&/^#[0-9a-fA-F]{6}$/.test(x.color)?x.color:"",chart:["auto","bars","donut"].includes(x.chart)?x.chart:"auto",filters:Object.fromEntries(Object.entries(x.filters||{}).filter(([key,v])=>dimensions.some(([id])=>id===key)&&typeof v==="string"&&v.length<=255))}));
}
// Move whole visible rows while preserving card order, widths and settings.
function moveHistoryRow(layout,rows,rowIndex,delta){
 const target=rowIndex+delta;
 if(![-1,1].includes(delta)||!Number.isInteger(rowIndex)||rowIndex<0||rowIndex>=rows.length||target<0||target>=rows.length)return null;
 const indices=rows.flat();
 if(indices.length!==layout.length||indices.some((n,i)=>n!==i)||rows.some(row=>!row.length))return null;
 const ordered=rows.slice();[ordered[rowIndex],ordered[target]]=[ordered[target],ordered[rowIndex]];
 return ordered.flatMap((row,r)=>row.map((index,i)=>({...layout[index],rowStart:r>0&&i===0})));
}
const recentLimit=10;
const quickPeriods=[["today","Daily"],["week","Weekly"],["month","Monthly"],["all","All time"]];
const periods=[...quickPeriods,["yesterday","Yesterday"],["year","Year"],["custom","Custom"]];
const quickPeriodsFor=panel=>panel==="comparison"?[...quickPeriods.slice(0,3),["year","Yearly"]]:quickPeriods;
const dimensions = [["provider", "Provider"], ["device", "Device"], ["type", "Content type"], ["genre", "Genre"]];
const appColors={Plex:"#e5a00d",SmartTube:"#ff5151",TiviMate:"#39a6ff",Spotify:"#1db954",YouTube:"#ff5151"};
const genreColors={Horror:"#ef626b",Action:"#f5ab42",Drama:"#d777af","Science Fiction":"#9b87f5",Comedy:"#4ebd8a",Crime:"#8b9bb4",Mystery:"#58b5c9",Thriller:"#e38c64",Animation:"#eac665",Family:"#65bfa8",Kids:"#86b5fa"};
const palette=["#a4d86b","#63b9a0","#83a9e3","#ce9cd9","#e3b477","#dd8d94","#9ea4df"];
const historyChartColor=(key,name,index)=>{
  const fallback=palette[index%palette.length];
  if(key==="provider"&&Object.hasOwn(appColors,name))return appColors[name];
  if((key==="genre"||key.endsWith("_genres"))&&Object.hasOwn(genreColors,name))return genreColors[name];
  return fallback;
};
const historyThemeFields=[["accent","Accent and buttons"],["canvas","Dashboard background"],["panel","Card background"],["line","Borders and grid lines"],["text","Main text"],["muted","Secondary text"],["start","Total card gradient start"],["end","Total card gradient end"],["chart","Chart gradient"]];
const historyThemes={
 avocado:["Avocado","#a4d86b","#17201b","#202823","#39483f","#f4f7f3","#a9b8ae","#173b29","#365c38","#4f965c"],
 ocean:["Ocean","#75c8f5","#101d29","#162633","#304c61","#edf7ff","#aec5d6","#112e49","#23657b","#347fa9"],
 amethyst:["Amethyst","#c3a2ff","#1a1624","#252031","#483b5b","#f6efff","#c6b8d8","#35214f","#704b83","#8c63bc"],
 ember:["Ember","#ffb469","#221916","#30231e","#63483b","#fff4ea","#d9bfb0","#49251e","#784827","#c76b43"],
 graphite:["Graphite","#d4dce5","#191c20","#25282d","#434951","#f7f8fa","#b9c0c9","#30363e","#4a535e","#8898ac"],
 arctic:["Arctic light","#176b79","#edf4f7","#ffffff","#d0dce2","#172d38","#506975","#d8eff3","#b9dfe8","#58aebd"]
};
const themeHex=v=>typeof v==="string"&&/^#[0-9a-fA-F]{6}$/.test(v);
const themeValues=id=>Object.fromEntries(historyThemeFields.map(([key],i)=>[key,(historyThemes[id]||historyThemes.avocado)[i+1]]));
const normalizeTheme=raw=>({id:raw?.id==="custom"?"custom":Object.hasOwn(historyThemes,raw?.id)?raw.id:"avocado",custom:Object.fromEntries(historyThemeFields.map(([key],i)=>[key,themeHex(raw?.custom?.[key])?raw.custom[key]:historyThemes.avocado[i+1]]))});
function themeInk(hex){const rgb=hex.slice(1).match(/../g).map(v=>parseInt(v,16)/255).map(v=>v<=.04045?v/12.92:((v+.055)/1.055)**2.4);return .2126*rgb[0]+.7152*rgb[1]+.0722*rgb[2]>.179?"#101418":"#ffffff";}
const typeLabels={film:"Films",episode:"TV shows",video:"Online videos",music:"Music",podcast:"Podcasts",audiobook:"Audiobooks",live_tv:"Live TV",other:"Other"};
const knownGenre=name=>typeof name==="string"&&name.trim()!==""&&!["unknown","unclassified"].includes(name.trim().toLowerCase());
const validPoster=url=>typeof url==="string"&&url.length<=300&&!url.includes("..")&&(/^https:\/\/image\.tmdb\.org\/t\/p\/(?:w\d+|original)\/[A-Za-z0-9._-]+$/.test(url)||/^https:\/\/static\.tvmaze\.com\/uploads\/images\/[A-Za-z0-9_./-]+\.(?:jpg|jpeg|png)$/.test(url));
// Local, bounded JPEG payload; no third-party image fetch is needed.
function localSmartTubeArtwork(activity){
 const detail=activity?.details;
 if(activity?.provider!=="SmartTube"||detail?.source!=="Local SmartTube artwork")return "";
 const value=detail.thumbnail_jpeg;
 if(typeof value!=="string"||value.length<4||value.length>10924||!value.startsWith("/9j/")||!(/^[A-Za-z0-9+/]+={0,2}$/).test(value))return "";
 return "data:image/jpeg;base64,"+value;
}
function historyArtwork(activity){
 const local=localSmartTubeArtwork(activity);
 if(local)return local;
 const id=activity?.details?.history_video_id;
 const embedded=activity?.android_display_jpeg;
 if(activity?.provider==="SmartTube"&&typeof id==="string"&&/^[A-Za-z0-9_-]{11}$/.test(id)&&typeof embedded==="string"&&embedded.length>=4&&embedded.length<=43692&&embedded.startsWith("/9j/")&&/^[A-Za-z0-9+/]+={0,2}$/.test(embedded))return "data:image/jpeg;base64,"+embedded;
 if(activity?.provider==="SmartTube"&&typeof id==="string"&&/^[A-Za-z0-9_-]{11}$/.test(id)&&activity.display_thumbnail_source==="YouTube"&&activity.display_thumbnail==="https://i.ytimg.com/vi/"+id+"/mqdefault.jpg")return activity.display_thumbnail;
 const url=activity?.details?.poster_url;
 return validPoster(url)?url:"";
}

const minutes = value => new Intl.NumberFormat(undefined, {maximumFractionDigits: 1}).format(Math.max(0, Number(value) || 0) / 60) + " min";
function element(tag, parent, text) {
  const node = document.createElement(tag);
  if (text !== undefined) node.textContent = text;
  parent.append(node);
  return node;
}


// BEGIN SHARED HISTORY EXPORT
function historyComparison(query,data){
  const day=86400000,first=Date.parse(data?.from+"T00:00:00Z"),last=Date.parse(data?.to+"T00:00:00Z");
  const count=Math.round((last-first)/day)+1,period=query?.period;
  if(!Number.isFinite(count)||count<1||count>730||period==="all")return null;
  let start=first-count*day,end=first-day,labels=["Selected range","Previous range"];
  const d=new Date(first),y=d.getUTCFullYear(),m=d.getUTCMonth(),date=d.getUTCDate();
  if(period==="today"&&count===1)labels=["Today","Yesterday"];
  if(period==="yesterday"&&count===1)labels=["Yesterday","Day before yesterday"];
  if(period==="week"&&d.getUTCDay()===1&&count<=7){start=first-7*day;end=start+(count-1)*day;labels=["This week","Last week"];}
  if(period==="month"&&date===1&&new Date(last).getUTCMonth()===m&&new Date(last).getUTCFullYear()===y){start=Date.UTC(y,m-1,1);end=Math.min(first-day,start+(count-1)*day);labels=["This month","Last month"];}
  if(period==="year"&&m===0&&date===1&&new Date(last).getUTCFullYear()===y){start=Date.UTC(y-1,0,1);end=Math.min(first-day,start+(count-1)*day);labels=["This year","Last year"];}
  if(data.cached_previous_period)labels=["Downloaded range","Previous range"];
  return {start:new Date(start).toISOString().slice(0,10),end:new Date(end).toISOString().slice(0,10),labels,shorter:(end-start)/day+1<count};
}

// Local-only exports from the currently loaded report; no network or raw metadata.
const HistoryExportTools=(()=>{
  const keys=["totals","trend","habits","provider","device","type","genre","film_genres","tv_genres","recent","heatmap","ranked","comparison","insights","music"];
  const labels=["Total playback","Viewing over time","Viewing habits","Apps used","Devices used","Content types","All genres","Film genres","TV show genres","Recent activity","Viewing heatmap","Viewing statistics","Period comparison","Viewing insights","Listening statistics"];
  const clean=v=>typeof v==="string"?v.replace(/[\u0000-\u001f\u007f-\u009f\u200b-\u200f\u202a-\u202e\u2060-\u206f\ufeff]/g," ").trim().slice(0,300):"";
  const num=v=>typeof v==="number"&&Number.isFinite(v)&&v>=0&&v<=1e12?v:0;
  const duration=v=>{const s=Math.round(num(v));return Math.floor(s/3600)+"h "+String(Math.floor(s/60)%60).padStart(2,"0")+"m";};
  const entries=(obj,limit=100,sort=true)=>Object.entries(obj||{}).filter(([,v])=>typeof v==="number"&&Number.isFinite(v)&&v>=0).sort(sort?(a,b)=>b[1]-a[1]:(a,b)=>a[0].localeCompare(b[0])).slice(0,limit);
  const row=(label,seconds=null,detail="",count=null)=>({label:clean(label),seconds:seconds===null?null:num(seconds),detail:clean(detail),count:count===null?null:num(count)});
  function model(data,previous,comparisonNote,query,deviceLabel){
    if(!data||!/^\d{4}-\d{2}-\d{2}$/.test(data.from)||!/^\d{4}-\d{2}-\d{2}$/.test(data.to)||data.from>data.to)throw Error("No report available");
    const zone=clean(data.zone)||"UTC",source=data.scope==="local"?"This device":"Household";
    const status=[data.cached_ms?"Downloaded report":"Loaded report"];
    if(data.cached_previous_period)status.push("Previous period");
    if(data.pending_unavailable||data.snapshot_may_be_stale)status.push("Some activity may not be included yet");
    if(num(data.pending_seconds)>0)status.push("Includes playback waiting to sync");
    const filterText=["provider","device","type","genre"].filter(k=>query?.[k]).map(k=>k+": "+clean(k==="device"?deviceLabel(query[k]):query[k])).join(" · ");
    const total=num(data.seconds),daily=entries(data.daily,730,false).filter(([k])=>/^\d{4}-\d{2}-\d{2}$/.test(k)),groups=data.breakdowns||{},cards=[];
    const add=(key,rows,note="")=>cards.push({key,title:labels[keys.indexOf(key)],rows:rows.length?rows:[row("No retained data",null)],note});
    add("totals",[row("Total playback",total),...(num(data.pending_seconds)>0?[row("Pending sync (included in total)",data.pending_seconds)]:[])]);
    add("trend",daily.map(([k,v])=>row(k,v)));
    const hours=data.video_hours,validHours=Array.isArray(hours?.seconds)&&hours.seconds.length===24&&Number.isInteger(hours.days)&&hours.days>0;
    add("habits",validHours?hours.seconds.map((v,h)=>row(String(h).padStart(2,"0")+":00",num(v)/hours.days,"Average per day")):[],"Video only. "+(validHours?duration(hours.unknown_seconds)+" without retained hour.":"Hourly data unavailable."));
    for(const key of ["provider","device","type","genre","film_genres","tv_genres"]){
      const rows=entries(groups[key]);
      // Match the positive, classified rows and order used by the dashboard.
      // Keep the existing CSV rows, including zero or unclassified entries.
      let colorIndex=0;
      add(key,rows.map(([k,v])=>{
        const item=row(key==="device"?deviceLabel(k):k,v);
        const visible=v>0&&(!key.includes("genre")||knownGenre(k));
        return {...item,chartVisible:visible,color:visible?historyChartColor(key,k,colorIndex++):null};
      }),key.includes("genre")?"Genres may overlap.":"");
    }
    const recent=(Array.isArray(data.recent)?data.recent:[]).slice(0,100);
    add("recent",recent.map(x=>{
      let when="";try{const v=num(x.last_seen);if(v>0)when=new Intl.DateTimeFormat("en-GB",{dateStyle:"short",timeStyle:"short",timeZone:zone}).format(new Date(v*1000));}catch{}
      return row(clean(x.title)||"Title not recorded",num(x.seconds),[clean(x.provider),clean(typeof x.device==="string"?deviceLabel(x.device):""),clean(x.type),when,x.pending?"Pending":""].filter(Boolean).join(" · "));
    }),"Up to 100 recent activities; not a complete event log.");
    const heat=data.insights?.heatmap||data.video_week_hours;
    const validHeat=Array.isArray(heat)&&heat.length===7&&heat.every(r=>Array.isArray(r)&&r.length===24);
    add("heatmap",validHeat?heat.flatMap((r,i)=>r.map((v,h)=>row(["Mon","Tue","Wed","Thu","Fri","Sat","Sun"][i]+" "+String(h).padStart(2,"0")+":00",num(v)))):[],"Recorded video only · local time");
    const stats=data.insights?.viewing_stats,partial=!!(data.cached_ms||data.pending_unavailable||data.snapshot_may_be_stale||num(data.pending_seconds)>0);
    const counts=[];
    for(const [key,label] of [["films","Films played"],["episodes","TV episodes played"],["videos","Online videos played"],["series","Different TV series"]]){
      if(Number.isSafeInteger(stats?.[key])&&stats[key]>=0)counts.push(row(label,null,(partial||(key==="series"?stats.series_partial:stats.titles_partial)!==false)?"At least; retained metadata only":"Distinct recorded titles",stats[key]));
      else counts.push(row(label,null,"Unavailable"));
    }
    if(!partial&&num(stats?.video_sessions)>0&&typeof stats.video_seconds==="number")counts.push(row("Average video session",num(stats.video_seconds)/stats.video_sessions));
    counts.push(row("Active playback days",null,"",daily.filter(([,v])=>v>0).length));
    add("ranked",counts,"Distinct titles, not completed programmes.");
    const comparison=historyComparison(query,data);
    add("comparison",comparison&&previous&&(previous.coverage_start!=null||num(previous.seconds)>0)&&previous.from===comparison.start&&previous.to===comparison.end&&/^\d{4}-\d{2}-\d{2}$/.test(previous.from)&&/^\d{4}-\d{2}-\d{2}$/.test(previous.to)?[row(comparison.labels[0],total,data.from+" to "+data.to),row(comparison.labels[1],num(previous.seconds),previous.from+" to "+previous.to),row("Change",null,num(previous.seconds)>0?((total-num(previous.seconds))/num(previous.seconds)*100).toFixed(1)+"%":"Unavailable")]:[...(comparison?[row(comparison.labels[0],total,data.from+" to "+data.to)]:[]),row(comparison?.labels[1]||"Comparison",null,query?.period==="all"?"Choose a shorter period to compare":clean(comparisonNote)||"Not enough history yet")],[comparison?.shorter?"The previous calendar period is shorter.":"",previous?.comparison_snapshot?"Earlier total from downloaded household history; may not include recent syncs.":""].filter(Boolean).join(" "));
    const best=[...daily].sort((a,b)=>b[1]-a[1])[0];
    add("insights",[row("Average daily playback",daily.length?total/daily.length:0),row("Active days",null,"",daily.filter(([,v])=>v>0).length),row("Busiest recorded date",null,best&&best[1]>0?best[0]:"Unavailable")],"Averages use retained calendar days.");
    add("music",["music","podcast","audiobook"].map((k,i)=>row(["Music","Podcasts","Audiobooks"][i],num(groups.type?.[k]))),"Recorded listening time.");
    return {source,from:data.from,to:data.to,zone,status:status.join(" · "),filters:filterText,cards};
  }

  function dateRange(start,end,today){
    const parse=v=>{if(typeof v!=="string"||!/^\d{4}-\d{2}-\d{2}$/.test(v))return NaN;const ms=Date.parse(v+"T00:00:00Z");return Number.isFinite(ms)&&new Date(ms).toISOString().slice(0,10)===v?ms:NaN;};
    const first=parse(start),last=parse(end),now=parse(today);
    return Number.isFinite(first)&&Number.isFinite(last)&&Number.isFinite(now)&&first<=last&&last<=now&&last-first<730*86400000;
  }
  function rangeQuery(query,start,end){
    const result={period:"custom",start,end};
    for(const key of ["provider","device","type","genre"])if(typeof query?.[key]==="string"&&query[key])result[key]=query[key];
    return result;
  }
  function presetRange(period,today,local=false){
    if(!dateRange(today,today,today)||!["today","week","month","year"].includes(period))return null;
    const day=86400000,now=new Date(today+"T00:00:00Z");
    let first=today;
    if(period==="week")first=new Date(now.getTime()-((now.getUTCDay()+6)%7)*day).toISOString().slice(0,10);
    if(period==="month")first=today.slice(0,7)+"-01";
    if(period==="year")first=today.slice(0,4)+"-01-01";
    if(local){const earliest=new Date(now.getTime()-29*day).toISOString().slice(0,10);if(first<earliest)first=earliest;}
    return {start:first,end:today};
  }
  function exportQuery(query,start,end,period,today,local=false){
    const result=rangeQuery(query,start,end),preset=presetRange(period,today,local);
    if(preset&&preset.start===start&&preset.end===end){result.period=period;delete result.start;delete result.end;}
    return result;
  }
  function exactRange(data,start,end){return !!data&&data.from===start&&data.to===end;}
  function csvCell(value){let s=String(value??"");if(/^[\s\u200b\ufeff]*[=+\-@]/.test(s))s="'"+s;return '"'+s.replace(/"/g,'""')+'"';}
  function csv(report,cards){
    const lines=["card,label,seconds,count,detail,source,from,to,timezone,status,filters"];
    for(const c of cards)for(const r of c.rows)lines.push([c.title,r.label,r.seconds??"",r.count??"",[r.detail,c.note].filter(Boolean).join(" · "),report.source,report.from,report.to,report.zone,report.status,report.filters].map(csvCell).join(","));
    return new TextEncoder().encode("\ufeff"+lines.join("\r\n")+"\r\n");
  }
  function jpegBytes(canvas){const raw=atob(canvas.toDataURL("image/jpeg",0.88).split(",")[1]);return Uint8Array.from(raw,c=>c.charCodeAt(0));}
  function visual(report,cards){
    const width=1200,cellW=552,gap=24,cellH=386,rows=Math.ceil(cards.length/2),height=192+rows*(cellH+gap)+50;
    const canvas=document.createElement("canvas");canvas.width=width;canvas.height=height;
    const ctx=canvas.getContext("2d");if(!ctx)throw Error("Image rendering unavailable");
    const txt=(s,x,y,size=20,color="#163426",bold=false,max=1100)=>{ctx.fillStyle=color;ctx.font=(bold?"bold ":"")+size+"px sans-serif";let v=String(s);while(v.length>1&&ctx.measureText(v).width>max)v=v.slice(0,-2)+"…";ctx.fillText(v,x,y);};
    ctx.fillStyle="#eff4ed";ctx.fillRect(0,0,width,height);ctx.fillStyle="#173d2c";ctx.fillRect(0,0,width,156);
    txt("AvoCARDo  |  History",36,51,38,"#ffffff",true);
    txt(report.source+" · "+report.from+" to "+report.to+" · "+report.zone,36,91,23,"#dcefd4",false);
    txt([report.status,report.filters].filter(Boolean).join(" · "),36,125,17,"#dcefd4");
    cards.forEach((card,i)=>{
      const x=36+(i%2)*(cellW+gap),y=180+Math.floor(i/2)*(cellH+gap);
      ctx.fillStyle="#ffffff";ctx.fillRect(x,y,cellW,cellH);
      ctx.fillStyle="#82b84e";ctx.fillRect(x,y,cellW,5);txt(card.title,x+20,y+36,25,"#173d2c",true,cellW-40);
      if(card.key==="heatmap"&&card.rows.length===168){
        const maximum=Math.max(1,...card.rows.map(r=>r.seconds));
        for(let day=0;day<7;day++){txt(["M","T","W","T","F","S","S"][day],x+18,y+78+day*36,16);for(let h=0;h<24;h++){ctx.fillStyle="rgba(55,125,51,"+(0.08+0.92*card.rows[day*24+h].seconds/maximum)+")";ctx.fillRect(x+45+h*20,y+58+day*36,17,28);}}
        txt("00:00                 06:00                 12:00                 18:00",x+45,y+330,14,"#52675b",false,cellW-65);
      }else if(["trend","habits"].includes(card.key)&&card.rows.some(r=>r.seconds>0)){
        const vals=card.rows.map(r=>r.seconds||0),max=Math.max(1,...vals),barW=(cellW-48)/vals.length;
        vals.forEach((v,k)=>{ctx.fillStyle=historyChartColor(card.key,card.rows[k].label,k);const h=245*v/max;ctx.fillRect(x+24+k*barW,y+310-h,Math.max(1,barW-1),h);});
        txt(card.rows[0].label+" — "+card.rows.at(-1).label,x+24,y+340,17,"#52675b",false,cellW-48);
      }else{
        const visibleRows=card.rows.filter(r=>r.chartVisible!==false),shown=visibleRows.slice(0,card.key==="recent"?6:9),max=Math.max(1,...shown.map(r=>r.seconds||0));
        if(!shown.length)txt("No matching recorded activity",x+20,y+80,18,"#52675b",false,cellW-40);
        shown.forEach((r,k)=>{
          const ry=y+70+k*(card.key==="recent"?44:31);
          txt(r.label,x+20,ry,18,"#233d2f",false,cellW-180);
          const value=r.seconds!==null?duration(r.seconds):r.count!==null?(r.detail.startsWith("At least")?"≥ ":"")+String(r.count):r.detail;
          txt(value,x+cellW-150,ry,16,"#234e35",true,132);
          if(r.seconds!==null&&card.key!=="recent"){ctx.fillStyle="#e7efe1";ctx.fillRect(x+20,ry+5,cellW-40,4);ctx.fillStyle=r.color||historyChartColor(card.key,r.label,k);ctx.fillRect(x+20,ry+5,(cellW-40)*r.seconds/max,4);}
          if(card.key==="recent")txt(r.detail,x+20,ry+19,14,"#52675b",false,cellW-40);
        });
        if(visibleRows.length>shown.length)txt("Showing "+shown.length+" of "+visibleRows.length+" rows · CSV includes available rows",x+20,y+354,14,"#52675b",false,cellW-40);
      }
      if(card.note)txt(card.note,x+20,y+376,13,"#52675b",false,cellW-40);
    });
    txt("AvoCARDo · Private playback report · Visual summaries",36,height-18,16,"#52675b");
    const result={bytes:jpegBytes(canvas),width,height};canvas.width=canvas.height=1;return result;
  }
  function pdf(report,cards){
    const images=[];for(let i=0;i<cards.length;i+=4)images.push(visual(report,cards.slice(i,i+4)));
    const enc=new TextEncoder(),chunks=[],offsets=[0];let size=0;
    const push=v=>{const bytes=typeof v==="string"?enc.encode(v):v;chunks.push(bytes);size+=bytes.length;};
    const obj=(id,body)=>{offsets[id]=size;push(id+" 0 obj\n");body();push("\nendobj\n");};
    push("%PDF-1.4\n");
    obj(1,()=>push("<< /Type /Catalog /Pages 2 0 R >>"));
    obj(2,()=>push("<< /Type /Pages /Count "+images.length+" /Kids ["+images.map((_,i)=>(3+3*i)+" 0 R").join(" ")+"] >>"));
    images.forEach((im,i)=>{const p=3+i*3,img=p+1,content=p+2,w=595,h=Math.min(842,Math.round(w*im.height/im.width));
      obj(p,()=>push("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 "+w+" "+h+"] /Resources << /XObject << /Im "+img+" 0 R >> >> /Contents "+content+" 0 R >>"));
      obj(img,()=>{push("<< /Type /XObject /Subtype /Image /Width "+im.width+" /Height "+im.height+" /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length "+im.bytes.length+" >>\nstream\n");push(im.bytes);push("\nendstream");});
      const stream="q "+w+" 0 0 "+h+" 0 0 cm /Im Do Q\n";obj(content,()=>push("<< /Length "+enc.encode(stream).length+" >>\nstream\n"+stream+"endstream"));
    });
    const start=size;push("xref\n0 "+offsets.length+"\n0000000000 65535 f \n");for(let i=1;i<offsets.length;i++)push(String(offsets[i]).padStart(10,"0")+" 00000 n \n");
    push("trailer\n<< /Size "+offsets.length+" /Root 1 0 R >>\nstartxref\n"+start+"\n%%EOF\n");
    const out=new Uint8Array(size);let pos=0;for(const b of chunks){out.set(b,pos);pos+=b.length;}return out;
  }
  function save(report,cards,format,connection){
    const bytes=format==="csv"?csv(report,cards):format==="jpg"?visual(report,cards).bytes:pdf(report,cards);
    if(!bytes.length||bytes.length>8*1024*1024)throw Error("Export is too large. Select fewer cards.");
    const filename="AvoCARDo-History-"+report.from+"-to-"+report.to+"."+format;
    if(typeof connection?.saveHistoryExport==="function"){connection.saveHistoryExport(format,filename,bytes);return;}
    const mime={csv:"text/csv",pdf:"application/pdf",jpg:"image/jpeg"}[format],url=URL.createObjectURL(new Blob([bytes],{type:mime}));
    const a=document.createElement("a");a.href=url;a.download=filename;document.body.append(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),30000);
  }
  return {keys,labels,model,csv,save,dateRange,rangeQuery,exactRange,presetRange,exportQuery};
})();
// END SHARED HISTORY EXPORT

class AvocardoHistoryQueryCard extends HTMLElement {

  openHistoryExport(){
    if(!this.latestData||!this.lastQuery||this.submitButton?.disabled||this.layoutDraft){if(this.status)this.status.textContent="Finish loading history before exporting.";return;}
    const root=this.shadowRoot;if(!root||root.querySelector(".history-export-dialog"))return;
    const original=this.latestData,query={...this.lastQuery},originalPrevious=this.compareData,originalNote=this.comparisonNote,connection=this.connection;
    const makeReport=(data,previous,note,q)=>HistoryExportTools.model(data,previous,note,q,key=>this.deviceLabel(key));
    let report,today;try{
      report=makeReport(original,originalPrevious,originalNote,query);
      const parts=new Intl.DateTimeFormat("en-CA",{year:"numeric",month:"2-digit",day:"2-digit",timeZone:report.zone}).formatToParts(new Date());
      const date=Object.fromEntries(parts.map(p=>[p.type,p.value]));today=date.year+"-"+date.month+"-"+date.day;
    }catch{this.status.textContent="No report available to export.";return;}
    const dialog=element("dialog",root);dialog.className="history-export-dialog";
    const style=element("style",dialog);style.textContent=`
      .history-export-dialog{box-sizing:border-box;width:min(540px,94vw);max-height:88vh;max-height:88dvh;margin:auto;padding:0;overflow:hidden;border:1px solid var(--ht-line,#405546);border-radius:16px;background:var(--av-panel,#202823);color:var(--av-text,#f4f7f3)}
      .history-export-dialog::backdrop{background:#0009}
      .history-export-dialog[open]{display:flex;flex-direction:column}
      .history-export-dialog .export-header,.history-export-dialog .export-footer{flex:0 0 auto;padding:12px 14px;background:var(--av-panel,#202823)}
      .history-export-dialog .export-header{border-bottom:1px solid var(--av-line)}
      .history-export-dialog .export-footer{border-top:1px solid var(--av-line);display:grid;gap:8px}
      .history-export-dialog .export-body{padding:10px 14px;min-height:0;overflow-y:auto;overscroll-behavior:contain}
      .history-export-dialog p{margin:4px 0;font-size:12px;line-height:1.35}
      .history-export-dialog .export-dates,.history-export-dialog .export-cards,.history-export-dialog .export-actions{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}
      .history-export-dialog .export-presets{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:6px;margin:8px 0}
      .history-export-dialog .export-presets button{min-width:0;padding:6px 2px;font-size:12px;white-space:nowrap}
      .history-export-dialog .export-presets button[aria-pressed=true]{background:var(--av-accent,#a4d86b);color:#152513;border-color:transparent}
      .history-export-dialog .export-dates label{display:flex;flex-direction:column;align-items:stretch;gap:4px;font-size:12px;padding:0;margin:0}
      .history-export-dialog input[type=date],.history-export-dialog select{box-sizing:border-box;width:100%;min-width:0;min-height:38px;padding:6px;font-size:13px;color:var(--av-text);background:var(--av-panel);border:1px solid var(--av-line);border-radius:7px}
      .history-export-dialog .export-heading{display:flex;align-items:center;justify-content:space-between;gap:8px;margin:10px 0 6px}
      .history-export-dialog .export-heading button{width:auto;min-height:32px;padding:5px 9px}
      .history-export-dialog .export-cards label{display:flex;flex-direction:row;justify-content:flex-start;align-items:center;text-align:left;gap:7px;min-height:42px;padding:6px;margin:0;border:1px solid var(--av-line);border-radius:7px;font-size:12px;line-height:1.2;color:var(--av-text);cursor:pointer}
      .history-export-dialog .export-cards input[type=checkbox]{appearance:auto;flex:0 0 18px;width:18px;height:18px;min-width:18px;min-height:18px;margin:0;padding:0;accent-color:#82b84e;cursor:pointer}
      .history-export-dialog .export-cards span{min-width:0;overflow-wrap:anywhere}
      .history-export-dialog button{margin:0;min-height:38px;border:1px solid var(--av-line);border-radius:8px;background:var(--av-panel);color:var(--av-text)}
      .history-export-dialog .export-save{background:var(--av-accent,#a4d86b);color:#152513;border-color:transparent}
      .history-export-dialog .export-message:empty{display:none}
      @media(max-height:460px){.history-export-dialog .export-header,.history-export-dialog .export-footer{padding:6px 12px}.history-export-dialog .export-body{padding:6px 12px}}
`;
    const header=element("div",dialog);header.className="export-header";
    element("h3",header,"Export history");element("p",header,report.source+" · "+report.zone);
    const body=element("div",dialog);body.className="export-body";
    element("h3",body,"Date range");
    const presets=element("div",body);presets.className="export-presets";
    const dates=element("div",body);dates.className="export-dates";
    const start=element("input",element("label",dates,"From"));start.type="date";start.value=report.from;start.max=today;
    const end=element("input",element("label",dates,"To"));end.type="date";end.value=report.to;end.max=today;
    const local=original.scope==="local",presetButtons=new Map();
    let selectedPreset="";
    const paintPresets=()=>{for(const [period,button] of presetButtons)button.setAttribute("aria-pressed",String(period===selectedPreset));};
    for(const [period,label] of [["today","Day"],["week","Week"],["month","Month"],["year","Year"]]){
      const button=element("button",presets,label);button.type="button";presetButtons.set(period,button);
      button.addEventListener("click",()=>{const range=HistoryExportTools.presetRange(period,today,local);if(!range)return;start.value=range.start;end.value=range.end;selectedPreset=period;paintPresets();});
    }
    // Keep the displayed period selected only when its dates match the preset.
    const initial=HistoryExportTools.presetRange(query.period,today,local);
    if(initial&&initial.start===start.value&&initial.end===end.value)selectedPreset=query.period;
    paintPresets();
    for(const input of [start,end])input.addEventListener("change",()=>{selectedPreset="";paintPresets();});
    element("p",body,local?"Calendar periods up to today, limited to 30 days of local history. You can edit the dates.":"Calendar periods up to today. Week starts Monday. You can edit the dates; history retention may limit the available range.");
    const heading=element("div",body);heading.className="export-heading";
    const count=element("strong",heading,"Cards");
    const all=element("button",heading,"Clear all");all.type="button";
    const list=element("div",body);list.className="export-cards";const choices=[];
    for(const card of report.cards){const label=element("label",list),check=element("input",label);check.type="checkbox";check.checked=true;element("span",label,card.title);choices.push(check);}
    const sync=()=>{const selected=choices.filter(c=>c.checked).length;count.textContent="Cards ("+selected+"/"+choices.length+")";all.textContent=selected?"Clear all":"Select all";};
    choices.forEach(c=>c.addEventListener("change",sync));
    all.addEventListener("click",()=>{const on=!choices.some(c=>c.checked);choices.forEach(c=>c.checked=on);sync();});sync();
    element("p",body,"Exports may contain private titles. CSV includes available rows; PDF and JPG are compact visual summaries.");
    const footer=element("div",dialog);footer.className="export-footer";
    const format=element("select",footer);format.setAttribute("aria-label","Export format");
    for(const [value,label] of [["csv","CSV · Spreadsheet"],["pdf","PDF · Report"],["jpg","JPG · Image"]])element("option",format,label).value=value;
    const message=element("p",footer);message.className="export-message";message.setAttribute("role","status");
    const actions=element("div",footer);actions.className="export-actions";
    const cancel=element("button",actions,"Cancel");cancel.type="button";cancel.addEventListener("click",()=>dialog.close());
    const save=element("button",actions,"Export");save.type="button";save.className="export-save";
    save.addEventListener("click",async()=>{
      const selectedKeys=new Set(report.cards.filter((_,i)=>choices[i].checked).map(c=>c.key));
      if(!selectedKeys.size){message.textContent="Choose at least one card.";return;}
      const first=start.value,last=end.value,kind=format.value;
      if(!HistoryExportTools.dateRange(first,last,today)){message.textContent="Choose valid dates, up to 730 days, ending today or earlier.";return;}
      save.disabled=true;start.disabled=end.disabled=format.disabled=all.disabled=true;choices.forEach(c=>c.disabled=true);presetButtons.forEach(b=>b.disabled=true);
      try{
        let output=report;
        if(!HistoryExportTools.exactRange(original,first,last)){
          message.textContent="Loading selected dates…";
          const requested=HistoryExportTools.exportQuery(query,first,last,selectedPreset,today,local);
          const args={type:"avocardo_history/overview",query:requested};if(this.config.entry_id)args.entry_id=this.config.entry_id;
          let data;
          try{data=await requestOverview(connection,args);}catch{if(dialog.open)message.textContent="Selected range unavailable. Connect to Home Assistant for other household dates, or use retained dates.";return;}
          if(!dialog.open||!this.isConnected||connection!==this.connection)return;
          if(!HistoryExportTools.exactRange(data,first,last)){message.textContent="Available range is "+String(data?.from||"unknown")+" to "+String(data?.to||"unknown")+". Choose those dates or a shorter retained range.";return;}
          let previous=null,note="Previous range unavailable.";
          const comparison=historyComparison(requested,data);
          if(selectedKeys.has("comparison")&&!data.cached_ms&&comparison){
            const pStart=comparison.start,pEnd=comparison.end;
            const pArgs={...args,query:HistoryExportTools.rangeQuery(query,pStart,pEnd)};
            try{const candidate=await requestOverview(connection,pArgs);if(HistoryExportTools.exactRange(candidate,pStart,pEnd))previous=candidate;}catch{}
          }
          if(!dialog.open||!this.isConnected||connection!==this.connection)return;
          output=makeReport(data,previous,note,requested);
        }
        HistoryExportTools.save(output,output.cards.filter(c=>selectedKeys.has(c.key)),kind,connection);dialog.close();
      }catch{if(dialog.open)message.textContent="Couldn’t export. Try fewer cards or CSV.";}
      finally{if(dialog.open){save.disabled=false;start.disabled=end.disabled=format.disabled=all.disabled=false;choices.forEach(c=>c.disabled=false);presetButtons.forEach(b=>b.disabled=false);}}
    });
    dialog.addEventListener("close",()=>dialog.remove(),{once:true});dialog.showModal();
    body.scrollTop=0;
  }

  static getConfigElement() { return document.createElement("avocardo-history-query-editor"); }
  static getStubConfig() { return {panel:"overview",period:"month"}; }

  setConfig(config) {
    this.config = {...config,panel:panelModes.some(([key])=>key===config.panel)?config.panel:"overview"};
    this.toggleAttribute("studio-standalone",this.config.panel!=="overview");
    this.layoutDraft=null;this.savedLayout=null;this.layoutOwner=null;this.layoutRevision=null;this.layoutSyncStarted=false;this.cardResults=new Map();this.lastQuery=null;this.compareData=null;this.comparisonNote="";
    this.request = (this.request || 0) + 1;
    this.initialLoaded=false;
    this.render();
    this.maybeLoad();
  }

  set hass(value) { this.connection = value; this.loadHistoryTheme(); this.maybeLoad(); }
  connectedCallback() {
    this.maybeLoad();
    if(this.refreshTimer==null)this.refreshTimer=setInterval(()=>this.refreshVisibleHistory(),60000);
  }
  disconnectedCallback() {
    if(this.refreshTimer!=null){clearInterval(this.refreshTimer);this.refreshTimer=null;}
    this.rowObserver?.disconnect();
    this.request = (this.request || 0) + 1;
    this.initialLoaded=false;
    this.result?.classList.remove("loading");
    if(this.submitButton)this.submitButton.disabled=false;
  }
  maybeLoad() {
    // Exactly one query on opening, regardless of repeated hass state updates.
    if(!this.isConnected||!this.connection?.callWS||!this.form||this.initialLoaded)return;
    this.initialLoaded=true;
    this.form.requestSubmit();
  }

  canRefreshVisibleHistory() {
    const root=this.shadowRoot;
    return !!(this.isConnected&&!document.hidden&&this.getClientRects().length&&this.lastQuery&&this.connection?.callWS&&this.form&&this.submitButton&&!this.submitButton.disabled&&!this.layoutDraft&&!root?.querySelector("dialog[open], .filter-shell:not([hidden]), .event[aria-expanded=true]")&&!Array.from(root?.querySelectorAll(".activity select")||[]).some(s=>s.value));
  }
  async refreshVisibleHistory() {
    if(this.refreshInFlight||!this.canRefreshVisibleHistory())return;
    const request=this.request,connection=this.connection,query={...this.lastQuery};
    this.refreshInFlight=true;
    try {
      const args={type:"avocardo_history/overview",query};
      if(this.config.entry_id)args.entry_id=this.config.entry_id;
      const result=await requestOverview(connection,args);
      if(request!==this.request||connection.user?.id!==this.connection?.user?.id||connection.connection!==this.connection?.connection||!this.canRefreshVisibleHistory())return;
      if(JSON.stringify(result)===JSON.stringify(this.latestData))return;
      this.cardResults.clear();this.show(result);this.loadExtendedData(query,result,request);
    }catch{/* Keep the last valid report on transient connection errors. */}
    finally{this.refreshInFlight=false;}
  }

  displayLabel(key,value) {
    if(key==="device")return this.deviceLabel(value);
    if(key==="type"&&Object.hasOwn(typeLabels,value))return typeLabels[value];
    return value;
  }

  render() {
    const root = this.shadowRoot || this.attachShadow({mode: "open"});
    root.replaceChildren();
    element("style", root, `
      :host{display:block;min-width:0;--av-accent:#a4d86b;--av-green:#244a35;--av-panel:var(--ha-card-background,var(--card-background-color,#202823));--av-line:var(--divider-color,#39483f);--av-muted:var(--secondary-text-color,#a9b8ae);--av-text:var(--primary-text-color,#f4f7f3)}
      *{box-sizing:border-box}ha-card{background:transparent;border:0;box-shadow:none;padding:clamp(8px,1.6vw,24px);color:var(--av-text);min-width:0}
      h2,h3,p{margin:0}h2{font-size:20px;font-weight:650;letter-spacing:-.025em}h3{font-size:14px;font-weight:650}
      .header{display:flex;align-items:center;gap:12px;margin:0 0 16px}.mark{display:grid;place-items:center;width:44px;height:44px;border:1px solid #537a49;background:#21402d;border-radius:14px;font-size:25px;flex:none}.subtitle,.muted{color:var(--av-muted);font-size:12px;line-height:1.5}.eyebrow{font-size:11px;text-transform:uppercase;letter-spacing:.13em;color:#c5e9a2;font-weight:700}
      .filter-shell,.metric,.activity,.trend{background:var(--av-panel);border:1px solid var(--av-line);border-radius:17px;padding:16px;min-width:0}
      .topline{display:grid;grid-template-columns:minmax(0,1fr) auto;align-items:center;gap:12px;margin-bottom:10px}.brand-copy{min-width:0;text-align:left;display:flex;flex-direction:column;justify-content:center}.version-line{font-size:clamp(10px,1.2vw,12px);color:var(--av-muted);line-height:1.4;font-variant-numeric:tabular-nums;white-space:nowrap;letter-spacing:-.015em}
      .header{margin:0;gap:14px;min-width:0}.header h2{font-size:clamp(19px,2.8vw,30px);line-height:1.15;overflow-wrap:anywhere}.mark{width:clamp(54px,7vw,76px);height:clamp(54px,7vw,76px);border-radius:20px;font-size:clamp(32px,4.5vw,46px)}
      .quick-periods{display:flex;gap:5px;align-items:center;padding:4px;border:1px solid var(--av-line);border-radius:12px;background:var(--av-panel);min-width:0}
      button.quick-period{width:auto;min-height:36px;padding:7px 13px;background:transparent;color:var(--av-muted);border:1px solid transparent;border-radius:8px}
      button.quick-period[aria-pressed=true]{background:var(--av-accent);color:#152513;border-color:transparent}
      @media(max-width:850px){.topline{grid-template-columns:minmax(0,1fr)}.quick-periods{grid-row:2;grid-column:1/-1;width:100%;gap:2px}button.quick-period{flex:1;min-width:0;padding:7px 2px;font-size:clamp(10px,2.6vw,12px)}.quick-periods .filter-toggle{flex:0 0 auto;min-height:36px;padding:5px 6px;gap:3px}.filter-toggle strong{font-size:11px}}
      .filter-shell{grid-column:1/-1;padding:10px 12px;margin:0 0 8px}.filter-shell[hidden]{display:none!important}
      .filter-toggle{display:flex;align-items:center;gap:10px;width:auto;min-height:42px;max-width:100%;background:var(--av-panel);color:var(--av-text);border-color:var(--av-line);padding:8px 12px;white-space:normal;text-align:left}.filter-toggle span{display:block;min-width:0}.filter-toggle strong{font-size:12px;display:block}.filter-toggle small{display:block;font-size:10px;color:var(--av-muted);font-weight:400;margin-top:2px}.chevron{font-size:16px;flex:none;transition:transform .15s}.filter-toggle[aria-expanded=true] .chevron{transform:rotate(180deg)}
      form{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,110px),1fr));gap:7px;align-items:end}
      label{display:flex;flex-direction:column;min-width:0;gap:3px;font-size:10px;font-weight:600;color:var(--av-muted)}
      input,select,button{min-width:0;width:100%;min-height:34px;font:inherit;font-size:12px;color:var(--av-text);background:var(--av-panel);border:1px solid var(--av-line);border-radius:7px;padding:5px 7px}
      .refresh{min-width:34px;padding:5px 10px;order:10}.extra-filters{display:contents}
      @media(max-width:600px){form{grid-template-columns:repeat(2,minmax(0,1fr))}.refresh{grid-column:1/-1}.topline{gap:8px}.header{gap:8px}.header .version-line{display:block}.filter-toggle{gap:5px;padding:6px 8px}.filter-toggle small{font-size:10px}}
      @media(max-width:350px){.header h2{font-size:16px}.mark{width:42px;height:42px;font-size:27px}.filter-toggle{max-width:105px}}
      button{background:var(--av-accent);color:#152513;font-weight:700;cursor:pointer;border-color:transparent;white-space:nowrap}button:hover{filter:brightness(1.08)}button.filter-toggle{background:var(--av-panel);color:var(--av-text);border-color:var(--av-line);white-space:normal}button:disabled{opacity:.6;cursor:wait}
      :focus-visible{outline:2px solid var(--av-accent);outline-offset:3px}[hidden]{display:none!important}
      .status{font-size:11px;color:var(--av-muted);margin:8px 2px 14px}.status:empty{display:none}.result{display:grid;gap:12px;min-width:0}
      .hero{background:linear-gradient(125deg,#173b29,#28533b 65%,#365c38);border:1px solid #547b4d;color:#f5faee;padding:clamp(18px,3vw,30px);border-radius:20px;display:grid;gap:18px;grid-template-columns:minmax(0,1fr) minmax(0,1fr);align-items:end}
      .total{font-size:clamp(34px,5vw,58px);font-weight:750;line-height:1.12;letter-spacing:-.055em;font-variant-numeric:tabular-nums;margin:7px 0}.hero .muted{color:#d0e4ce}.hero-stats{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}.mini{padding:12px;background:#ffffff0d;border:1px solid #ffffff24;border-radius:12px;min-width:0}.mini strong{display:block;font-size:14px;margin-top:5px;overflow-wrap:anywhere}.mini span{font-size:11px;color:#d0e4ce}
      .trend{display:grid;gap:12px}.section-head{display:flex;align-items:center;justify-content:space-between;gap:8px}.grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12px}.metric{min-height:125px}.metric-head{display:flex;align-items:center;gap:9px;margin-bottom:15px}.glyph{display:grid;place-items:center;width:31px;height:31px;background:#a4d86b1c;color:var(--av-accent);border-radius:9px;font-size:16px;flex:none}.row{display:flex;align-items:baseline;justify-content:space-between;gap:10px;font-size:13px;margin:11px 0 5px}.row span{overflow-wrap:anywhere;min-width:0}.row strong{white-space:nowrap;font-size:12px;font-weight:650;font-variant-numeric:tabular-nums;color:var(--av-text)}
      meter{display:block;width:100%;height:7px;border:0;appearance:none;-webkit-appearance:none;accent-color:var(--av-accent)}meter::-webkit-meter-bar{background:var(--av-line);border:0;border-radius:8px;height:7px}meter::-webkit-meter-optimum-value{background:linear-gradient(90deg,#64ad67,var(--av-accent));border-radius:8px}meter::-moz-meter-bar{background:var(--av-accent);border-radius:8px}.metric-list{max-height:310px;overflow:auto;scrollbar-width:thin}.track{height:8px;border-radius:8px;background:var(--av-line);overflow:hidden}.fill{height:100%;border-radius:8px}.genre-note{font-size:11px;color:var(--av-muted);line-height:1.5;margin-top:12px}.donut-wrap{display:flex;align-items:center;justify-content:center;padding:4px 0 12px}.donut{position:relative;width:112px;height:112px;border-radius:50%;display:grid;place-items:center;flex:none}.donut-hole{width:76px;height:76px;border-radius:50%;background:var(--av-panel);display:grid;place-content:center;text-align:center;font-size:12px;font-weight:700}.donut-hole small{font-size:10px;color:var(--av-muted);font-weight:400}.swatch{display:inline-block;width:8px;height:8px;border-radius:3px;margin-right:6px;vertical-align:1px}
      .plot{position:relative;display:grid;grid-template-columns:44px minmax(0,1fr);gap:7px;min-width:0;padding-top:8px}.y-axis{height:154px;display:flex;flex-direction:column;justify-content:space-between;font-size:11px;color:var(--av-muted);font-variant-numeric:tabular-nums;text-align:right}.plot-body{min-width:0;position:relative;overflow-x:auto;scrollbar-width:thin}.plot-inner{min-width:100%;position:relative}.bar-dates{display:flex;gap:5px;padding-top:7px;align-items:start}.bar-date{flex:1;min-width:0;text-align:center;line-height:1.2;font-size:10px;color:var(--av-muted);font-variant-numeric:tabular-nums}.bar-date span{display:block}.bar-date small{font-size:9px}.event-detail{padding:12px 8px 16px;display:grid;grid-template-columns:minmax(0,1fr);gap:13px;border-bottom:1px solid var(--av-line);align-items:start}.event-detail.has-art{grid-template-columns:92px minmax(0,1fr)}.event-detail[hidden]{display:none!important}.detail-art{width:92px;align-self:start;min-width:0}.detail-art img{display:block;width:100%;height:auto;border-radius:8px}.detail-copy{min-width:0;display:grid;gap:7px;align-content:start;white-space:normal}.detail-copy p{font-size:12px;line-height:1.5;overflow-wrap:anywhere}.detail-copy a{color:var(--av-accent);font-size:11px;overflow-wrap:anywhere}button.event{position:relative;width:100%;background:transparent;color:var(--av-text);border:0;border-bottom:1px solid var(--av-line);border-radius:0;text-align:left;white-space:normal;font-weight:400}button.event[aria-expanded=true]{background:color-mix(in srgb,var(--av-accent) 8%,transparent)}.event-meta,.event-title{text-align:left}@media(max-width:600px){.bar-dates{gap:3px}}.gridlines{position:absolute;inset:0 0 auto;height:154px;display:flex;flex-direction:column;justify-content:space-between;pointer-events:none}.gridlines i{display:block;border-top:1px solid var(--av-line)}.bars{position:relative;display:flex;gap:5px;align-items:end;height:154px;min-width:0;padding:0;border-bottom:1px solid var(--av-line)}.bar-slot{flex:1;min-width:1px;height:100%;display:flex;align-items:end;justify-content:center}.bar{width:100%;max-width:36px;min-width:1px;border-radius:5px 5px 0 0;background:linear-gradient(180deg,var(--av-accent),#4f965c)}.axis{display:flex;justify-content:space-between;gap:8px;font-size:11px;color:var(--av-muted);padding-top:7px}
      .activity{padding:16px}.feed{display:grid;margin-top:8px;gap:2px;max-height:520px;overflow:auto;scrollbar-width:thin}.event{display:grid;grid-template-columns:34px minmax(0,1fr) auto;gap:10px;align-items:center;padding:12px 0;border-bottom:1px solid var(--av-line)}.viewing-habits{margin:0 0 12px}.habit-peak{margin-top:10px;color:var(--av-accent)}.habit-bars,.habit-dates{gap:2px}.habit-bar{background:var(--av-muted);opacity:.65}.habit-bar.peak{background:var(--av-accent);opacity:1}.habit-bars .bar-slot:focus-visible{outline:1px solid var(--av-accent);outline-offset:-1px}.event.has-thumbnail{grid-template-columns:auto minmax(0,1fr) auto}.event-thumbnail{display:block;width:auto;height:auto;max-width:76px;max-height:76px;border-radius:6px}.event-thumbnail[hidden]{display:block!important;position:absolute;width:1px;height:1px;opacity:0;pointer-events:none}.event.has-thumbnail>.glyph{display:none}.event:last-child{border-bottom:0}.event-title{font-size:13px;font-weight:650;overflow-wrap:anywhere;line-height:1.45}.event-meta{color:var(--av-muted);font-size:11px;line-height:1.45;overflow-wrap:anywhere;margin-top:4px}.duration{color:var(--av-accent);font-weight:700;font-size:12px;white-space:nowrap;font-variant-numeric:tabular-nums}.empty{color:var(--av-muted);font-size:13px;padding:12px 0}.loading{opacity:.65}
      @media(min-width:1100px){.grid{grid-template-columns:repeat(3,minmax(0,1fr))}}@media(max-width:600px){ha-card{padding:8px}.header{margin-bottom:12px}.hero{grid-template-columns:minmax(0,1fr);gap:12px;padding:17px}.hero-stats{gap:6px}.mini{padding:9px}.filter-shell,.metric,.activity,.trend{padding:12px;border-radius:14px}.grid{grid-template-columns:repeat(2,minmax(0,1fr));gap:8px}.row{font-size:12px;gap:5px}.row strong{font-size:11px}.metric-head{gap:5px}.glyph{width:26px;height:26px}.event{grid-template-columns:28px minmax(0,1fr) auto;gap:7px}.event.has-thumbnail{grid-template-columns:auto minmax(0,1fr) auto}.event-thumbnail{max-width:60px;max-height:60px}.bars,.y-axis,.gridlines{height:126px}.bars{gap:3px}.plot{grid-template-columns:39px minmax(0,1fr)}.y-axis{font-size:10px}.status{margin-bottom:8px}}
      .bottom-clearance{height:calc(78px + env(safe-area-inset-bottom,0px))}
      .layout-toolbar,.layout-controls,.layout-tile-tools{display:flex;align-items:center;gap:6px;flex-wrap:wrap;margin:8px 0}.layout-toolbar span{font-size:12px;color:var(--av-muted)}.layout-toolbar button,.layout-controls button,.layout-tile-tools button,.layout-controls select,.layout-tile-tools select{width:auto;min-height:36px;font-size:12px}.layout-controls[hidden],.layout-toolbar button[hidden]{display:none!important}.studio-layout{display:grid;grid-template-columns:repeat(12,minmax(0,1fr));gap:12px;align-items:stretch;grid-auto-rows:auto}.layout-tile{min-width:0;grid-column:span 6;display:flex;flex-direction:column;align-self:stretch;min-height:0}.layout-tile>[data-panel]{flex:1 1 auto;min-width:0;min-height:0;box-sizing:border-box}.layout-tile>.layout-tile-tools{flex:0 0 auto}.layout-tile>.metric,.layout-tile>.activity,.layout-tile>.trend{align-content:start}.layout-tile.size-small{grid-column:span 4}.layout-tile.size-full{grid-column:1/-1}.layout-tile-tools{padding:6px;border:1px dashed var(--av-line);border-radius:10px}.layout-tile-tools button:first-child{touch-action:none;cursor:grab}.layout-tile>.hero{height:auto}.layout-tile:not(.size-full)>.hero{grid-template-columns:minmax(0,1fr)}@container(max-width:850px){.layout-tile,.layout-tile.size-small{grid-column:1/-1}} 
      .quick-periods .layout-cog{display:grid;place-items:center;flex:0 0 34px;min-width:34px;min-height:34px;padding:4px;background:transparent;color:var(--av-muted);border:1px solid transparent;border-radius:8px}.layout-cog ha-icon{--mdc-icon-size:21px}.layout-cog[aria-pressed="true"]{color:var(--av-accent);border-color:var(--av-accent)}.layout-toolbar[hidden]{display:none}.layout-tile.drag-source{opacity:.55}.layout-tile.drop-target{outline:2px dashed var(--av-accent);outline-offset:4px;border-radius:12px}.layout-tile-tools button:first-child{user-select:none;-webkit-user-select:none;touch-action:none}.layout-tile-tools button{cursor:pointer}
      /* Stretch the actual content, not just the surrounding tile. */
      .layout-tile>.metric,.layout-tile>.activity,.layout-tile>.trend{display:flex;flex-direction:column;justify-content:flex-start;align-items:stretch}
      .layout-tile>.metric .metric-head,.layout-tile>.activity .section-head,.layout-tile>.trend>h3,.layout-tile>.trend>p,.layout-tile>.trend>.section-head{flex:0 0 auto}
      .layout-tile>.metric .donut-wrap{flex:1 0 auto;min-height:128px;padding:10px 0}
      .layout-tile>.metric .donut{width:clamp(112px,42%,176px);max-width:100%;height:auto;aspect-ratio:1}
      .layout-tile>.metric .donut-hole{width:68%;height:68%;aspect-ratio:1}
      .layout-tile>.metric .metric-list{display:flex;flex-direction:column;flex:1 0 auto;justify-content:space-evenly;gap:8px;max-height:none}
      .layout-tile>.metric .metric-item{flex:0 0 auto;min-width:0}
      .layout-tile>.metric .metric-item .row{margin:3px 0 5px}
      .layout-tile>.metric .genre-note{flex:0 0 auto;margin-top:14px}
      .layout-tile>.metric>.empty,.layout-tile>.trend>.empty,.layout-tile>.activity>.empty{flex:1 0 auto;display:grid;place-content:center;text-align:center}
      .layout-tile>.activity .feed{flex:1 0 auto;align-content:start;max-height:none;overflow:visible}
      .layout-tile>.hero{align-content:center;align-items:stretch}
      .layout-tile>.hero>.hero-stats{align-content:stretch}
      .layout-tile>.viewing-habits{margin-bottom:0}
      @supports(grid-template-rows:subgrid){
        .layout-tile>.trend .plot{flex:1 0 auto;grid-template-rows:minmax(154px,1fr) auto}
        .layout-tile>.trend .y-axis{grid-area:1/1;height:auto;align-self:stretch}
        .layout-tile>.trend .plot-body{grid-column:2;grid-row:1/span 2;display:grid;grid-template-rows:subgrid}
        .layout-tile>.trend .plot-inner{grid-row:1/span 2;display:grid;grid-template-rows:subgrid}
        .layout-tile>.trend .bars{grid-area:1/1;height:auto;min-height:154px}
        .layout-tile>.trend .gridlines{position:static;grid-area:1/1;height:auto;align-self:stretch}
        .layout-tile>.trend .bar-dates{grid-area:2/1}
      }
      @container(max-width:850px){.layout-tile>.metric .donut{width:112px}.layout-tile>.metric .metric-list{gap:4px}}
      /* Use the actual tile width, not the viewport or dashboard width. */
      .layout-tile,.result{container-type:inline-size}
      @container (min-width:700px){
        .layout-tile.size-full>.metric.has-donut,.result>.metric.has-donut{
          display:grid;grid-template-columns:minmax(170px,28%) minmax(0,1fr);grid-template-rows:auto 1fr;
          column-gap:clamp(20px,4cqw,48px);row-gap:8px;align-content:stretch;align-items:center;
        }
        .layout-tile.size-full>.metric.has-donut>.metric-head,.result>.metric.has-donut>.metric-head{grid-column:1/-1;grid-row:1;margin-bottom:4px}
        .layout-tile.size-full>.metric.has-donut>.donut-wrap,.result>.metric.has-donut>.donut-wrap{grid-column:1;grid-row:2;min-height:0;padding:8px 0;align-self:center}
        .layout-tile.size-full>.metric.has-donut .donut,.result>.metric.has-donut .donut{width:clamp(140px,19cqw,220px);max-width:100%;height:auto;aspect-ratio:1}
        .layout-tile.size-full>.metric.has-donut .donut-hole,.result>.metric.has-donut .donut-hole{width:68%;height:68%;aspect-ratio:1}
        .layout-tile.size-full>.metric.has-donut>.metric-list,.result>.metric.has-donut>.metric-list{grid-column:2;grid-row:2;align-self:stretch;display:flex;flex-direction:column;justify-content:center;gap:12px;max-height:none;min-width:0;padding:4px 0}
        .layout-tile.size-full>.metric.has-donut .metric-item .row,.result>.metric.has-donut .metric-item .row{margin:0 0 5px}
      }
      .layout-controls .layout-finish-actions{display:flex;flex-wrap:wrap;align-items:center;justify-content:flex-end;gap:6px;margin-inline-start:auto;max-width:100%}
      .layout-controls .layout-discard{background:#b32632;border-color:#b32632;color:#fff}
      .layout-controls .layout-discard:hover{background:#99202a;border-color:#99202a}
      .layout-controls .layout-discard:focus-visible{outline:2px solid var(--av-text);outline-offset:2px}
      @container(max-width:650px){.layout-controls .layout-finish-actions{flex:1 1 100%}}
      .layout-tile>.metric.has-donut>.donut-wrap{min-height:0;padding:4px 0;align-items:center}
      .layout-tile>.metric.has-donut .donut{width:min(55%,300px);height:auto;aspect-ratio:1}
      .layout-tile>.metric.has-donut.short-breakdown .donut{width:min(70%,350px)}
      .layout-tile>.metric.has-donut>.metric-list{justify-content:center;gap:12px;flex:0 0 auto;padding-top:4px}
      .layout-tile>.metric.has-donut>.metric-head{margin-bottom:4px}
      @container(max-width:340px){.layout-tile>.metric.has-donut .donut{width:min(65%,200px)}.layout-tile>.metric.has-donut.short-breakdown .donut{width:min(75%,220px)}}
      @container(min-width:700px){
        .layout-tile.size-full>.metric.has-donut>.donut-wrap{padding:8px 0}
        .layout-tile.size-full>.metric.has-donut .donut,.layout-tile.size-full>.metric.has-donut.short-breakdown .donut{width:clamp(140px,19cqw,220px);max-width:100%}
        .layout-tile.size-full>.metric.has-donut>.metric-list{align-self:stretch;justify-content:center;padding:4px 0}
      }
      .card-library{width:min(760px,94vw);max-height:88dvh;overflow:auto;box-sizing:border-box;padding:18px;border:1px solid var(--av-line);border-radius:18px;background:var(--av-panel);color:var(--av-text)}
      .card-library::backdrop{background:#0009}.library-header,.library-footer{display:flex;align-items:center;justify-content:space-between;gap:10px}.library-header{margin-bottom:14px}.library-footer{margin-top:14px;justify-content:flex-end;flex-wrap:wrap}
      .library-header h3{font-size:18px}.library-body{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1.3fr);gap:14px}.library-menu{display:flex;flex-direction:column;gap:5px}.library-choice{width:100%;text-align:left;background:transparent;color:var(--av-text);border:1px solid transparent;white-space:normal;font-size:13px}.library-choice.already-added{color:var(--av-muted);opacity:.75}.library-choice:hover,.library-choice:focus-visible{border-color:var(--av-accent)}.library-choice[aria-pressed="true"]{background:color-mix(in srgb,var(--av-accent) 18%,var(--av-panel));border-color:var(--av-accent)}
      .library-preview{border:1px solid var(--av-line);border-radius:12px;padding:14px;min-width:0}.library-description{font-size:13px;color:var(--av-muted);line-height:1.5;margin:8px 0 12px}.library-sample{border:1px solid var(--av-line);border-radius:10px;padding:12px;display:grid;gap:8px;background:color-mix(in srgb,var(--av-panel) 90%,#000)}.library-note{font-size:11px;color:var(--av-muted);display:block;margin-top:10px}
      .library-hero{background:#244a35;border-radius:8px;padding:14px;display:grid;gap:8px;color:#fff}.library-hero strong{font-size:30px}.library-bars{height:100px;display:flex;gap:6px;align-items:flex-end;border-bottom:1px solid var(--av-line)}.library-bars i{flex:1;background:var(--av-accent);border-radius:3px 3px 0 0}.library-donut{width:104px;aspect-ratio:1;border-radius:50%;display:grid;place-items:center;justify-self:center}.library-donut>div{width:65%;aspect-ratio:1;border-radius:50%;background:var(--av-panel);display:grid;place-items:center}.library-metric-label{display:flex;justify-content:space-between;gap:8px}.library-track{height:5px;background:var(--av-line);border-radius:4px;margin-top:4px;overflow:hidden}.library-track>div{height:100%;border-radius:4px}.library-event{display:flex;align-items:center;gap:8px;border-bottom:1px solid var(--av-line);padding:6px 0}.library-event>span{color:var(--av-accent)}.library-event>div{display:grid;gap:3px}.library-event strong{font-size:12px}.library-footer button:disabled{opacity:.5;cursor:not-allowed}
      @media(max-width:620px){.library-body{grid-template-columns:minmax(0,1fr)}.library-menu{max-height:180px;overflow:auto}.card-library{padding:12px}.library-footer{justify-content:space-between}}
      .card-library{width:min(760px,94vw);height:min(620px,88dvh);max-height:88dvh;overflow:hidden}
      .card-library[open]{display:flex;flex-direction:column}
      .card-library .library-header,.card-library .library-footer{flex:0 0 auto}
      .card-library .library-header h3{flex:1;min-width:0}
      .card-library .library-header button,.card-library .library-footer button,.card-library .library-footer select{width:auto;flex:0 0 auto}
      .card-library .library-body{flex:1 1 0;min-height:0;overflow:hidden;grid-template-rows:minmax(0,1fr)}
      .card-library .library-menu,.card-library .library-preview{min-height:0;overflow:auto;scrollbar-gutter:stable}
      .card-library .library-choice{flex:0 0 auto}
      @media(max-width:620px){.card-library{height:min(700px,90dvh);max-height:90dvh}.card-library .library-body{grid-template-rows:minmax(0,38%) minmax(0,1fr)}.card-library .library-menu{max-height:none}.card-library .library-footer{justify-content:flex-end}}
      .insight-stat{display:flex;align-items:center;justify-content:space-between;gap:12px;padding:12px;border:1px solid var(--av-line);border-radius:9px}.insight-stat small{color:var(--av-muted)}.insight-stat strong{font-size:18px}.insight-ranked{display:grid;grid-template-columns:22px minmax(0,1fr) auto;gap:8px;align-items:center;padding:8px 0;border-bottom:1px solid var(--av-line);font-size:13px}.heatmap-grid{display:grid;grid-template-columns:32px repeat(24,minmax(2px,1fr));gap:3px;align-items:center;font-size:10px}.heatmap-cell{aspect-ratio:1;min-height:7px;border-radius:2px}.heatmap-ticks{display:flex;justify-content:space-between;padding-left:32px;font-size:10px;color:var(--av-muted)}
      .viewing-stat-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px;align-content:start}
      .viewing-stat{min-width:0;display:flex;flex-direction:column;justify-content:space-between;gap:8px;padding:12px;background:color-mix(in srgb,var(--av-accent) 5%,var(--av-panel));border:1px solid var(--av-line);border-radius:10px}
      .viewing-stat small{font-size:11px;line-height:1.4;color:var(--av-muted);overflow-wrap:anywhere}
      .viewing-stat strong{font-size:clamp(18px,5cqw,29px);font-variant-numeric:tabular-nums;color:var(--av-text);line-height:1.2}
      @container history-tile (max-width:240px){.viewing-stat-grid{grid-template-columns:minmax(0,1fr)}}
      .library-choice{display:flex;align-items:center;gap:9px}.library-check{flex:0 0 18px;text-align:center;font-size:16px}.library-choice[aria-pressed="true"] .library-check{color:var(--av-accent)}
      .card-info{align-self:flex-end;justify-self:end;max-width:100%;color:var(--av-muted);font-size:11px;line-height:1.5;margin:0;order:99}.card-info summary{cursor:pointer;list-style:none;text-align:right;font-size:15px;line-height:1.2;min-height:22px;min-width:24px}.card-info summary::-webkit-details-marker{display:none}.card-info summary:focus-visible{outline:1px solid var(--av-accent);border-radius:4px}.card-info[open]{align-self:stretch;justify-self:stretch}.card-info p{margin:6px 0 0}.card-info:not([open]){width:24px}.viewing-habits,.insight-panel,.trend{position:relative}
      /* Responsive sizing follows each card's actual width, not the browser window. */
      .result{container-name:history-result}
      .layout-tile{container-name:history-tile}
      .layout-tile>[data-panel],.result>[data-panel]{max-width:100%;min-width:0;overflow-wrap:anywhere}
      .layout-tile>.trend{gap:clamp(8px,2cqw,14px)}
      .layout-tile>.trend.insight-panel{justify-content:flex-start}
      .layout-tile>.insight-panel[data-panel="heatmap"] .heatmap-grid{flex:1 1 auto;grid-template-rows:repeat(7,minmax(16px,1fr));align-items:stretch;min-height:clamp(150px,27cqw,230px)}
      .heatmap-grid{width:100%;min-width:0;box-sizing:border-box;grid-template-columns:clamp(22px,5cqw,34px) repeat(24,minmax(0,1fr));gap:clamp(1px,.45cqw,4px);font-size:clamp(9px,1.5cqw,12px)}
      .heatmap-grid>span:not(.heatmap-cell){align-self:center}
      .heatmap-grid .heatmap-cell{aspect-ratio:auto;min-height:12px;min-width:0}
      .heatmap-ticks{padding-left:clamp(24px,5cqw,38px);gap:3px;font-size:clamp(8px,1.5cqw,11px);flex:none}
      .result>.insight-panel[data-panel="heatmap"] .heatmap-grid{grid-template-rows:repeat(7,minmax(16px,1fr));min-height:clamp(150px,27cqw,240px)}
      .library-sample .heatmap-grid{min-height:100px;grid-template-rows:repeat(7,minmax(10px,1fr))}
      .layout-tile>.insight-panel:not([data-panel="heatmap"]){justify-content:space-between}
      .insight-stat,.insight-ranked,.metric-head,.section-head,.event-detail,.event-title,.event-meta{min-width:0}
      .insight-stat strong{font-size:clamp(13px,3cqw,20px);text-align:right}
      .insight-ranked{grid-template-columns:18px minmax(0,1fr) auto}
      /* Give the feed a preferred size, not a ceiling: taller tiles can use all remaining height. */
      .layout-tile>.activity,.result>.activity{display:flex;flex-direction:column;align-items:stretch;min-height:0}
      .activity>.section-head,.activity>.activity-filters{flex:0 0 auto}
      .layout-tile>.activity .feed,.result>.activity .feed{height:auto;min-height:0;max-height:none;overflow:auto;flex:1 1 clamp(320px,80cqw,620px);overscroll-behavior-y:contain}
      .layout-tile>.metric .metric-list{max-height:clamp(220px,65cqw,420px);overflow:auto;flex:1 1 auto}
      .layout-tile>.hero .mini{padding:clamp(8px,2cqw,14px)}
      .layout-tile>.hero .total{font-size:clamp(28px,7cqw,58px)}
      .layout-tile>.metric .donut-wrap{flex:0 1 auto}
      .layout-tile>.metric.has-donut .donut{width:clamp(100px,46cqw,260px);max-width:85%}
      .layout-tile>.metric.has-donut.short-breakdown .donut{width:clamp(110px,55cqw,290px);max-width:85%}
      @container history-result (min-width:540px) and (max-width:850px){
        .layout-tile.size-half,.layout-tile.size-small{grid-column:span 6}
        .layout-tile.size-full{grid-column:1/-1}
      }
      @container history-result (max-width:539px){.layout-tile,.layout-tile.size-small,.layout-tile.size-half,.layout-tile.size-full{grid-column:1/-1}}
      @container (max-width:420px){
        [data-panel]{padding:12px;gap:8px}
        .hero{grid-template-columns:minmax(0,1fr)}
        .hero-stats{gap:6px}
        .mini strong{font-size:12px}
        .metric-head h3,.section-head h3,[data-panel]>h3{font-size:14px}
        .metric-head{gap:6px}
        .glyph{width:25px;height:25px}
        .row{font-size:12px;gap:5px}
        .row strong{font-size:11px}
        .insight-stat{padding:8px;gap:7px;flex-wrap:wrap}
        .insight-ranked{font-size:11px;gap:5px}
        .event.has-thumbnail{grid-template-columns:minmax(32px,44px) minmax(0,1fr) auto;gap:7px}
        .event-thumbnail{max-width:44px;max-height:66px}
        .event-detail.has-art{grid-template-columns:minmax(0,1fr)}
        .plot{grid-template-columns:32px minmax(0,1fr);gap:5px}
        .bar-date{font-size:9px}
        .heatmap-ticks{font-size:8px}
        .layout-tile>.insight-panel[data-panel="heatmap"] .heatmap-grid{min-height:144px}
      }
      @container (min-width:700px){
        .layout-tile>.metric.has-donut{display:grid;grid-template-columns:minmax(140px,30%) minmax(0,1fr);grid-template-rows:auto 1fr auto;gap:8px clamp(16px,3cqw,40px);align-items:center}
        .layout-tile>.metric.has-donut>.metric-head{grid-column:1/-1;grid-row:1}
        .layout-tile>.metric.has-donut>.donut-wrap{grid-column:1;grid-row:2}
        .layout-tile>.metric.has-donut>.metric-list{grid-column:2;grid-row:2}
        .layout-tile>.metric.has-donut .donut,.layout-tile>.metric.has-donut.short-breakdown .donut{width:clamp(140px,22cqw,260px);max-width:100%}
      }
      .layout-tile.size-xs{grid-column:span 3}
      .layout-tile.size-xs>.layout-tile-tools{gap:4px;padding:4px}
      .layout-tile.size-xs>.layout-tile-tools button,.layout-tile.size-xs>.layout-tile-tools select{min-height:32px;min-width:0;max-width:100%;font-size:11px;padding:5px 6px}
      .layout-tile.size-xs>.hero{grid-template-columns:minmax(0,1fr)}
      .layout-tile.size-xs .hero-stats{grid-template-columns:minmax(0,1fr)}
      @container history-result (min-width:851px) and (max-width:1119px){.layout-tile.size-xs{grid-column:span 4}}
      @container history-result (min-width:540px) and (max-width:850px){.layout-tile.size-xs{grid-column:span 6}}
      @container history-result (max-width:539px){.layout-tile.size-xs{grid-column:1/-1}}
      @container history-tile (max-width:260px){
        .layout-tile>[data-panel]{padding:10px}
        .layout-tile .insight-ranked{grid-template-columns:14px minmax(0,1fr);gap:3px}
        .layout-tile .insight-ranked strong{grid-column:2;text-align:left}
        .layout-tile .heatmap-grid{grid-template-columns:20px repeat(24,minmax(0,1fr));gap:1px}
        .layout-tile .heatmap-ticks{padding-left:21px;font-size:8px}
        .layout-tile .row{flex-wrap:wrap}
      }
      .habit-dates .bar-date{white-space:nowrap;overflow-wrap:normal;word-break:normal}
      @container history-tile (max-width:420px){.habit-dates .bar-date{font-size:9px;overflow:visible}.habit-dates{gap:0}.layout-tile .habit-bars{gap:1px}}
      /* Content determines each activity row height; scrolling belongs to the feed only. */
      .activity .feed{display:flex;flex-direction:column;align-items:stretch;justify-content:flex-start;min-height:0;gap:2px}
      .activity .feed>button.event{flex:0 0 auto;height:auto;max-height:none;min-height:0;box-sizing:border-box;align-items:center;align-content:start;padding:10px 0}
      .activity .feed>.event-detail{flex:0 0 auto;height:auto;min-height:0}
      .activity .event>div{min-width:0;max-width:100%;align-self:center;overflow-wrap:anywhere}
      .activity .event-title,.activity .event-meta{white-space:normal;overflow-wrap:anywhere;word-break:normal}
      .activity .event-thumbnail:not([hidden]){object-fit:contain;align-self:center;flex:none}
      :host([studio-standalone]) .brand-copy{flex-direction:row;flex-wrap:wrap;align-items:baseline;justify-content:flex-start;column-gap:10px;row-gap:3px}
      :host([studio-standalone]) .version-line{margin:0}
      .studio-layout{position:relative}
      .studio-layout.is-editing{margin-top:20px;row-gap:14px;padding-block:12px 24px;grid-auto-flow:row}
      .studio-layout.is-editing>.row-move-tools{grid-column:1/-1;min-width:0;display:flex;align-items:center;flex-wrap:wrap;gap:6px;padding:8px 12px;margin:24px 0 0;border:1px solid var(--av-line);border-top:2px solid var(--av-accent);border-radius:9px;background:var(--av-panel);color:var(--av-text)}
      .studio-layout.is-editing>.row-move-tools.is-first{margin-top:0}
      .row-move-tools>span{flex:1 1 auto;font-size:13px;font-weight:700;white-space:nowrap}
      .row-move-tools button span{font-size:11px;font-weight:600;white-space:nowrap}
      .studio-layout.is-editing>.layout-tile>.layout-tile-tools{margin:0 0 8px}
      .studio-layout.is-editing>.layout-row-break[hidden]{display:none!important}
      .row-move-tools button{width:auto;min-height:32px;display:inline-flex;align-items:center;gap:4px;padding:4px 7px;font-size:11px}
      .row-move-tools button ha-icon{--mdc-icon-size:18px}
      .row-move-tools button:disabled{cursor:default;opacity:.35}
      .row-move-tools[hidden]{display:none!important}
      .layout-row-break{grid-column:1/-1;height:0;margin-block:-6px;pointer-events:none}
      .row-drop-indicator{position:absolute;left:0;right:0;height:24px;transform:translateY(-50%);display:grid;place-items:center;background:var(--av-panel);border:1px dashed var(--av-accent);z-index:5;pointer-events:none;text-align:center;font-size:11px;font-weight:700;color:var(--av-accent);line-height:1;box-shadow:0 0 6px var(--av-accent);border-radius:6px}
      .row-drop-indicator[hidden]{display:none}
      :host([history-theme]:not([history-theme="avocado"])){--av-accent:var(--ht-accent);--av-panel:var(--ht-panel);--av-line:var(--ht-line);--av-text:var(--ht-text);--av-muted:var(--ht-muted)}
      :host([history-theme]:not([history-theme="avocado"])) ha-card{background:var(--ht-canvas);border-radius:17px}
      :host([history-theme]:not([history-theme="avocado"])) .hero,:host([history-theme]:not([history-theme="avocado"])) .library-hero{background:linear-gradient(125deg,var(--ht-start),var(--ht-end));color:var(--ht-hero-ink);border-color:var(--av-line)}
      :host([history-theme]:not([history-theme="avocado"])) .hero .muted,:host([history-theme]:not([history-theme="avocado"])) .hero .eyebrow,:host([history-theme]:not([history-theme="avocado"])) .mini span{color:var(--ht-hero-ink)}
      :host([history-theme]:not([history-theme="avocado"])) .mark{background:var(--ht-start);border-color:var(--av-line)}
      :host([history-theme]:not([history-theme="avocado"])) .glyph{background:color-mix(in srgb,var(--av-accent) 15%,transparent)}
      :host([history-theme]:not([history-theme="avocado"])) button:not(.layout-discard):not(.filter-toggle):not(.event):not(.library-choice):not(.theme-choice):not(.layout-cog):not(.quick-period),:host([history-theme]:not([history-theme="avocado"])) button.quick-period[aria-pressed=true]{color:var(--ht-ink)}
      :host([history-theme]:not([history-theme="avocado"])) .bar:not(.habit-bar){background:linear-gradient(180deg,var(--av-accent),var(--ht-chart))}
      .history-theme-dialog .theme-settings-body{flex:1 1 auto;min-height:0;overflow:auto;display:grid;gap:12px;align-content:start}
      .theme-options{display:grid;grid-template-columns:repeat(auto-fit,minmax(115px,1fr));gap:8px}
      .theme-choice{display:grid;gap:8px;justify-items:start;background:var(--av-panel);color:var(--av-text);border:1px solid var(--av-line);border-radius:9px;padding:10px;white-space:normal}
      .theme-choice[aria-pressed=true]{border-color:var(--av-accent);outline:1px solid var(--av-accent)}
      .theme-swatches{display:flex;gap:5px}.theme-swatches i{width:19px;height:19px;border-radius:5px;border:1px solid var(--av-line)}
      .theme-colors{display:grid;gap:6px}.theme-colors[hidden]{display:none}
      .theme-color-row{display:grid;grid-template-columns:minmax(0,1fr) 38px 82px;align-items:center;gap:8px;padding:5px 8px;background:var(--av-panel);border:1px solid var(--av-line);border-radius:8px;font-size:12px;color:var(--av-text)}
      .theme-color-row input[type=color]{width:38px;height:32px;min-height:32px;padding:3px;cursor:pointer}
      .theme-color-row input[type=text]{font-family:monospace;min-height:32px}
      .theme-preview{display:grid;gap:8px;background:var(--ht-canvas,var(--av-panel));border:1px solid var(--av-line);border-radius:12px;padding:12px}
      .theme-preview-hero{display:grid;gap:5px;border-radius:8px;padding:12px;background:linear-gradient(125deg,var(--ht-start),var(--ht-end));color:var(--ht-hero-ink)}.theme-preview-hero strong{font-size:25px}
      .theme-preview-chart{display:flex;align-items:flex-end;gap:6px;height:65px;background:var(--av-panel);border-radius:8px;padding:7px}
      .theme-preview-chart i{flex:1;background:linear-gradient(var(--av-accent),var(--ht-chart));border-radius:3px 3px 0 0}
      :host{container-type:inline-size}
      @container (max-width:850px){.topline{grid-template-columns:minmax(0,1fr);gap:8px}.header{gap:10px}.header h2{font-size:20px;overflow-wrap:normal;word-break:normal}.mark{width:42px;height:42px;font-size:27px;border-radius:12px}.version-line{white-space:normal}.quick-periods{grid-row:2;grid-column:1/-1;width:100%;flex-wrap:wrap;gap:3px}button.quick-period{flex:1 1 auto;min-width:0;padding:7px 5px;font-size:12px}.quick-periods .filter-toggle{flex:0 1 auto;min-width:0}.hero{grid-template-columns:minmax(0,1fr);padding:16px;gap:12px}.total{font-size:38px}.grid{grid-template-columns:minmax(0,1fr)}form{grid-template-columns:repeat(2,minmax(0,1fr))}.refresh{grid-column:1/-1}}
      :host([studio-standalone]) ha-card{padding:8px}:host([studio-standalone]) .bottom-clearance{height:0}:host([studio-standalone]) .topline{grid-template-columns:minmax(0,1fr)}:host([studio-standalone]) .mark{display:none}:host([studio-standalone]) .header h2{font-size:19px;overflow-wrap:normal}:host([studio-standalone]) .quick-periods{grid-row:2;grid-column:1/-1;flex-wrap:wrap}:host([studio-standalone]) .version-line{white-space:normal}

      @media(max-width:350px){.grid{grid-template-columns:minmax(0,1fr)}}
      /* Expanded activity: compact title-only header and full-width artwork. */
      .activity .feed>button.event[aria-expanded="true"]{grid-template-columns:minmax(0,1fr);gap:0;min-height:36px;padding:7px 8px;align-items:center}
      .activity .feed>button.event[aria-expanded="true"]>.event-thumbnail,.activity .feed>button.event[aria-expanded="true"]>.glyph,.activity .feed>button.event[aria-expanded="true"]>.duration,.activity .feed>button.event[aria-expanded="true"] .event-meta{display:none!important}
      .activity .feed>button.event[aria-expanded="true"] .event-title{margin:0;line-height:1.4}
      .activity .feed>.event-detail,.activity .feed>.event-detail.has-art{grid-template-columns:minmax(0,1fr);padding:0 0 14px;gap:12px;min-width:0}
      .activity .feed>.event-detail .detail-art{width:100%;max-width:100%;min-width:0}
      .activity .feed>.event-detail .detail-art img{display:block;width:100%;height:auto;max-width:100%;object-fit:contain;border-radius:0 0 8px 8px}
      .activity .feed>.event-detail .detail-copy{padding:0 8px}
      .activity .feed>.event-detail .detail-copy>h3{display:none}
    `);
    const card = element("ha-card", root);
    const topline=element("div",card);topline.className="topline";
    const header = element("div",topline);header.className="header";
    const mark=element("div",header,"🥑");mark.className="mark";mark.setAttribute("aria-hidden","true");
    const heading=element("div",header);heading.className="brand-copy";
    element("h2",heading,this.config.title || (this.config.panel==="overview"?"AvoCARDo History":panelModes.find(([key])=>key===this.config.panel)?.[1]||"AvoCARDo History"));
    this.versionLine=element("p",heading,this.config.panel==="overview"?"v"+frontendVersion:"");this.versionLine.className="version-line";
    const quick=element("div",topline);quick.className="quick-periods";quick.setAttribute("role","group");quick.setAttribute("aria-label","History period");
    if(this.config.panel==="overview"){
      this.layoutButton=element("button",quick);this.layoutButton.type="button";this.layoutButton.className="layout-cog";this.layoutButton.title="Edit dashboard";this.layoutButton.setAttribute("aria-label","Edit dashboard");this.layoutButton.setAttribute("aria-pressed","false");const cog=element("ha-icon",this.layoutButton);cog.setAttribute("icon","mdi:cog-outline");this.layoutButton.addEventListener("click",()=>this.startLayoutEdit());
    }
    const quickButtons=new Map();
    const availableQuickPeriods=quickPeriodsFor(this.config.panel);
    let selectedPeriod=availableQuickPeriods.some(([key])=>key===this.config.period)?this.config.period:this.config.panel==="comparison"&&this.config.period==="all"?"year":"month",appliedPeriod=selectedPeriod;
    const paintQuick=()=>{for(const [key,button] of quickButtons)button.setAttribute("aria-pressed",String(key===appliedPeriod));};
    for(const [key,label] of availableQuickPeriods){
      const button=element("button",quick,label);button.type="button";button.className="quick-period";quickButtons.set(key,button);
      button.setAttribute("aria-pressed",String(key===appliedPeriod));
    }
    const exportButton=element("button",quick,"⇩");exportButton.type="button";exportButton.className="layout-cog";exportButton.title="Export history";exportButton.setAttribute("aria-label","Export history");exportButton.addEventListener("click",()=>this.openHistoryExport());
    const refreshButton=element("button",quick,"↻");refreshButton.type="button";refreshButton.className="layout-cog";refreshButton.title="Refresh history";refreshButton.setAttribute("aria-label","Refresh history");refreshButton.addEventListener("click",()=>{if(!this.submitButton?.disabled&&!this.layoutDraft)this.form?.requestSubmit();});
    const toggle=element("button",quick);toggle.type="button";toggle.className="filter-toggle";toggle.setAttribute("aria-expanded","false");toggle.setAttribute("aria-controls","av-filter-panel");
    const toggleText=element("span",toggle);element("strong",toggleText,"Filters");this.filterSummary=element("small",toggleText,"");this.filterSummary.hidden=true;
    element("span",toggle,"⌄").className="chevron";
    const shell=element("div",card);shell.className="filter-shell";shell.id="av-filter-panel";shell.hidden=true;
    const setOpen=open=>{shell.hidden=!open;toggle.setAttribute("aria-expanded",String(open));};
    toggle.addEventListener("click",()=>setOpen(shell.hidden));
    const form = element("form", shell);
    this.form=form;
    const choose = (label, choices, parent=form) => {
      const select = element("select", element("label", parent, label));
      for (const [v,t] of choices) element("option", select, t).value = v;
      return select;
    };
    this.period = choose("Additional date range", [["","Use quick period"],["yesterday","Yesterday"],["year","Year"],["custom","Custom"]]);
    const submit = element("button", form, "Refresh");
    submit.type="submit";submit.className="refresh";submit.setAttribute("aria-label","Refresh history");this.submitButton=submit;
    const extra=element("div",form);extra.className="extra-filters";
    const dates = ["Start date", "End date"].map(label => {
      const wrapper = element("label", extra, label);
      wrapper.hidden = true;
      const input = element("input", wrapper);
      input.type = "date";
      return input;
    });
    const syncDates=()=>{
      if(this.period.value==="custom")setOpen(true);
      for (const input of dates) {
        input.parentElement.hidden = this.period.value !== "custom";
        input.required = !input.parentElement.hidden;
      }
    };
    this.period.addEventListener("change",syncDates);
    this.filters = Object.fromEntries(dimensions.map(([key, label]) => [key, choose(label, [["","All"]],extra)]));
    this.status = element("p", card, "Loading retained history…");
    this.status.className="status";
    this.status.setAttribute("role", "status");
    if(this.config.panel==="overview"){
      this.layoutBar=element("div",card);this.layoutBar.className="layout-toolbar";
      this.layoutBar.hidden=true;
      this.layoutStatus=element("span",this.layoutBar);this.layoutStatus.setAttribute("role","status");
      this.layoutControls=element("div",card);this.layoutControls.className="layout-controls";this.layoutControls.hidden=true;
    }
    this.result = element("div", card);this.result.className="result";
    const clearance=element("div",card);clearance.className="bottom-clearance";clearance.setAttribute("aria-hidden","true");
    let appliedFilters={};
    for(const [key,button] of quickButtons)button.addEventListener("click",()=>{
      selectedPeriod=key;
      this.period.value="";
      syncDates();
      for(const [name,select] of Object.entries(this.filters))select.value=appliedFilters[name]||"";
      form.requestSubmit();
    });
    form.addEventListener("submit", async event => {
      event.preventDefault();
      if (!this.connection) return;
      this.initialLoaded=true;
      const id = ++this.request;
      const query = {period: this.period.value||selectedPeriod};
      for (const [key, select] of Object.entries(this.filters)) if (select.value) query[key] = select.value;
      if (query.period === "custom") [query.start, query.end] = dates.map(input => input.value);
      try {
        this.status.textContent = "Reading household history…";
        this.result.classList.add("loading");submit.disabled=true;
        const args = {type: "avocardo_history/overview", query};
        if (this.config.entry_id) args.entry_id = this.config.entry_id;
        const result = await requestOverview(this.connection,args);
        if (id === this.request && this.isConnected){
          this.lastQuery={...query};this.cardResults.clear();this.compareData=null;this.comparisonNote="";this.show(result);this.loadExtendedData(query,result,id);
          const count=dimensions.filter(([key])=>Boolean(query[key])).length;
          appliedPeriod=query.period;
          if(quickButtons.has(query.period))selectedPeriod=query.period;
          appliedFilters=Object.fromEntries(dimensions.filter(([key])=>query[key]).map(([key])=>[key,query[key]]));
          paintQuick();
          const rangeName=quickButtons.has(query.period)?"":(periods.find(([value])=>value===query.period)?.[1]||query.period);
          this.filterSummary.textContent=[rangeName,count?count+" active":""].filter(Boolean).join(" · ");this.filterSummary.hidden=!this.filterSummary.textContent;
          setOpen(false);
        }
      } catch {
        if (id === this.request && this.isConnected)
          this.status.textContent = "History unavailable. Check access, configuration and date range.";
      } finally {
        if(id===this.request){submit.disabled=false;this.result.classList.remove("loading");}
      }
    });
  }

  deviceLabel(key) {
    return this.connection?.states?.[key]?.attributes?.friendly_name?.replace(/\s+(?:AvoCARDo\s+(?:Bridge\s+)?state)$/i,"") || key;
  }

  duration(seconds) {
    const n=Math.max(0,Number(seconds)||0);
    if(n<3600) return minutes(n);
    const rounded=Math.round(n/60);
    return Math.floor(rounded/60)+"h "+String(rounded%60).padStart(2,"0")+"m";
  }

  show(data) {
    this.rowObserver?.disconnect();
    this.loadHistoryTheme();
    this.latestData=data;
    this.result.replaceChildren();
    this.status.textContent = "";
    this.versionLine.textContent=(this.config.panel==="overview"?"v"+frontendVersion+" - ":"")+"Updated "+new Intl.DateTimeFormat("en-GB",{day:"2-digit",month:"short",year:"numeric",hour:"2-digit",minute:"2-digit",hourCycle:"h23",timeZone:data.zone}).format(new Date()).replace(",","");
    const total=Math.max(0,Number(data.seconds)||0);
    const wants=key=>this.config.panel==="overview"||this.config.panel===key;
    if(wants("totals")){
    const hero=element("section",this.result);hero.className="hero";hero.dataset.panel="totals";
    const primary=element("div",hero);
    element("div",primary,historyCardTitle("totals")).className="eyebrow";
    element("div",primary,this.duration(total)).className="total";
    element("p",primary,data.from===data.to?data.from:data.from+" – "+data.to).className="muted";
    const minis=element("div",hero);minis.className="hero-stats";
    for(const [key,title] of [["provider","Top provider"],["device","Top device"],["type","Top content"],["genre","Top genre"]]){
      const mini=element("div",minis);mini.className="mini";
      element("span",mini,title);
      const top=Object.entries(data.breakdowns?.[key]||{}).filter(([name])=>key!=="genre"||knownGenre(name)).sort((a,b)=>b[1]-a[1])[0];
      element("strong",mini,top?this.displayLabel(key,top[0]):"—");
    }
    }
    for(const [key,select] of Object.entries(this.filters)){
      const previous=select.value;select.replaceChildren();element("option",select,"All").value="";
      const options=new Set(data.options?.[key]||[]);if(previous)options.add(previous);
      for(const value of options)if(key!=="genre"||knownGenre(value))element("option",select,this.displayLabel(key,value)).value=value;
      select.value=key==="genre"&&previous&&!knownGenre(previous)?"":previous;
    }
    if(wants("trend")){
    const trend=element("section",this.result);trend.className="trend";trend.dataset.panel="trend";
    const trendHead=element("div",trend);trendHead.className="section-head";
    element("h3",trendHead,historyCardTitle("trend"));
    const daily=Object.entries(data.daily||{}).sort(([a],[b])=>a.localeCompare(b));
    const active=daily.filter(([,v])=>Number(v)>0).length;
    element("span",trendHead,active+" active "+(active===1?"day":"days")).className="muted";
    if(daily.length){
      // Long retained ranges are grouped into consecutive calendar buckets so
      // the chart stays readable on phones; all totals remain exact.
      const stride=Math.max(1,Math.ceil(daily.length/31));const grouped=[];
      for(let k=0;k<daily.length;k+=stride){const part=daily.slice(k,k+stride);grouped.push([part[0][0],part[part.length-1][0],part.reduce((sum,x)=>sum+Math.max(0,Number(x[1])||0),0)]);}
      // Round the hour scale upwards to readable steps without clipping or distorting values.
      const peakHours=Math.max(0,...grouped.map(x=>x[2]/3600));
      const rawStep=Math.max(peakHours/4,.025),magnitude=10**Math.floor(Math.log10(rawStep));
      const step=([1,2,2.5,5,10].find(n=>n*magnitude>=rawStep)||10)*magnitude;
      const maxHours=4*step;
      const plot=element("div",trend);plot.className="plot";
      const y=element("div",plot);y.className="y-axis";y.setAttribute("aria-label","Playback hours");
      for(let n=4;n>=0;n--)element("span",y,new Intl.NumberFormat(undefined,{maximumFractionDigits:3}).format(n*step)+" h");
      const viewport=element("div",plot);viewport.className="plot-body";
      const body=element("div",viewport);body.className="plot-inner";body.style.minWidth="max(100%, "+(grouped.length*(stride===1?38:66))+"px)";
      const lines=element("div",body);lines.className="gridlines";lines.setAttribute("aria-hidden","true");for(let n=0;n<5;n++)element("i",lines);
      const bars=element("div",body);bars.className="bars";bars.setAttribute("role","img");bars.setAttribute("aria-label","Playback hours by "+(stride===1?"day":"date group"));
      for(const [start,end,value] of grouped){const slot=element("div",bars);slot.className="bar-slot";const bar=element("div",slot);bar.className="bar";bar.style.height=(100*value/3600/maxHours)+"%";slot.title=(start===end?start:start+" – "+end)+": "+this.duration(value);}
      const axis=element("div",body);axis.className="bar-dates";
      const dateLabel=iso=>new Intl.DateTimeFormat(undefined,{day:"numeric",month:"short",timeZone:"UTC"}).format(new Date(iso+"T00:00:00Z"));
      for(const [start,end,value] of grouped){
        const label=element("div",axis);label.className="bar-date";label.title=start===end?start:start+" – "+end;
        element("span",label,dateLabel(start));
        if(start!==end)element("small",label,"– "+dateLabel(end));
        label.setAttribute("aria-label",label.title+": "+this.duration(value));
      }
      if(stride>1)this.cardNote(trend,"Hours per "+stride+"-day group (last group may be shorter)");

    }else element("p",trend,"No recorded viewing").className="empty";
    }
    if(wants("habits"))this.viewingHabits(this.result,data);
    if(["overview","provider","device","type","genre","film_genres","tv_genres"].includes(this.config.panel)){
    const grid=element("div",this.result);grid.className="grid";
    const groups=data.breakdowns||{};
    for(const [key,label,icon] of [["provider","Apps used","▶"],["device","Devices used","▣"],["type","Content types","▤"]])
      if(wants(key))this.chart(grid,historyCardTitle(key),Object.entries(groups[key]||{}),key,icon,total);
    for(const [key,label,kind,icon] of [["film_genres","Film genres","film","◉"],["tv_genres","TV show genres","episode","▣"]]){
      if(!wants(key))continue;
      const available=Object.prototype.hasOwnProperty.call(groups,key);
      this.chart(grid,historyCardTitle(key),Object.entries(groups[key]||{}),key,icon,Number(groups.type?.[kind])||0,available?Number(data.unclassified?.[kind])||0:null);
    }
    if(wants("genre"))this.chart(grid,historyCardTitle("genre"),Object.entries(groups.genre||{}),"genre","♫",total);
    }
    if(wants("recent")){
    const allRecent=Array.isArray(data.recent)?data.recent:[];
    const log=element("section",this.result);log.className="activity";log.dataset.panel="recent";const head=element("div",log);head.className="section-head";element("h3",head,historyCardTitle("recent"));const toggle=element("button",head,"Filters ▾");toggle.type="button";toggle.className="filter-toggle";toggle.setAttribute("aria-expanded","false");
    const panel=element("div",log);panel.className="filter-shell";panel.hidden=true;
    toggle.addEventListener("click",()=>{panel.hidden=!panel.hidden;toggle.setAttribute("aria-expanded",String(!panel.hidden));});
    const controls={};
    for(const [key,label] of [["provider","Source"],["device","Device"]]){
      const wrap=element("label",panel,label+" ");const select=element("select",wrap);controls[key]=select;
      const all=element("option",select,"All");all.value="";
      for(const value of [...new Set(allRecent.map(r=>r[key]).filter(Boolean))].sort()){const opt=element("option",select,key==="device"?this.deviceLabel(value):value);opt.value=value;}
    }
    const reset=element("button",panel,"Reset");reset.type="button";reset.addEventListener("click",()=>{for(const select of Object.values(controls))select.value="";draw();});
    const feed=element("div",log);feed.className="feed";
    const draw=()=>{feed.replaceChildren();const recent=allRecent.filter(r=>Object.entries(controls).every(([k,v])=>!v.value||r[k]===v.value)).slice(0,recentLimit);
    toggle.textContent="Filters"+(Object.values(controls).some(v=>v.value)?" •":"")+" ▾";
    if(!recent.length)element("p",feed,"No matching activity").className="empty";
    for(const activity of recent){
      const event=element("button",feed);event.className="event";event.type="button";event.setAttribute("aria-expanded","false");event._avocardoActivity=activity;
      element("span",event,activity.type==="music"?"♫":"▶").className="glyph";
      this.activityThumbnail(event,activity);
      const body=element("div",event);
      element("p",body,activity.display_title||activity.title||this.displayLabel("type",activity.type)||"Media activity").className="event-title";
      const date=new Intl.DateTimeFormat(undefined,{dateStyle:"medium",timeStyle:"short",timeZone:data.zone}).format(new Date(activity.last_seen*1000));
      element("p",body,[activity.provider,this.deviceLabel(activity.device),date].filter(Boolean).join(" · ")).className="event-meta";
      element("span",event,this.duration(activity.seconds)+"  ›").className="duration";
      const detail=element("div",feed);detail.className="event-detail";detail.hidden=true;
      event.addEventListener("click",()=>this.toggleActivity(feed,event,detail,activity,date));
    }
    };for(const select of Object.values(controls))select.addEventListener("change",draw);draw();
    }
    for(const key of ["heatmap","ranked","comparison","insights","music"])if(wants(key))this.renderInsight(this.result,key,data);
    if(this.config.panel==="overview"){this.arrangeLayout();this.loadServerLayout();}
    if(this.config.panel!=="overview"){const selected=[...this.result.querySelectorAll("[data-panel]")].find(node=>node.dataset.panel===this.config.panel);if(selected)this.result.replaceChildren(selected);else{this.result.replaceChildren();element("p",this.result,"Panel unavailable");}}
  }

  renderInsight(parent,key,data){
    const section=element("section",parent);section.className="trend insight-panel";section.dataset.panel=key;
    element("h3",section,historyCardTitle(key));
    const note=text=>this.cardNote(section,text);
    const empty=text=>element("p",section,text).className="empty";
    const daily=Object.entries(data.daily||{}),total=Math.max(0,Number(data.seconds)||0);
    const stat=(label,value)=>{const box=element("div",section);box.className="insight-stat";element("small",box,label);element("strong",box,value);};
    if(key==="heatmap"){
      const heat=data.insights?.heatmap;
      if(!Array.isArray(heat)||heat.length!==7||heat.some(row=>!Array.isArray(row)||row.length!==24)){empty("Requires the upgraded History integration with retained weekday/hour records.");return;}
      const max=Math.max(1,...heat.flat().map(Number));const chart=element("div",section);chart.className="heatmap-grid";
      for(let y=0;y<7;y++){element("span",chart,["Mon","Tue","Wed","Thu","Fri","Sat","Sun"][y]);for(let h=0;h<24;h++){const cell=element("span",chart);const value=Math.max(0,Number(heat[y][h])||0);cell.className="heatmap-cell";cell.style.backgroundColor="rgba(var(--ht-rgb,132,190,81),"+(value?0.12+0.88*value/max:.04)+")";cell.title=["Mon","Tue","Wed","Thu","Fri","Sat","Sun"][y]+" "+String(h).padStart(2,"0")+":00 — "+this.duration(value);cell.setAttribute("aria-label",cell.title);}}
      const ticks=element("div",section);ticks.className="heatmap-ticks";for(const label of ["00:00","06:00","12:00","18:00","23:00"])element("span",ticks,label);
      note("Recorded video playback only · local time · darker cells indicate less viewing.");if(data.video_hours?.unknown_seconds>0)note("Partial hourly coverage: "+this.duration(data.video_hours.unknown_seconds)+" has no retained clock hour.");
    }else if(key==="ranked"){
      // Keep the original panel identifier, preserving every saved layout.
      const stats=data.insights?.viewing_stats;
      const counts=stats&&typeof stats==="object"?stats:null;
      const grid=element("div",section);grid.className="viewing-stat-grid";
      const metric=(label,value)=>{const box=element("div",grid);box.className="viewing-stat";element("small",box,label);element("strong",box,value);};
      const valid=n=>Number.isSafeInteger(n)&&n>=0;
      const minimum=(n,partial)=>valid(n)?(partial?(n>0?"≥ "+n:"—"):String(n)):"—";
      const incomplete=Boolean(data.pending_unavailable||data.snapshot_may_be_stale||data.cached_ms||Number(data.pending_seconds)>0);
      const titleSets={film:new Set(),episode:new Set(),video:new Set()},series=new Set();
      const recent=(Array.isArray(data.recent)?data.recent:[]).filter(x=>["film","episode","video","live_tv"].includes(x.type)&&Number(x.seconds)>0);
      // Compatibility with older HA integrations: never turn a bounded ranking into
      // an exact total, never count pause/resume as different titles.
      const rows=[...(Array.isArray(data.insights?.ranked)?data.insights.ranked:[]),...recent];
      for(const row of rows){
        const title=typeof row.title==="string"?row.title.trim().toLocaleLowerCase():"";
        if(title&&titleSets[row.type])titleSets[row.type].add(title);
        if(row.type==="episode"){
          const name=row.details?.series_name||row.series_name;
          if(typeof name==="string"&&name.trim())series.add(name.trim().toLocaleLowerCase());
        }
      }
      for(const [label,field,kind] of [["Films played","films","film"],["TV episodes played","episodes","episode"],["Online videos played","videos","video"]]){
        metric(label,counts?minimum(counts[field],counts.titles_partial!==false||incomplete):minimum(titleSets[kind].size,true));
      }
      metric("Different TV series",counts?minimum(counts.series,counts.series_partial!==false||incomplete):minimum(series.size,true));
      const fullAverage=counts&&valid(counts.video_sessions)&&counts.video_sessions>0&&Number.isFinite(counts.video_seconds)&&counts.video_seconds>=0&&!incomplete;
      metric(fullAverage?"Average session":"Avg recent session",fullAverage?this.duration(counts.video_seconds/counts.video_sessions):recent.length?this.duration(recent.reduce((sum,row)=>sum+Number(row.seconds),0)/recent.length):"—");
      metric("Active playback days",String(daily.filter(([,v])=>Number(v)>0).length));
      note("Distinct recorded titles, not finished programmes. Pause and resume does not count a title twice. Active days include all selected media.");
      if(!counts||incomplete||counts.titles_partial||counts.series_partial)note("≥ means at least this many identified titles. Missing values (—) require retained title or series metadata. Older household reports and pending sync can limit coverage; recent-session averages use the retained recent entries only.");
    }else if(key==="music"){
      for(const [kind,label] of [["music","Music"],["podcast","Podcasts"],["audiobook","Audiobooks"]])stat(label,this.duration(Number(data.breakdowns?.type?.[kind])||0));
      const rows=data.insights?.ranked;
      if(!Array.isArray(rows)){empty("Full-period title rankings require the upgraded History integration.");return;}
      const filtered=rows.filter(x=>key==="music"?["music","podcast","audiobook"].includes(x.type):["film","episode","video","live_tv"].includes(x.type)).slice(0,10);
      if(!filtered.length){empty(data.insights?.title_history_enabled===false?"Title history is disabled.":"No recorded titles for this range.");return;}
      filtered.forEach((item,i)=>{const row=element("div",section);row.className="insight-ranked";element("span",row,String(i+1));element("span",row,item.title);element("strong",row,this.duration(item.seconds));});
      note("Ranked by retained playback duration, not completion count.");
    }else if(key==="comparison"){
      const comparison=historyComparison(this.lastQuery,data);
      const friendly=(heading,message)=>{const box=element("div",section);box.className="empty";box.style.cssText="display:grid;justify-items:center;text-align:center;gap:8px;padding:18px 8px;";const icon=element("ha-icon",box);icon.setAttribute("icon","mdi:chart-timeline-variant");icon.style.cssText="color:var(--ht-accent,var(--av-accent,#a4d86b));--mdc-icon-size:34px";element("strong",box,heading);element("span",box,message);};
      if(!comparison){friendly("A different perspective",this.lastQuery?.period==="all"?"Choose a shorter period to see how your viewing has changed.":"Choose a valid date range to compare your viewing.");return;}
      if(!this.compareData||this.compareData.from!==comparison.start||this.compareData.to!==comparison.end){
        if(!this.comparisonNote&&!data.cached_ms){empty("Getting your comparison ready…");return;}
        stat(comparison.labels[0],this.duration(total));stat(comparison.labels[1],"Not available yet");
        friendly(data.cached_ms?"Comparison unavailable offline":this.comparisonNote?.includes("could not")?"Comparison unavailable":"Not enough history yet",data.cached_ms||this.comparisonNote?.includes("could not")?"Refresh when connected to try again.":"There aren't enough earlier records for this comparison. Try a shorter period.");return;
      }
      if(this.compareData.coverage_start==null&&!(Number(this.compareData.seconds)>0)){stat(comparison.labels[0],this.duration(total));stat(comparison.labels[1],"Not available yet");friendly("Your history is building","No earlier playback is recorded for this period. Try a shorter range or check again as your history grows.");return;}
      const before=Number(this.compareData.seconds)||0;
      stat("Change",before>0?((total-before)/before*100).toFixed(1)+"%":total>0?"New recorded activity":"—");
      stat(comparison.labels[0],this.duration(total));stat(comparison.labels[1],this.duration(before));note(comparison.labels[0]+": "+data.from+" – "+data.to+" · "+comparison.labels[1]+": "+this.compareData.from+" – "+this.compareData.to);if(comparison.shorter)note("The previous calendar period is shorter.");

    }else if(key==="insights"){
      const active=daily.filter(([,v])=>Number(v)>0),best=[...daily].sort((a,b)=>Number(b[1])-Number(a[1]))[0];
      stat("Average daily playback",this.duration(daily.length?total/daily.length:0));stat("Active days",String(active.length));
      stat("Busiest recorded date",best&&Number(best[1])>0?best[0]:"—");
      const hours=data.video_hours?.seconds;if(Array.isArray(hours)&&hours.some(v=>Number(v)>0)){const h=hours.indexOf(Math.max(...hours));stat("Peak recorded viewing hour",String(h).padStart(2,"0")+":00 – "+String((h+1)%24).padStart(2,"0")+":00");}
      note("Averages include calendar days in the selected range; incomplete retention may lower them.");
    }
  }
  async loadExtendedData(query,result,request){
    if(this.config.panel!=="overview"&&this.config.panel!=="comparison")return;
    const comparison=historyComparison(query,result);
    if(!comparison){this.compareData=null;this.comparisonNote="Previous range unavailable.";return;}
    const previous={...query,period:"custom",start:comparison.start,end:comparison.end};
    try{const args={type:"avocardo_history/overview",query:previous};if(this.config.entry_id)args.entry_id=this.config.entry_id;const value=await requestOverview(this.connection,args);if(request!==this.request||!this.isConnected)return;if(value.from!==previous.start||value.to!==previous.end){this.comparisonNote="Previous range is outside available retention.";}else this.compareData=value;}
    catch{if(request!==this.request)return;this.comparisonNote="Previous range could not be loaded.";}
    if(request===this.request&&this.isConnected){if(!this.layoutDraft)this.show(this.latestData);else{const panel=this.result.querySelector('[data-panel="comparison"]');if(panel){const parent=document.createElement("div");this.renderInsight(parent,"comparison",this.latestData);panel.replaceWith(parent.firstElementChild);}}}
  }
  async loadServerLayout(){
    if(this.layoutSyncStarted||!this.connection?.user?.id||!this.connection.callWS)return;
    this.layoutSyncStarted=true;
    const owner=this.layoutKey();
    try{const data=await this.connection.callWS({type:"avocardo_history/layout/get",layout_id:this.config.layout_id||"studio"});if(owner!==this.layoutKey())return;this.layoutRevision=data.revision;if(Array.isArray(data.layout)&&!this.layoutDraft){this.savedLayout=cleanLayout(data.layout);this.show(this.latestData);}}
    catch{this.layoutRevision=null;}
  }
  layoutKey(){
    const user=this.connection?.user?.id;
    return user?"avocardo-layout-v1:"+user+":"+String(this.config.layout_id||this.config.entry_id||"default"):null;
  }
  getLayout(){
    const key=this.layoutKey();
    if(this.layoutOwner!==key||!this.savedLayout){
      if(this.layoutOwner!==null&&this.layoutOwner!==key){this.layoutDraft=null;if(this.layoutButton)this.layoutButton.setAttribute("aria-pressed","false");if(this.layoutControls)this.layoutControls.hidden=true;}this.layoutOwner=key;this.savedLayout=defaultLayout();
      try{if(key){const raw=localStorage.getItem(key);if(raw)this.savedLayout=cleanLayout(JSON.parse(raw));}}catch{}
    }
    return this.layoutDraft||this.savedLayout;
  }
  startLayoutEdit(){
    if(!this.latestData||this.layoutDraft)return;
    this.layoutDraft=this.getLayout().map(x=>({...x}));this.layoutStatus.textContent="Editing · changes are not saved";
    this.layoutButton.setAttribute("aria-pressed","true");this.layoutBar.hidden=false;this.showLayoutControls();this.show(this.latestData);
  }
  loadHistoryTheme(){
    const user=this.connection?.user?.id;
    if(!user)return;
    const key="avocardo-history-theme-v1:"+user+":"+String(this.config?.layout_id||"studio");
    if(this.themeOwner===key)return;
    this.themeOwner=key;
    let raw=null;try{raw=JSON.parse(localStorage.getItem(key));}catch{}
    this.historyTheme=normalizeTheme(raw);this.applyHistoryTheme();
  }
  applyHistoryTheme(){
    const state=normalizeTheme(this.historyTheme),t=state.id==="custom"?state.custom:themeValues(state.id);
    this.setAttribute("history-theme",state.id);
    for(const [key] of historyThemeFields)this.style.setProperty("--ht-"+key,t[key]);
    this.style.setProperty("--ht-ink",themeInk(t.accent));
    this.style.setProperty("--ht-hero-ink",themeInk(t.start));
    this.style.setProperty("--ht-rgb",t.accent.slice(1).match(/../g).map(v=>parseInt(v,16)).join(","));
  }
  openThemeSettings(){
    this.loadHistoryTheme();
    const root=this.shadowRoot;
    if(root.querySelector(".history-theme-dialog"))return;
    const original=normalizeTheme(this.historyTheme);
    let draft=normalizeTheme(original);
    const dialog=element("dialog",root);dialog.className="card-library history-theme-dialog";dialog.setAttribute("aria-label","History theme settings");
    const head=element("div",dialog);head.className="library-header";element("h3",head,"Theme settings");
    const close=element("button",head,"Close");close.type="button";close.addEventListener("click",()=>dialog.close());
    const body=element("div",dialog);body.className="theme-settings-body";
    const choices=element("div",body);choices.className="theme-options";
    const custom=element("div",body);custom.className="theme-colors";
    const preview=element("div",body);preview.className="theme-preview";
    let committed=false;
    const paint=()=>{
      this.historyTheme=normalizeTheme(draft);this.applyHistoryTheme();
      choices.replaceChildren();
      for(const id of [...Object.keys(historyThemes),"custom"]){
        const t=id==="custom"?draft.custom:themeValues(id);
        const b=element("button",choices);b.type="button";b.className="theme-choice";b.setAttribute("aria-pressed",String(draft.id===id));
        element("strong",b,id==="custom"?"Custom":historyThemes[id][0]);
        const sw=element("span",b);sw.className="theme-swatches";
        for(const k of ["panel","accent","chart","text"]){const dot=element("i",sw);dot.style.background=t[k];}
        b.addEventListener("click",()=>{draft.id=id;paint();});
      }
      custom.replaceChildren();custom.hidden=draft.id!=="custom";
      if(draft.id==="custom"){
        for(const [key,label] of historyThemeFields){
          const row=element("label",custom);row.className="theme-color-row";element("span",row,label);
          const picker=element("input",row);picker.type="color";picker.value=draft.custom[key];picker.setAttribute("aria-label",label);
          const hex=element("input",row);hex.type="text";hex.maxLength=7;hex.value=picker.value;hex.setAttribute("aria-label",label+" hex code");
          const change=v=>{if(!themeHex(v))return;draft.custom[key]=v;picker.value=v;hex.value=v;this.historyTheme=normalizeTheme(draft);this.applyHistoryTheme();};
          picker.addEventListener("input",()=>change(picker.value));hex.addEventListener("change",()=>{change(hex.value);hex.value=draft.custom[key];});
        }
      }
    };
    const sample=element("div",preview);sample.className="theme-preview-hero";element("small",sample,"Total playback");element("strong",sample,"24h 18m");
    const chart=element("div",preview);chart.className="theme-preview-chart";for(const height of [25,65,42,82,58,94,48]){const bar=element("i",chart);bar.style.height=height+"%";}
    const footer=element("div",dialog);footer.className="library-footer";
    const reset=element("button",footer,"Reset custom");reset.type="button";reset.addEventListener("click",()=>{draft.custom=themeValues("avocado");draft.id="custom";paint();});
    const save=element("button",footer,"Save theme");save.type="button";save.addEventListener("click",()=>{try{if(!this.themeOwner)throw Error("No user");localStorage.setItem(this.themeOwner,JSON.stringify(normalizeTheme(draft)));committed=true;dialog.close();}catch{save.textContent="Unable to save theme";}});
    dialog.addEventListener("close",()=>{if(!committed){this.historyTheme=original;this.applyHistoryTheme();}dialog.remove();this.layoutControls?.querySelector(".theme-settings-button")?.focus();},{once:true});
    paint();dialog.showModal();
  }
  async openDeviceRecovery(){
    if(!this.connection?.user?.is_admin||!this.connection?.callWS)return;
    const connection=this.connection;
    const dialog=element("dialog",this.shadowRoot);
    dialog.style.maxWidth="min(540px,90vw)";dialog.style.maxHeight="80vh";dialog.style.overflow="auto";
    element("h3",dialog,"Recover existing device");
    element("p",dialog,"Choose identities to make available on the replacement app. Permanently retire the previous installation and revoke its broker access first. Recovery does not revoke MQTT credentials or transfer an offline journal.");
    const content=element("div",dialog,"Loading device directory…");
    const close=element("button",dialog,"Close");close.type="button";close.onclick=()=>dialog.close();
    dialog.addEventListener("close",()=>dialog.remove(),{once:true});dialog.showModal();
    try{
      const result=await connection.callWS({type:"avocardo_history/recovery/list"});
      if(!dialog.open||connection.user?.id!==this.connection?.user?.id)return;
      content.replaceChildren();
      const selections=[];
      const names={active:"Recently active",disabled:"Disabled",offline_history_enrolled:"Offline history requires reconciliation",recently_recovered:"Recently recovered",activity_unknown:"Activity unknown",ambiguous:"Duplicate registration"};
      for(const d of result.devices||[]){
        const label=element("label",content);label.style.display="block";label.style.padding="7px 0";
        const check=element("input",label);check.type="checkbox";check.disabled=d.status!=="available";
        label.append(document.createTextNode(" "+d.name+" · "+d.id+(check.disabled?" — "+(names[d.status]||"Unavailable"):"")));
        selections.push([check,d.id]);
      }
      if(!selections.length)element("p",content,"No registered AvoCARDo devices found.");
      const confirmation=element("label",content);confirmation.style.display="block";
      const retired=element("input",confirmation);retired.type="checkbox";
      confirmation.append(document.createTextNode(" I have retired the old installations and removed their broker access for every selected identity."));
      const issue=element("button",content,"Create recovery code");issue.type="button";
      const output=element("div",content);
      issue.onclick=async()=>{
        const devices=selections.filter(([c])=>c.checked&&!c.disabled).map(([,id])=>id);
        if(!retired.checked||!devices.length){output.textContent="Select an available identity and confirm the old installation is retired.";return;}
        issue.disabled=true;output.textContent="Creating code…";
        try{
          const ticket=await connection.callWS({type:"avocardo_history/recovery/issue",devices,retired:true});
          if(!dialog.open)return;
          output.replaceChildren();
          element("p",output,"In AvoCARDo Buddy, select Recover existing device. Enter your trusted HTTPS Home Assistant address and the one-use code below. Expires in three minutes.");
          const code=element("input",output);code.readOnly=true;code.value=ticket.code;code.setAttribute("aria-label","Recovery code");
          const copy=element("button",output,"Copy code");copy.type="button";copy.onclick=async()=>{try{await navigator.clipboard.writeText(code.value);copy.textContent="Copied";}catch{code.select();}};
        }catch{output.textContent="Recovery approval unavailable. Reload the directory and retry.";issue.disabled=false;}
      };
    }catch{content.textContent="Device recovery requires the updated History integration and administrator access.";}
  }
  showLayoutControls(){
    const box=this.layoutControls;box.replaceChildren();box.hidden=!this.layoutDraft;
    if(!this.layoutDraft)return;
    const button=(label,action,parent=box)=>{const b=element("button",parent,label);b.type="button";b.title=label;b.setAttribute("aria-label",label);b.addEventListener("click",action);return b;};
    const add=button("Add card ▾",()=>this.openCardLibrary());add.title="Browse cards with descriptions and previews";add.setAttribute("aria-haspopup","dialog");
    button("Theme",()=>this.openThemeSettings()).classList.add("theme-settings-button");
    if(this.connection?.user?.is_admin)button("Recover device",()=>this.openDeviceRecovery());
    const preset=element("select",box);preset.setAttribute("aria-label","Layout preset");for(const [id,label] of [["overview","Overview"],["analytics","Analytics"],["compact","Compact"],["media","Media focused"]])element("option",preset,label).value=id;
    button("Apply preset",()=>{const ids={overview:defaultLayout().map(x=>x.panel),analytics:["totals","trend","habits","provider","device","type"],compact:["totals","provider","device","recent"],media:["recent","totals","type","film_genres","tv_genres","genre"]}[preset.value];this.layoutDraft=ids.map(panel=>({panel,size:preset.value==="compact"?"half":["totals","trend","habits","recent"].includes(panel)?"full":"half"}));this.show(this.latestData);});
    button("Export layout",()=>this.downloadJSON("avocardo-layout.json",JSON.stringify(cleanLayout(this.layoutDraft),null,2),"application/json"));
    button("Import layout",()=>{const input=element("input",box);input.type="file";input.accept=".json,application/json";input.hidden=true;input.addEventListener("change",async()=>{try{const file=input.files?.[0];if(!file||file.size>128000)throw Error("Invalid file");const raw=JSON.parse(await file.text());if(!Array.isArray(raw))throw Error("Invalid layout");this.layoutDraft=cleanLayout(raw);this.show(this.latestData);this.layoutStatus.textContent="Imported · save to keep changes";}catch{this.layoutStatus.textContent="Invalid layout file";}finally{input.remove();}},{once:true});input.click();});
    button("Export CSV",()=>this.exportCSV());
    const right=element("div",box);right.className="layout-finish-actions";
    button("Restore defaults",()=>{this.layoutDraft=defaultLayout();this.show(this.latestData);},right);
    button("Discard",()=>{this.layoutDraft=null;this.layoutButton.setAttribute("aria-pressed","false");this.layoutStatus.textContent="Changes discarded";this.showLayoutControls();this.show(this.latestData);},right).classList.add("layout-discard");
    button("Save layout",async()=>{const key=this.layoutKey();try{if(!key)throw Error("User not available");const layout=cleanLayout(this.layoutDraft);let synced=false;if(this.layoutRevision!==null){const result=await this.connection.callWS({type:"avocardo_history/layout/save",layout_id:this.config.layout_id||"studio",revision:this.layoutRevision,layout});this.layoutRevision=result.revision;synced=true;}localStorage.setItem(key,JSON.stringify(layout));this.savedLayout=layout;this.layoutDraft=null;this.layoutButton.setAttribute("aria-pressed","false");this.layoutStatus.textContent=synced?"Layout saved across devices":"Layout saved on this browser";this.showLayoutControls();this.show(this.latestData);}catch(e){this.layoutStatus.textContent=e?.code==="layout_conflict"?"Layout changed on another device; reload before saving":"Unable to save layout";}},right);
  }
  downloadJSON(filename,content,type){const url=URL.createObjectURL(new Blob([content],{type}));const a=element("a",this.shadowRoot);a.href=url;a.download=filename;a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(url),1000);}
  exportCSV(){const escape=v=>{let x=String(v??"");if(/^[=+@-]/.test(x))x="'"+x;return '"'+x.replaceAll('"','""')+'"';};const rows=[["date","playback_seconds"],...Object.entries(this.latestData?.daily||{})];this.downloadJSON("avocardo-playback.csv",rows.map(row=>row.map(escape).join(",")).join("\r\n"),"text/csv;charset=utf-8");}
  openCardLibrary(){
    if(!this.layoutDraft)return;
    const root=this.shadowRoot;
    const previous=root.querySelector(".card-library");if(previous){previous.focus();return;}
    const dialog=element("dialog",root);dialog.className="card-library";dialog.setAttribute("aria-label","History card library");
    const header=element("div",dialog);header.className="library-header";element("h3",header,"Add a History card");
    const close=element("button",header,"Close");close.type="button";close.title="Close card library";close.addEventListener("click",()=>dialog.close());
    const body=element("div",dialog);body.className="library-body";
    const menu=element("div",body);menu.className="library-menu";menu.setAttribute("role","group");menu.setAttribute("aria-label","Available card types");
    const preview=element("div",body);preview.className="library-preview";
    const footer=element("div",dialog);footer.className="library-footer";
    const width=element("select",footer);width.setAttribute("aria-label","Initial card width");width.title="Select initial card width";for(const [id,label] of [["xs","Extra small"],["small","Small"],["half","Medium"],["full","Full width"]])element("option",width,label).value=id;width.value="half";
    const insert=element("button",footer,"Add selected card");insert.type="button";
    const selected=new Set();const choices=new Map();
    const has=id=>this.layoutDraft?.some(x=>x.panel===id);
    const renderPreview=id=>{
      const info=layoutLibrary.find(([key])=>key===id);if(!info)return;
      preview.replaceChildren();element("h3",preview,info[1]);
      const descriptions={totals:"Total recorded playback time and summary statistics for the selected period.",trend:"Playback time across calendar days or grouped date ranges.",habits:"Average recorded video viewing by hour of day, with the busiest hour highlighted.",provider:"Playback duration grouped by app, with a share chart and ranked bars.",device:"Compare recorded playback across your connected devices.",type:"Compare films, TV shows, music, live TV and online videos.",genre:"Rank classified genres across recorded media. Genre labels can overlap.",recent:"Browse recent playback sessions and expand available media details.",film_genres:"Playback breakdown by classified film genre.",tv_genres:"Playback breakdown by classified TV show genre."};
      Object.assign(descriptions,{heatmap:"Recorded video playback by weekday and hour.",ranked:"Distinct recorded films, episodes and online videos, identified series, average session and active playback days.",comparison:"Compare with the preceding equal-length date range.",insights:"Average playback, busiest recorded date and peak viewing hour.",music:"Recorded listening time by music, podcasts and audiobooks, with available title rankings."});element("p",preview,descriptions[id]).className="library-description";
      const sample=element("div",preview);sample.className="library-sample";sample.setAttribute("aria-label","Illustrative preview, not actual viewing data");
      const colors=["#a4d86b","#63b9a0","#83a9e3","#e3b477"];
      if(id==="totals"){
        const hero=element("div",sample);hero.className="library-hero";element("small",hero,historyCardTitle("totals"));element("strong",hero,"24h 18m");element("small",hero,"Monthly • 12 active days");
      }else if(id==="trend"||id==="habits"){
        const plot=element("div",sample);plot.className="library-bars";for(const n of (id==="trend"?[25,58,38,74,48,86,52,70]:[8,12,18,25,42,85,65,28])){const bar=element("i",plot);bar.style.height=n+"%";}
        element("small",sample,id==="trend"?"Playback by day":"Average video minutes by hour");
      }else if(id==="heatmap"){const heat=element("div",sample);heat.className="heatmap-grid";for(let y=0;y<7;y++){element("span",heat,["M","T","W","T","F","S","S"][y]);for(let h=0;h<24;h++){const cell=element("span",heat);cell.className="heatmap-cell";cell.style.backgroundColor="rgba(var(--ht-rgb,132,190,81),"+(.1+((h+y*3)%11)/13)+")";}}
      }else if(["comparison","insights","music","ranked"].includes(id)){for(const [label,value] of ({comparison:[["Change","+12.5%"],["This month","24h"],["Last month","21h"]],insights:[["Average daily playback","2h 15m"],["Active days","12"]],music:[["Listening time","3h 10m"],["Example track","42m"]],ranked:[["Films played","12"],["TV episodes played","38"],["Online videos played","64"],["Active playback days","21"]]}[id])){const row=element("div",sample);row.className="insight-stat";element("small",row,label);element("strong",row,value);}}
      else if(id==="recent"){
        for(const [title,detail] of [["Example film","Plex · 48m"],["Example series","TiviMate · 24m"],["Example video","YouTube · 12m"]]){const row=element("div",sample);row.className="library-event";element("span",row,"▶");const copy=element("div",row);element("strong",copy,title);element("small",copy,detail);}
      }else{
        const names={provider:["Plex","Spotify","YouTube"],device:["Living room","Mobile"],type:["TV shows","Films","Music"],genre:["Drama","Comedy","Action"],film_genres:["Action","Drama","Comedy"],tv_genres:["Mystery","Drama","Family"]}[id]||[];
        if(["provider","device","type"].includes(id)){const donut=element("div",sample);donut.className="library-donut";donut.style.background="conic-gradient("+colors[0]+" 0% 62%,"+colors[1]+" 62% "+(names.length===2?"100%":"87%")+","+colors[2]+" "+(names.length===2?"100%":"87%")+" 100%)";const hole=element("div",donut);element("strong",hole,String(names.length));}
        names.forEach((name,i)=>{const row=element("div",sample);row.className="library-metric";const line=element("div",row);line.className="library-metric-label";element("small",line,name);element("small",line,["12h","5h","2h"][i]);const track=element("div",row);track.className="library-track";const fill=element("div",track);fill.style.width=[100,42,17][i]+"%";fill.style.background=colors[i];});
      }
      element("small",preview,"Illustrative sample · Extra small, Small, Medium or Full width").className="library-note";
      if(has(id))element("p",preview,"Already added to this layout").className="library-note";
    };
    const updateSelection=()=>{for(const [key,btn] of choices){btn.setAttribute("aria-pressed",String(selected.has(key)));btn.querySelector(".library-check").textContent=has(key)?"✓":selected.has(key)?"☑":"☐";}insert.disabled=!selected.size;insert.textContent=selected.size?"Add "+selected.size+" selected "+(selected.size===1?"card":"cards"):"Select cards to add";};const select=id=>{if(!has(id)){if(selected.has(id))selected.delete(id);else selected.add(id);}renderPreview(id);updateSelection();};
    for(const [id,label] of layoutLibrary){
      const btn=element("button",menu);element("span",btn,"☐").className="library-check";element("span",btn,label+(has(id)?" · Already added":""));btn.type="button";btn.className="library-choice";btn.title=label+(has(id)?" — already added":" — preview this card");btn.setAttribute("aria-pressed","false");if(has(id))btn.classList.add("already-added");
      choices.set(id,btn);btn.addEventListener("pointerenter",e=>{if(e.pointerType==="mouse")renderPreview(id);});btn.addEventListener("focus",()=>renderPreview(id));btn.addEventListener("click",()=>select(id));
    }
    insert.addEventListener("click",()=>{if(!this.layoutDraft||!selected.size)return;for(const id of selected){if(!has(id)&&this.layoutDraft.length<40)this.layoutDraft.push({panel:id,size:width.value});}dialog.close();this.show(this.latestData);});
    dialog.addEventListener("close",()=>{dialog.remove();this.layoutControls?.querySelector("button")?.focus();},{once:true});
    renderPreview(layoutLibrary.find(([id])=>!has(id))?.[0]||layoutLibrary[0][0]);updateSelection();dialog.showModal();
  }
  fitLayoutWidths(layout){
    const spans={xs:3,small:4,half:6,full:12};
    const sizes=layout.map(item=>spans[item.size]?item.size:"half");
    let row=[];
    const sum=indices=>indices.reduce((n,i)=>n+spans[sizes[i]],0);
    for(let i=0;i<sizes.length;i++){
      if(layout[i].rowStart===true)row=[];
      if(sizes[i]==="full"){row=[];continue;}
      if(sum(row)===12)row=[];
      const candidate=[...row,i];
      const overflow=sum(candidate)-12;
      if(overflow<=0){row=candidate;continue;}
      const shrink=candidate.filter(j=>sizes[j]==="small");
      if(shrink.length>=overflow){
        for(let n=0;n<overflow;n++)sizes[shrink[n]]="xs";
        row=candidate;
      }else row=[i];
    }
    return sizes;
  }
  arrangeLayout(){
    const originals=new Map([...this.result.querySelectorAll("[data-panel]")].map(node=>[node.dataset.panel,node]));
    const layout=this.getLayout(), editing=!!this.layoutDraft;
    const grid=element("div",this.result);grid.className="studio-layout";if(editing)grid.classList.add("is-editing");
    const move=(from,to)=>{if(!this.layoutDraft||!Number.isInteger(from)||!Number.isInteger(to)||from<0||to<0||from>=this.layoutDraft.length||to>=this.layoutDraft.length||from===to)return;const [item]=this.layoutDraft.splice(from,1);this.layoutDraft.splice(to,0,item);this.show(this.latestData);};
    const used=new Set(), fitted=this.fitLayoutWidths(layout);
    const indicator=element("div",grid);indicator.className="row-drop-indicator";indicator.hidden=true;indicator.textContent="＋ New row";
    const moveToRow=(from,before)=>{
      if(!this.layoutDraft||from<0||from>=this.layoutDraft.length)return;
      const draft=this.layoutDraft;
      const [item]=draft.splice(from,1);
      const pos=Math.max(0,Math.min(draft.length,before-(from<before?1:0)));
      item.rowStart=true;
      draft.splice(pos,0,item);
      if(pos+1<draft.length)draft[pos+1].rowStart=true;
      this.show(this.latestData);
    };
    const visibleRows=()=>{
      const rows=[];
      for(const node of grid.querySelectorAll(".layout-tile")){
        const top=node.getBoundingClientRect().top,index=Number(node.dataset.layoutIndex);
        const previous=rows[rows.length-1];
        if(previous&&Math.abs(previous.top-top)<4)previous.indices.push(index);
        else rows.push({top,indices:[index]});
      }
      return rows.map(row=>row.indices);
    };
    const rowControls=new Map();
    let lastRowWidth=-1;
    const syncRowControls=()=>{
      if(!editing||!grid.isConnected)return;
      const width=grid.clientWidth;
      if(width===lastRowWidth)return;
      lastRowWidth=width;
      // Measure the original responsive card rows without inserted headers.
      for(const {bar} of rowControls.values())bar.hidden=true;
      const breaks=[...grid.querySelectorAll(".layout-row-break")];
      for(const spacer of breaks)spacer.hidden=false;
      const rows=visibleRows();
      const tiles=new Map([...grid.querySelectorAll(".layout-tile")].map(tile=>[Number(tile.dataset.layoutIndex),tile]));
      for(const spacer of breaks)spacer.hidden=true;
      // Each header occupies its own full-width grid row; no card is pushed down independently.
      rows.forEach((indices,row)=>{
        const control=rowControls.get(indices[0]),tile=tiles.get(indices[0]);
        if(!control||!tile)return;
        grid.insertBefore(control.bar,tile);
        control.bar.classList.toggle("is-first",row===0);
        control.label.textContent="Row "+(row+1);
        control.up.disabled=row===0;
        control.down.disabled=row===rows.length-1;
        control.bar.hidden=false;
      });
    };
    const moveRow=(index,delta)=>{
      if(!this.layoutDraft)return;
      const rows=visibleRows(),row=rows.findIndex(indices=>indices.includes(index));
      const next=moveHistoryRow(this.layoutDraft,rows,row,delta);
      if(next){this.layoutDraft=next;this.show(this.latestData);}
    };
    const rowTarget=(x,y)=>{
      const bounds=grid.getBoundingClientRect();
      if(x<bounds.left||x>bounds.right)return null;
      const tiles=[...grid.querySelectorAll(".layout-tile")];
      const rows=[];
      for(const node of tiles){const rect=node.getBoundingClientRect();let row=rows.find(r=>Math.abs(r.top-rect.top)<4);if(!row){row={top:rect.top,bottom:rect.bottom,index:Number(node.dataset.layoutIndex)};rows.push(row);}else row.bottom=Math.max(row.bottom,rect.bottom);}
      rows.sort((a,b)=>a.top-b.top);
      if(!rows.length)return null;
      for(let i=0;i<=rows.length;i++){
        const prev=rows[i-1],next=rows[i];
        const low=prev?prev.bottom-3:bounds.top-8;
        const high=next?next.top+3:bounds.bottom+8;
        const header=next?rowControls.get(next.index)?.bar:null;
        const gapEnd=header&&!header.hidden?header.getBoundingClientRect().top:next?next.top:bounds.bottom;
        const gapStart=prev?prev.bottom:bounds.top;
        if(y>=low&&y<=high)return {before:next?next.index:layout.length,y:(gapStart+gapEnd)/2};
      }
      return null;
    };
    layout.forEach((item,index)=>{
      const tile=element("div",grid);tile.className="layout-tile size-"+fitted[index];tile.dataset.layoutIndex=String(index);tile.dataset.preferredSize=item.size;if(item.rowStart&&index>0){tile.classList.add("row-start");const spacer=element("div",grid);spacer.className="layout-row-break";spacer.setAttribute("aria-hidden","true");grid.insertBefore(spacer,tile);}
      if(editing){
        const rowBar=element("div",grid);rowBar.className="row-move-tools";rowBar.hidden=true;rowBar.setAttribute("role","group");rowBar.setAttribute("aria-label","Move entire row");
        const rowLabel=element("span",rowBar,"Row");
        const rowButton=(delta,word,iconName)=>{
          const b=element("button",rowBar);b.type="button";b.title="Move entire row "+word;b.setAttribute("aria-label",b.title);
          element("ha-icon",b).setAttribute("icon",iconName);element("span",b,word);
          b.addEventListener("click",()=>moveRow(index,delta));return b;
        };
        rowControls.set(index,{bar:rowBar,label:rowLabel,up:rowButton(-1,"Up","mdi:table-row-up"),down:rowButton(1,"Down","mdi:table-row-down")});
        const bar=element("div",tile);bar.className="layout-tile-tools";
        const handle=element("button",bar,"⠿ Move");handle.type="button";handle.title="Click and hold, then drag to another card";handle.setAttribute("aria-label","Drag to move "+item.panel);
        let pointer=null, target=null, startY=0, startX=0;
        const clear=()=>{grid.querySelectorAll(".drop-target,.drag-source").forEach(n=>n.classList.remove("drop-target","drag-source"));indicator.hidden=true;};
        const locate=(x,y)=>[...grid.querySelectorAll(".layout-tile")].find(n=>{const r=n.getBoundingClientRect();return x>=r.left&&x<=r.right&&y>=r.top&&y<=r.bottom;});
        handle.addEventListener("pointerdown",e=>{if(!e.isPrimary||e.button!==0)return;e.preventDefault();e.stopPropagation();pointer=e.pointerId;startX=e.clientX;startY=e.clientY;target=null;handle.setPointerCapture(pointer);tile.classList.add("drag-source");});
        handle.addEventListener("pointermove",e=>{if(pointer!==e.pointerId)return;e.preventDefault();const gap=rowTarget(e.clientX,e.clientY);const next=gap?null:locate(e.clientX,e.clientY);indicator.hidden=!gap;if(gap)indicator.style.top=(gap.y-grid.getBoundingClientRect().top)+"px";if(target!==next){target?.classList.remove("drop-target");target=next;if(target!==tile)target?.classList.add("drop-target");}if(e.clientY<65||e.clientY>window.innerHeight-65){let parent=this;while(parent){if(parent.scrollHeight>parent.clientHeight+5&&/(auto|scroll)/.test(getComputedStyle(parent).overflowY)){parent.scrollTop+=e.clientY<65?-24:24;break;}parent=parent.parentElement||parent.getRootNode()?.host;}}});
        handle.addEventListener("pointerup",e=>{if(pointer!==e.pointerId)return;e.preventDefault();const gap=rowTarget(e.clientX,e.clientY);const next=locate(e.clientX,e.clientY);pointer=null;clear();if(Math.hypot(e.clientX-startX,e.clientY-startY)>8){if(gap)moveToRow(index,gap.before);else if(next){this.layoutDraft[index].rowStart=false;move(index,Number(next.dataset.layoutIndex));}}});
        handle.addEventListener("pointercancel",()=>{pointer=null;clear();});handle.addEventListener("lostpointercapture",()=>{pointer=null;clear();});
        const action=(label,fn,description=label)=>{const b=element("button",bar,label);b.type="button";b.title=description;b.setAttribute("aria-label",description);b.addEventListener("click",fn);return b;};
        action("↑",()=>move(index,index-1),"Move card earlier");action("↓",()=>move(index,index+1),"Move card later");
        if(item.rowStart)action("Join row",()=>{this.layoutDraft[index].rowStart=false;this.show(this.latestData);},"Remove the forced row break before this card");
        action("Remove",()=>{this.layoutDraft.splice(index,1);this.show(this.latestData);},"Remove card from dashboard");
        const size=element("select",bar);size.setAttribute("aria-label","Card width");size.title="Choose card width: Extra small, Small, Medium or Full width";for(const [v,label] of [["xs","Extra small"],["small","Small"],["half","Medium"],["full","Full width"]])element("option",size,label).value=v;size.value=item.size;if(fitted[index]!==item.size){size.title="Preferred "+item.size+" · automatically fitted to Extra small in this row";size.setAttribute("aria-label","Preferred card width; automatically fitted to Extra small");}size.addEventListener("change",()=>{this.layoutDraft[index].size=size.value;this.show(this.latestData);});
      }
      const original=originals.get(item.panel);
      if(original&&!used.has(item.panel)){tile.append(original);used.add(item.panel);}
      else if(original){const copy=original.cloneNode(true);if(item.panel==="recent"){element("p",tile,"Recent activity supports one interactive instance per layout.");}else tile.append(copy);}
      else element("p",tile,"Panel unavailable");
    });
    this.result.replaceChildren(grid);
    if(editing){syncRowControls();if(typeof ResizeObserver!=="undefined"){this.rowObserver=new ResizeObserver(syncRowControls);this.rowObserver.observe(grid);}}
  }
  cardNote(parent,message){
    let details=Array.from(parent.children).find(node=>node.classList.contains("card-info"));
    if(!details){details=element("details",parent);details.className="card-info";const summary=element("summary",details,"ⓘ");summary.title="About these statistics";summary.setAttribute("aria-label","About these statistics");}
    element("p",details,message);
  }
  viewingHabits(parent,data) {
    const card=element("section",parent);card.className="trend viewing-habits";card.dataset.panel="habits";
    element("h3",card,historyCardTitle("habits"));
    const hours=data.video_hours;
    if(!hours||!Array.isArray(hours.seconds)||hours.seconds.length!==24||
       !Number.isInteger(hours.days)||hours.days<1||hours.days>730||
       !Number.isFinite(hours.unknown_seconds)||hours.unknown_seconds<0||
       hours.seconds.some(v=>!Number.isFinite(v)||v<0)){
      element("p",card,"Hourly viewing data unavailable. Update the History integration.").className="empty";return;
    }
    const values=hours.seconds.map(v=>v/60/hours.days);
    const max=Math.max(...values),partial=hours.unknown_seconds>0.001;
    this.cardNote(card,"Video only · Average recorded minutes per day · "+hours.days+" calendar days · "+data.zone);
    if(partial)this.cardNote(card,"Partial coverage · "+this.duration(hours.unknown_seconds)+" of video playback has no retained clock hour. Averages are minimum recorded values.");
    if(max<=0){element("p",card,partial?"No hourly records available for this range yet.":"No recorded video playback in this range.").className="empty";return;}
    const peak=values.indexOf(max),clock=h=>String(h%24).padStart(2,"0")+":00";
    element("h3",card,(partial?"Busiest recorded hour":"Most popular viewing hour")+" · "+clock(peak)+" – "+clock(peak+1)).className="habit-peak";
    const raw=Math.max(max/4,.025),m=10**Math.floor(Math.log10(raw)),tick=([1,2,2.5,5,10].find(n=>n*m>=raw)||10)*m,scale=tick*4;
    const fmt=new Intl.NumberFormat(undefined,{maximumFractionDigits:2});
    const plot=element("div",card);plot.className="plot habit-plot";
    const axis=element("div",plot);axis.className="y-axis";axis.setAttribute("aria-label","Average video minutes per day");
    for(let n=4;n>=0;n--)element("span",axis,fmt.format(n*tick));
    const viewport=element("div",plot);viewport.className="plot-body";
    const body=element("div",viewport);body.className="plot-inner";
    const lines=element("div",body);lines.className="gridlines";lines.setAttribute("aria-hidden","true");for(let n=0;n<5;n++)element("i",lines);
    const bars=element("div",body);bars.className="bars habit-bars";bars.setAttribute("role","img");bars.setAttribute("aria-label","Average recorded video minutes per day by local hour");
    const labels=element("div",body);labels.className="bar-dates habit-dates";
    for(let h=0;h<24;h++){
      const slot=element("div",bars);slot.className="bar-slot";slot.tabIndex=0;
      slot.title=clock(h)+" – "+clock(h+1)+": "+fmt.format(values[h])+" min/day";
      slot.setAttribute("aria-label",slot.title);
      const bar=element("div",slot);bar.className="bar habit-bar";
      bar.style.height=(100*values[h]/scale)+"%";
      if(h===peak)bar.classList.add("peak");
      const label=element("div",labels,h%4===0?String(h).padStart(2,"0"):"");label.className="bar-date";
    }
    this.cardNote(card,"Films, TV shows, online video and live TV · Music excluded");
  }

  refreshAndroidDisplay(){
    // Update only visible activity rows; preserve focus, scroll and filters.
    for(const event of this.result?.querySelectorAll(".event")||[]){
      const activity=event._avocardoActivity;if(!activity)continue;
      const title=event.querySelector(".event-title");
      if(title&&activity.display_title)title.textContent=activity.display_title;
      if(activity.android_display_jpeg&&!event.querySelector(".event-thumbnail"))this.activityThumbnail(event,activity);
      const detail=event.nextElementSibling;
      if(detail?.classList.contains("event-detail")&&!detail.hidden){
        const heading=detail.querySelector("h3");if(heading&&activity.display_title)heading.textContent=activity.display_title;
        const synopsis=detail.querySelector(".activity-synopsis");
        if((activity.android_display_jpeg&&!detail.querySelector(".detail-art"))||(activity.display_synopsis&&synopsis&&synopsis.textContent!==activity.display_synopsis&&!activity.details?.synopsis)){
          const date=new Intl.DateTimeFormat(undefined,{dateStyle:"medium",timeStyle:"short",timeZone:this.latestData.zone}).format(new Date(activity.last_seen*1000));
          this.activityDetails(detail,activity,date);
        }
      }
    }
  }
  activityThumbnail(event,activity) {
    const url=historyArtwork(activity);
    if(!activity.title||!url)return;
    const img=document.createElement("img");
    img.className="event-thumbnail";img.hidden=true;img.alt="";
    img.loading="lazy";img.decoding="async";img.referrerPolicy="no-referrer";
    img.addEventListener("load",()=>{
      if(img.parentNode===event&&img.naturalWidth>0&&img.naturalHeight>0){
        img.hidden=false;event.classList.add("has-thumbnail");
      }
    },{once:true});
    img.addEventListener("error",()=>{
      if(img.parentNode===event){img.remove();event.classList.remove("has-thumbnail");}
    },{once:true});
    // Replace the icon only once artwork is available, not with a fixed empty box.
    event.insertBefore(img,event.firstChild);img.src=url;
  }

  toggleActivity(feed,event,detail,activity,date){
    const open=detail.hidden;
    for(const other of feed.querySelectorAll(".event-detail")){other.hidden=true;other.replaceChildren();}
    for(const other of feed.querySelectorAll(".event"))other.setAttribute("aria-expanded","false");
    if(open){
      this.activityDetails(detail,activity,date);
      detail.hidden=false;
      event.setAttribute("aria-expanded","true");
    }
  }

  activityDetails(panel,activity,date) {
    panel.replaceChildren();
    panel.classList.remove("has-art");
    const detail=activity.details||{};
    const url=historyArtwork(activity);
    if(url){
      const art=element("div",panel);art.className="detail-art";art.hidden=true;
      const img=document.createElement("img");img.alt="Recorded artwork";img.referrerPolicy="no-referrer";img.decoding="async";
      img.addEventListener("load",()=>{if(art.parentNode===panel&&img.naturalWidth>0&&img.naturalHeight>0){art.hidden=false;panel.classList.add("has-art");}},{once:true});
      img.addEventListener("error",()=>{if(art.parentNode===panel){art.remove();panel.classList.remove("has-art");}},{once:true});
      art.append(img);img.src=url;
    }
    const copy=element("div",panel);copy.className="detail-copy";
    element("h3",copy,activity.display_title||activity.title||this.displayLabel("type",activity.type)||"Media activity");
    element("p",copy,[this.displayLabel("type",activity.type),detail.release_date,detail.rating?String(detail.rating)+"/10":""].filter(Boolean).join(" · ")).className="muted";
    element("p",copy,[activity.provider,this.deviceLabel(activity.device),date,this.duration(activity.seconds)].filter(Boolean).join(" · ")).className="muted";
    if(Array.isArray(detail.genres)&&detail.genres.length)element("p",copy,detail.genres.join(" · "));
    const synopsis=element("p",copy,detail.synopsis||activity.display_synopsis||"Synopsis was not retained for this activity.");
    synopsis.className="activity-synopsis";synopsis.style.whiteSpace="pre-wrap";synopsis.style.overflowWrap="anywhere";
    if(activity.display_synopsis_source==="YouTube Data API")element("p",copy,"Description: YouTube Data API (live lookup)").className="muted";
    if(detail.director)element("p",copy,"Director: "+detail.director);
    if(detail.cast)element("p",copy,"Cast: "+detail.cast);
    if(activity.display_thumbnail_source==="YouTube")element("p",copy,"Thumbnail: YouTube (live display)").className="muted";
    if(activity.display_title_source==="YouTube Data API")element("p",copy,"Title: YouTube Data API (live lookup)").className="muted";
    if(detail.source==="TMDB")element("p",copy,"This product uses the TMDB API but is not endorsed or certified by TMDB.").className="muted";
    if(detail.source==="TVmaze")element("p",copy,"Metadata: TVmaze · CC BY-SA").className="muted";
    const link=typeof detail.metadata_url==="string"?detail.metadata_url:"";
    if(/^https:\/\/www\.themoviedb\.org\/(movie|tv)\/\d+(?:\/season\/\d+\/episode\/\d+)?$/.test(link)||/^https:\/\/www\.tvmaze\.com\/(episodes|shows)\/\d+(?:\/[A-Za-z0-9_-]+)?$/.test(link)){
      const a=element("a",copy,"More information");a.href=link;a.target="_blank";a.rel="noopener noreferrer";
    }
  }

  chart(grid,title,rows,key,icon,total,unknown) {
    const section=element("section",grid);section.className="metric";section.dataset.panel=key;section.setAttribute("aria-label",title);
    const head=element("div",section);head.className="metric-head";element("span",head,icon).className="glyph";element("h3",head,title);
    const isGenre=key==="genre"||key.endsWith("_genres");
    if(unknown===null){element("p",section,"Update the History integration to enable this breakdown.").className="empty";return;}
    const sorted=rows.filter(([name,v])=>(!isGenre||knownGenre(name))&&Number.isFinite(Number(v))&&Number(v)>0).sort((a,b)=>b[1]-a[1]);
    const colored=sorted.map(([name,value],i)=>[name,Number(value),historyChartColor(key,name,i)]);
    // Only mutually exclusive breakdowns use a donut. Genre tags may overlap.
    const sum=colored.reduce((n,x)=>n+x[1],0);
    if(!isGenre&&sum>0){
      section.classList.add("has-donut");if(colored.length<=3)section.classList.add("short-breakdown");
      const wrap=element("div",section);wrap.className="donut-wrap";
      const donut=element("div",wrap);donut.className="donut";
      let cursor=0;const stops=colored.map(([,v,color])=>{const left=cursor;cursor+=v/sum*100;return color+" "+left+"% "+cursor+"%";});
      donut.style.background="conic-gradient("+stops.join(",")+")";
      donut.setAttribute("role","img");donut.setAttribute("aria-label",title+" share of recorded playback");
      const hole=element("div",donut);hole.className="donut-hole";element("strong",hole,String(colored.length));element("small",hole,key==="provider"?"apps":key==="device"?"devices":"types");
    }
    if(!colored.length)element("p",section,isGenre?"No classified genres yet.":"No matching activity").className="empty";
    const list=element("div",section);list.className="metric-list";list.tabIndex=0;
    const max=Math.max(1,...colored.map(x=>x[1]));
    for(const [name,value,color] of colored){
      const label=this.displayLabel(key,name);
      const metricItem=element("div",list);metricItem.className="metric-item";const row=element("div",metricItem);row.className="row";const left=element("span",row);const swatch=element("i",left);swatch.className="swatch";swatch.style.backgroundColor=color;left.append(document.createTextNode(label));element("strong",row,this.duration(value));
      const track=element("div",metricItem);track.className="track";track.setAttribute("role","meter");track.setAttribute("aria-label",label+": "+this.duration(value));track.setAttribute("aria-valuemin","0");track.setAttribute("aria-valuemax",String(max));track.setAttribute("aria-valuenow",String(value));const fill=element("div",track);fill.className="fill";fill.style.width=Math.min(100,value/max*100)+"%";fill.style.backgroundColor=color;
    }
    if(isGenre&&colored.length)this.cardNote(section,"Classified genres only · labels may overlap.");
  }

  getCardSize() { return this.config?.panel==="overview"?7:4; }
}

class AvocardoHistoryQueryEditor extends HTMLElement {
  setConfig(config) {
    this.config = {...config};
    const root = this.shadowRoot || this.attachShadow({mode: "open"});
    root.replaceChildren();
    element("style",root,"label{display:grid;gap:.3rem;margin:.5rem 0}input{font:inherit;padding:.45rem}");
    for(const [key,label,options,fallback] of [["panel","Card content",panelModes,"overview"],["period","Default period",quickPeriodsFor(config.panel),"month"]]){const select=element("select",element("label",root,label));for(const [value,name] of options)element("option",select,name).value=value;select.value=config[key]||fallback;select.addEventListener("change",()=>{this.config={...this.config,[key]:select.value};this.dispatchEvent(new CustomEvent("config-changed",{bubbles:true,composed:true,detail:{config:this.config}}));});}
    for (const [key, label] of [["title", "Dashboard card title"], ["entry_id", "Integration entry ID (optional)"]]) {
      const input = element("input",element("label",root,label));
      input.value = config[key] || "";
      input.addEventListener("change", () => {
        this.config = {...this.config,[key]:input.value.trim()};
        this.dispatchEvent(new CustomEvent("config-changed",{bubbles:true,composed:true,detail:{config:this.config}}));
      });
    }
  }
}
if (!customElements.get("avocardo-history-query-card")) {
  customElements.define("avocardo-history-query-card", AvocardoHistoryQueryCard);
  customElements.define("avocardo-history-query-editor", AvocardoHistoryQueryEditor);
  window.customCards = window.customCards || [];
  window.customCards.push({type:"avocardo-history-query-card",name:"AvoCARDo History Overview",preview:false});
}
