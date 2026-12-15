const fs=require("node:fs"),vm=require("node:vm"),assert=require("node:assert/strict");
const paths=["app/src/main/assets/history-dashboard/history-card.js","custom_components/avocardo_history/history-card.js"];
const extract=p=>fs.readFileSync(p,"utf8").split("// BEGIN SHARED HISTORY EXPORT")[1].split("// END SHARED HISTORY EXPORT")[0];
assert.equal(extract(paths[0]),extract(paths[1]),"export logic is identical on Android and HA");
const context=vm.createContext({TextEncoder,Intl});
const colors=p=>fs.readFileSync(p,"utf8").match(/const appColors=[^\n]+\nconst genreColors=[^\n]+\nconst palette=[^\n]+\nconst historyChartColor=[\s\S]*?\n};/)[0];
const known=p=>fs.readFileSync(p,"utf8").match(/const knownGenre=[^\n]+/)[0];
assert.equal(colors(paths[0]),colors(paths[1]),"dashboard palette and mapping are identical");
vm.runInContext(colors(paths[0])+"\n"+known(paths[0])+"\n"+extract(paths[0]),context);
const tools=vm.runInContext("HistoryExportTools",context);
const report=tools.model({scope:"local",from:"2026-12-01",to:"2026-12-15",zone:"UTC",seconds:60,daily:{"2026-12-01":60},breakdowns:{provider:{Plex:60}},recent:[{title:"=1+1",display_title:"external title",provider:"Plex",device:"TV",seconds:60,details:{secret:"private token"}}]},null,"Unavailable",{},x=>x);
assert.equal(report.cards.length,15);
const csv=new TextDecoder().decode(tools.csv(report,report.cards.filter(c=>c.key==="recent")));
assert.match(csv,/'=1\+1/);assert.doesNotMatch(csv,/private token|external title|Total playback/);
assert.match(csv,/Recent activity/);
assert.equal(report.source,"This device");
const partial=tools.model({scope:"household",from:"2026-12-01",to:"2026-12-15",zone:"UTC",cached_ms:1,insights:{viewing_stats:{films:3,titles_partial:false}}},null,"Offline",{},x=>x);
assert.match(partial.cards.find(c=>c.key==="ranked").rows[0].detail,/At least/);
assert.match(partial.status,/Downloaded/);

assert.equal(tools.dateRange("2026-12-01","2026-12-15","2026-12-15"),true);
assert.equal(tools.dateRange("2026-02-30","2026-12-15","2026-12-15"),false);
assert.equal(tools.dateRange("2026-12-16","2026-12-16","2026-12-15"),false);
assert.equal(tools.dateRange("2026-12-15","2026-12-01","2026-12-15"),false);
assert.equal(tools.dateRange("2024-12-15","2026-12-15","2026-12-15"),false);
assert.deepEqual(JSON.parse(JSON.stringify(tools.rangeQuery({period:"month",provider:"Plex",device:"TV",secret:"ignore"},"2026-12-01","2026-12-12"))),{period:"custom",start:"2026-12-01",end:"2026-12-12",provider:"Plex",device:"TV"});
assert.equal(tools.exactRange({from:"2026-12-01",to:"2026-12-12"},"2026-12-01","2026-12-12"),true);
assert.equal(tools.exactRange({from:"2026-12-02",to:"2026-12-12"},"2026-12-01","2026-12-12"),false);
const dialog=p=>fs.readFileSync(p,"utf8").split("  openHistoryExport(){")[1].split("\n  }")[0];
assert.equal(dialog(paths[0]),dialog(paths[1]));
assert.match(dialog(paths[0]),/grid-template-columns:repeat\(2,minmax\(0,1fr\)\)/);
assert.match(dialog(paths[0]),/flex-direction:row;justify-content:flex-start/);

const plain=x=>JSON.parse(JSON.stringify(x));
assert.deepEqual(plain(tools.presetRange("today","2026-12-15")),{start:"2026-12-15",end:"2026-12-15"});
assert.deepEqual(plain(tools.presetRange("week","2026-12-15")),{start:"2026-12-14",end:"2026-12-15"});
assert.deepEqual(plain(tools.presetRange("week","2027-01-01")),{start:"2026-12-28",end:"2027-01-01"});
assert.deepEqual(plain(tools.presetRange("month","2026-12-15")),{start:"2026-12-01",end:"2026-12-15"});
assert.deepEqual(plain(tools.presetRange("year","2026-12-15")),{start:"2026-01-01",end:"2026-12-15"});
assert.deepEqual(plain(tools.presetRange("year","2026-12-15",true)),{start:"2026-11-16",end:"2026-12-15"});
assert.deepEqual(plain(tools.exportQuery({provider:"Plex"},"2026-12-14","2026-12-15","week","2026-12-15")),{period:"week",provider:"Plex"});
assert.deepEqual(plain(tools.exportQuery({provider:"Plex"},"2026-12-13","2026-12-15","week","2026-12-15")),{period:"custom",start:"2026-12-13",end:"2026-12-15",provider:"Plex"});
assert.match(dialog(paths[0]),/export-presets/);

const colored=tools.model({scope:"local",from:"2026-12-01",to:"2026-12-15",zone:"UTC",seconds:180,daily:{"2026-12-01":60,"2026-12-02":120},breakdowns:{provider:{SmartTube:120,Plex:60},device:{"sensor.tv":120,"sensor.phone":60},genre:{Unknown:200,Action:120,Drama:60},type:{film:120,episode:60}}},null,"",{},x=>x);
assert.deepEqual(plain(colored.cards.find(c=>c.key==="provider").rows.map(r=>r.color)),["#ff5151","#e5a00d"]);
assert.deepEqual(plain(colored.cards.find(c=>c.key==="device").rows.map(r=>r.color)),["#a4d86b","#63b9a0"]);
assert.deepEqual(plain(colored.cards.find(c=>c.key==="genre").rows.filter(r=>r.chartVisible).map(r=>r.color)),["#f5ab42","#d777af"]);
assert.match(new TextDecoder().decode(tools.csv(colored,colored.cards.filter(c=>c.key==="genre"))),/Unknown/,"CSV still retains report rows");
const drawn=[];
context.document={createElement(tag){assert.equal(tag,"canvas");return {width:0,height:0,getContext(){return {fillStyle:"",font:"",measureText(s){return {width:s.length*8}},fillText(){},fillRect(x,y,w,h){if(w>0&&h>0)drawn.push(this.fillStyle)}}},toDataURL(){return "data:image/jpeg;base64,/9j/2Q=="}}}};
context.atob=s=>Buffer.from(s,"base64").toString("binary");
const selected=colored.cards.filter(c=>["provider","device","genre","trend"].includes(c.key));
for(const format of ["jpg","pdf"]){
  drawn.length=0;let saved;
  tools.save(colored,selected,format,{saveHistoryExport(kind,name,bytes){saved={kind,name,bytes}}});
  assert.equal(saved.kind,format);assert.ok(saved.bytes.length>0);
  for(const color of ["#ff5151","#e5a00d","#a4d86b","#63b9a0","#f5ab42","#d777af"])assert.ok(drawn.includes(color),format+" rendered "+color);
}

const compare=vm.runInContext("historyComparison",context);
for(const [period,from,to,start,end,labels] of [
 ["today","2026-12-15","2026-12-15","2026-12-14","2026-12-14",["Today","Yesterday"]],
 ["yesterday","2026-12-14","2026-12-14","2026-12-13","2026-12-13",["Yesterday","Day before yesterday"]],
 ["week","2026-12-14","2026-12-15","2026-12-07","2026-12-08",["This week","Last week"]],
 ["month","2026-12-01","2026-12-15","2026-11-01","2026-11-15",["This month","Last month"]],
 ["month","2026-03-01","2026-03-31","2026-02-01","2026-02-28",["This month","Last month"]],
 ["year","2026-01-01","2026-01-15","2025-01-01","2025-01-15",["This year","Last year"]],
 ["custom","2026-12-10","2026-12-12","2026-12-07","2026-12-09",["Selected range","Previous range"]]
]){
 const got=plain(compare({period},{from,to}));
 assert.deepEqual([got.start,got.end,got.labels],[start,end,labels]);
 const report=tools.model({from,to,seconds:120,zone:"UTC"},{from:start,to:end,seconds:60},"",{period},x=>x);
 const rows=report.cards.find(c=>c.key==="comparison").rows;
 assert.deepEqual(plain(rows.slice(0,2).map(r=>r.label)),labels);
}
assert.equal(compare({period:"all"},{from:"2026-01-01",to:"2026-12-15"}),null);
assert.equal(compare({period:"month"},{from:"2026-03-01",to:"2026-03-31"}).shorter,true);
assert.deepEqual(plain(compare({period:"year"},{from:"2026-11-16",to:"2026-12-15"}).labels),["Selected range","Previous range"]);
for(const p of paths)assert.match(fs.readFileSync(p,"utf8"),/if\(\["overview","provider","device","type","genre","film_genres","tv_genres"\]\.includes\(this.config.panel\)\)/);

for(const p of paths){
  const source=fs.readFileSync(p,"utf8");
  const periodCode=source.split("\n").filter(line=>line.startsWith("const quickPeriods=")||line.startsWith("const quickPeriodsFor=")).join("\n");
  const ctx=vm.createContext({});
  vm.runInContext(periodCode,ctx);
  const get=vm.runInContext("quickPeriodsFor",ctx);
  assert.deepEqual(plain(get("comparison").map(x=>x[0])),["today","week","month","year"]);
  assert.deepEqual(plain(get("overview").map(x=>x[0])),["today","week","month","all"]);
  assert.match(source,/friendly\("Your history is building"/);
  assert.match(source,/stat\(comparison.labels\[1\],"Not available yet"\)/);
}
const current={from:"2026-12-01",to:"2026-12-15",seconds:120,zone:"UTC"};
const noEarlier={from:"2026-11-01",to:"2026-11-15",seconds:0,coverage_start:null};
const missing=tools.model(current,noEarlier,"",{period:"month"},x=>x).cards.find(c=>c.key==="comparison").rows;
assert.equal(missing[0].label,"This month");
assert.equal(missing[0].seconds,120);
assert.equal(missing[1].label,"Last month");
assert.equal(missing[1].seconds,null);
assert.match(missing[1].detail,/Not enough history yet/);
assert.ok(!missing.some(r=>r.label==="Change"));
const recordedZero=tools.model(current,{...noEarlier,coverage_start:"2026-11-01"},"",{period:"month"},x=>x).cards.find(c=>c.key==="comparison").rows;
assert.equal(recordedZero[1].seconds,0);

assert.deepEqual(plain(compare({period:"today"},{from:"2026-12-14",to:"2026-12-14",cached_previous_period:true}).labels),["Downloaded range","Previous range"]);
const downloadedComparison=tools.model(current,{...noEarlier,seconds:60,coverage_start:"2026-11-01",comparison_snapshot:true},"",{period:"month"},x=>x).cards.find(c=>c.key==="comparison");
assert.match(downloadedComparison.note,/downloaded household history/);
assert.equal(downloadedComparison.rows[1].seconds,60);
