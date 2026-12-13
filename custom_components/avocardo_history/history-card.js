/* Optional, local Lovelace card for the History overview API. */
const frontendVersion="0.1.22";
const recentLimit=10;
const quickPeriods=[["today","Daily"],["week","Weekly"],["month","Monthly"],["all","All time"]];
const periods=[...quickPeriods,["yesterday","Yesterday"],["year","Year"],["custom","Custom"]];
const dimensions = [["provider", "Provider"], ["device", "Device"], ["type", "Content type"], ["genre", "Genre"]];
const appColors={Plex:"#e5a00d",SmartTube:"#ff5151",TiviMate:"#39a6ff",Spotify:"#1db954",YouTube:"#ff5151"};
const genreColors={Horror:"#ef626b",Action:"#f5ab42",Drama:"#d777af","Science Fiction":"#9b87f5",Comedy:"#4ebd8a",Crime:"#8b9bb4",Mystery:"#58b5c9",Thriller:"#e38c64",Animation:"#eac665",Family:"#65bfa8",Kids:"#86b5fa"};
const palette=["#a4d86b","#63b9a0","#83a9e3","#ce9cd9","#e3b477","#dd8d94","#9ea4df"];
const typeLabels={film:"Films",episode:"TV shows",video:"Online videos",music:"Music",live_tv:"Live TV",other:"Other"};
const knownGenre=name=>typeof name==="string"&&name.trim()!==""&&!["unknown","unclassified"].includes(name.trim().toLowerCase());
const validPoster=url=>typeof url==="string"&&url.length<=300&&!url.includes("..")&&(/^https:\/\/image\.tmdb\.org\/t\/p\/(?:w\d+|original)\/[A-Za-z0-9._-]+$/.test(url)||/^https:\/\/static\.tvmaze\.com\/uploads\/images\/[A-Za-z0-9_./-]+\.(?:jpg|jpeg|png)$/.test(url));
const minutes = value => new Intl.NumberFormat(undefined, {maximumFractionDigits: 1}).format(Math.max(0, Number(value) || 0) / 60) + " min";
function element(tag, parent, text) {
  const node = document.createElement(tag);
  if (text !== undefined) node.textContent = text;
  parent.append(node);
  return node;
}

class AvocardoHistoryQueryCard extends HTMLElement {
  static getConfigElement() { return document.createElement("avocardo-history-query-editor"); }
  static getStubConfig() { return {title: "AvoCARDo History"}; }

  setConfig(config) {
    this.config = {...config};
    this.request = (this.request || 0) + 1;
    this.initialLoaded=false;
    this.render();
    this.maybeLoad();
  }

  set hass(value) { this.connection = value; this.maybeLoad(); }
  connectedCallback() { this.maybeLoad(); }
  disconnectedCallback() {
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
      @media(max-width:350px){.grid{grid-template-columns:minmax(0,1fr)}}
    `);
    const card = element("ha-card", root);
    const topline=element("div",card);topline.className="topline";
    const header = element("div",topline);header.className="header";
    const mark=element("div",header,"🥑");mark.className="mark";mark.setAttribute("aria-hidden","true");
    const heading=element("div",header);heading.className="brand-copy";
    element("h2",heading,this.config.title || "AvoCARDo History");
    this.versionLine=element("p",heading,"v"+frontendVersion);this.versionLine.className="version-line";
    const quick=element("div",topline);quick.className="quick-periods";quick.setAttribute("role","group");quick.setAttribute("aria-label","History period");
    const quickButtons=new Map();
    let selectedPeriod="month",appliedPeriod="month";
    const paintQuick=()=>{for(const [key,button] of quickButtons)button.setAttribute("aria-pressed",String(key===appliedPeriod));};
    for(const [key,label] of quickPeriods){
      const button=element("button",quick,label);button.type="button";button.className="quick-period";quickButtons.set(key,button);
      button.setAttribute("aria-pressed",String(key==="month"));
    }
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
        const result = await this.connection.callWS(args);
        if (id === this.request && this.isConnected){
          this.show(result);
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
    this.result.replaceChildren();
    this.status.textContent = "";
    this.versionLine.textContent="v"+frontendVersion+" - Updated "+new Intl.DateTimeFormat("en-GB",{day:"2-digit",month:"short",year:"numeric",hour:"2-digit",minute:"2-digit",hourCycle:"h23",timeZone:data.zone}).format(new Date()).replace(",","");
    const total=Math.max(0,Number(data.seconds)||0);
    const hero=element("section",this.result);hero.className="hero";
    const primary=element("div",hero);
    element("div",primary,"TOTAL PLAYBACK").className="eyebrow";
    element("div",primary,this.duration(total)).className="total";
    element("p",primary,data.from===data.to?data.from:data.from+" – "+data.to).className="muted";
    const minis=element("div",hero);minis.className="hero-stats";
    for(const [key,title] of [["provider","Top provider"],["device","Top device"],["type","Top content"],["genre","Top genre"]]){
      const mini=element("div",minis);mini.className="mini";
      element("span",mini,title);
      const top=Object.entries(data.breakdowns?.[key]||{}).filter(([name])=>key!=="genre"||knownGenre(name)).sort((a,b)=>b[1]-a[1])[0];
      element("strong",mini,top?this.displayLabel(key,top[0]):"—");
    }
    for(const [key,select] of Object.entries(this.filters)){
      const previous=select.value;select.replaceChildren();element("option",select,"All").value="";
      const options=new Set(data.options?.[key]||[]);if(previous)options.add(previous);
      for(const value of options)if(key!=="genre"||knownGenre(value))element("option",select,this.displayLabel(key,value)).value=value;
      select.value=key==="genre"&&previous&&!knownGenre(previous)?"":previous;
    }
    const trend=element("section",this.result);trend.className="trend";
    const trendHead=element("div",trend);trendHead.className="section-head";
    element("h3",trendHead,"Viewing over time");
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
      if(stride>1)element("p",trend,"Hours per "+stride+"-day group (last group may be shorter)").className="muted";

    }else element("p",trend,"No recorded viewing").className="empty";
    this.viewingHabits(this.result,data);
    const grid=element("div",this.result);grid.className="grid";
    const groups=data.breakdowns||{};
    for(const [key,label,icon] of [["provider","Apps used","▶"],["device","Devices used","▣"],["type","Content types","▤"]])
      this.chart(grid,label,Object.entries(groups[key]||{}),key,icon,total);
    for(const [key,label,kind,icon] of [["film_genres","Film genres","film","◉"],["tv_genres","TV show genres","episode","▣"]]){
      const available=Object.prototype.hasOwnProperty.call(groups,key);
      this.chart(grid,label,Object.entries(groups[key]||{}),key,icon,Number(groups.type?.[kind])||0,available?Number(data.unclassified?.[kind])||0:null);
    }
    this.chart(grid,"All genres",Object.entries(groups.genre||{}),"genre","♫",total);
    const allRecent=Array.isArray(data.recent)?data.recent:[];
    const log=element("section",this.result);log.className="activity";const head=element("div",log);head.className="section-head";element("h3",head,"Recent activity");const toggle=element("button",head,"Filters ▾");toggle.type="button";toggle.className="filter-toggle";toggle.setAttribute("aria-expanded","false");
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
      const event=element("button",feed);event.className="event";event.type="button";event.setAttribute("aria-expanded","false");
      element("span",event,activity.type==="music"?"♫":"▶").className="glyph";
      this.activityThumbnail(event,activity);
      const body=element("div",event);
      element("p",body,activity.title||this.displayLabel("type",activity.type)||"Media activity").className="event-title";
      const date=new Intl.DateTimeFormat(undefined,{dateStyle:"medium",timeStyle:"short",timeZone:data.zone}).format(new Date(activity.last_seen*1000));
      element("p",body,[activity.provider,this.deviceLabel(activity.device),date].filter(Boolean).join(" · ")).className="event-meta";
      element("span",event,this.duration(activity.seconds)+"  ›").className="duration";
      const detail=element("div",feed);detail.className="event-detail";detail.hidden=true;
      event.addEventListener("click",()=>{
        const open=detail.hidden;
        for(const other of feed.querySelectorAll(".event-detail")){other.hidden=true;other.replaceChildren();}
        for(const other of feed.querySelectorAll(".event"))other.setAttribute("aria-expanded","false");
        if(open){this.activityDetails(detail,activity,date);detail.hidden=false;event.setAttribute("aria-expanded","true");}
      });
    }
    };for(const select of Object.values(controls))select.addEventListener("change",draw);draw();
  }

  viewingHabits(parent,data) {
    const card=element("section",parent);card.className="trend viewing-habits";
    element("h3",card,"Viewing habits");
    const hours=data.video_hours;
    if(!hours||!Array.isArray(hours.seconds)||hours.seconds.length!==24||
       !Number.isInteger(hours.days)||hours.days<1||hours.days>730||
       !Number.isFinite(hours.unknown_seconds)||hours.unknown_seconds<0||
       hours.seconds.some(v=>!Number.isFinite(v)||v<0)){
      element("p",card,"Hourly viewing data unavailable. Update the History integration.").className="empty";return;
    }
    const values=hours.seconds.map(v=>v/60/hours.days);
    const max=Math.max(...values),partial=hours.unknown_seconds>0.001;
    element("p",card,"Video only · Average recorded minutes per day · "+hours.days+" calendar days · "+data.zone).className="muted";
    if(partial)element("p",card,"Partial coverage · "+this.duration(hours.unknown_seconds)+" of video playback has no retained clock hour. Averages are minimum recorded values.").className="muted";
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
    element("p",card,"Films, TV shows, online video and live TV · Music excluded").className="muted";
  }

  activityThumbnail(event,activity) {
    const url=activity.details?.poster_url;
    if(!activity.title||!validPoster(url))return;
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

  activityDetails(panel,activity,date) {
    panel.replaceChildren();
    panel.classList.remove("has-art");
    const detail=activity.details||{};
    const url=typeof detail.poster_url==="string"?detail.poster_url:"";
    if(validPoster(url)){
      const art=element("div",panel);art.className="detail-art";art.hidden=true;
      const img=document.createElement("img");img.alt="Recorded artwork";img.referrerPolicy="no-referrer";img.decoding="async";
      img.addEventListener("load",()=>{if(art.parentNode===panel&&img.naturalWidth>0&&img.naturalHeight>0){art.hidden=false;panel.classList.add("has-art");}},{once:true});
      img.addEventListener("error",()=>{if(art.parentNode===panel){art.remove();panel.classList.remove("has-art");}},{once:true});
      art.append(img);img.src=url;
    }
    const copy=element("div",panel);copy.className="detail-copy";
    element("h3",copy,activity.title||this.displayLabel("type",activity.type)||"Media activity");
    element("p",copy,[this.displayLabel("type",activity.type),detail.release_date,detail.rating?String(detail.rating)+"/10":""].filter(Boolean).join(" · ")).className="muted";
    element("p",copy,[activity.provider,this.deviceLabel(activity.device),date,this.duration(activity.seconds)].filter(Boolean).join(" · ")).className="muted";
    if(Array.isArray(detail.genres)&&detail.genres.length)element("p",copy,detail.genres.join(" · "));
    element("p",copy,detail.synopsis||"Synopsis was not retained for this activity.");
    if(detail.director)element("p",copy,"Director: "+detail.director);
    if(detail.cast)element("p",copy,"Cast: "+detail.cast);
    if(detail.source==="TMDB")element("p",copy,"This product uses the TMDB API but is not endorsed or certified by TMDB.").className="muted";
    if(detail.source==="TVmaze")element("p",copy,"Metadata: TVmaze · CC BY-SA").className="muted";
    const link=typeof detail.metadata_url==="string"?detail.metadata_url:"";
    if(/^https:\/\/www\.themoviedb\.org\/(movie|tv)\/\d+(?:\/season\/\d+\/episode\/\d+)?$/.test(link)||/^https:\/\/www\.tvmaze\.com\/(episodes|shows)\/\d+(?:\/[A-Za-z0-9_-]+)?$/.test(link)){
      const a=element("a",copy,"More information");a.href=link;a.target="_blank";a.rel="noopener noreferrer";
    }
  }

  chart(grid,title,rows,key,icon,total,unknown) {
    const section=element("section",grid);section.className="metric";section.setAttribute("aria-label",title);
    const head=element("div",section);head.className="metric-head";element("span",head,icon).className="glyph";element("h3",head,title);
    const isGenre=key==="genre"||key.endsWith("_genres");
    if(unknown===null){element("p",section,"Update the History integration to enable this breakdown.").className="empty";return;}
    const sorted=rows.filter(([name,v])=>(!isGenre||knownGenre(name))&&Number.isFinite(Number(v))&&Number(v)>0).sort((a,b)=>b[1]-a[1]);
    const colored=sorted.map(([name,value],i)=>[name,Number(value),key==="provider"?(Object.hasOwn(appColors,name)?appColors[name]:palette[i%palette.length]):isGenre?(Object.hasOwn(genreColors,name)?genreColors[name]:palette[i%palette.length]):palette[i%palette.length]]);
    // Only mutually exclusive breakdowns use a donut. Genre tags may overlap.
    const sum=colored.reduce((n,x)=>n+x[1],0);
    if(!isGenre&&sum>0){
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
      const row=element("div",list);row.className="row";const left=element("span",row);const swatch=element("i",left);swatch.className="swatch";swatch.style.backgroundColor=color;left.append(document.createTextNode(label));element("strong",row,this.duration(value));
      const track=element("div",list);track.className="track";track.setAttribute("role","meter");track.setAttribute("aria-label",label+": "+this.duration(value));track.setAttribute("aria-valuemin","0");track.setAttribute("aria-valuemax",String(max));track.setAttribute("aria-valuenow",String(value));const fill=element("div",track);fill.className="fill";fill.style.width=Math.min(100,value/max*100)+"%";fill.style.backgroundColor=color;
    }
    if(isGenre&&colored.length)element("p",section,"Classified genres only · labels may overlap.").className="genre-note";
  }

  getCardSize() { return 7; }
}

class AvocardoHistoryQueryEditor extends HTMLElement {
  setConfig(config) {
    this.config = {...config};
    const root = this.shadowRoot || this.attachShadow({mode: "open"});
    root.replaceChildren();
    element("style",root,"label{display:grid;gap:.3rem;margin:.5rem 0}input{font:inherit;padding:.45rem}");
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
