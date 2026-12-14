const fs=require("node:fs");
const vm=require("node:vm");
const assert=require("node:assert/strict");
const source=fs.readFileSync("custom_components/avocardo_history/history-card.js","utf8");
const context=vm.createContext({HTMLElement:class{},customElements:{get(){return undefined},define(){}},window:{customCards:[]},check:assert.equal});
vm.runInContext(source,context);
vm.runInContext(`
const layout=[{panel:"totals",size:"full"},{panel:"trend",size:"half",title:"Custom"},{panel:"habits",size:"half",color:"#123456"},{panel:"recent",size:"full"}];
const rows=[[0],[1,2],[3]];
const moved=moveHistoryRow(layout,rows,1,-1);
check(moved.map(x=>x.panel).join(","),"trend,habits,totals,recent");
check(moved.map(x=>String(x.rowStart)).join(","),"false,false,true,true");
check(moved[0].title,"Custom");check(moved[1].color,"#123456");check(moved[1].size,"half");
check(layout[0].panel,"totals");
check(moveHistoryRow(layout,rows,0,-1),null);
check(moveHistoryRow(layout,rows,2,1),null);
check(moveHistoryRow(layout,[[0,2],[1,3]],1,-1),null);
const down=moveHistoryRow(layout,rows,1,1);
check(down.map(x=>x.panel).join(","),"totals,recent,trend,habits");
check(down[2].rowStart,true);check(down[3].rowStart,false);
`,context);
assert.match(source,/studio-standalone\]\) \.brand-copy\{flex-direction:row/);
assert.match(source,/feed>button\.event\{flex:0 0 auto;height:auto/);
assert.match(source,/mdi:table-row-up/);
assert.match(source,/mdi:table-row-down/);
console.log("History row movement and layout regression checks passed");

for(const path of ["custom_components/avocardo_history/history-card.js","app/src/main/assets/history-dashboard/history-card.js"]){
 const context=vm.createContext({HTMLElement:class{},customElements:{get(){return undefined},define(){}},window:{customCards:[]},check:assert.equal});
 vm.runInContext(fs.readFileSync(path,"utf8"),context);
 vm.runInContext(`
 const sample={provider:"SmartTube",details:{source:"Local SmartTube artwork",thumbnail_jpeg:"/9j/2Q=="}};
 check(historyArtwork(sample),"data:image/jpeg;base64,/9j/2Q==");
 check(historyArtwork({...sample,provider:"Plex"}),"");
 check(historyArtwork({...sample,details:{...sample.details,thumbnail_jpeg:"https://example.com/x"}}),"");
 check(historyArtwork({...sample,details:{...sample.details,thumbnail_jpeg:"/9j/"+"A".repeat(11000)}}),"");
 check(historyArtwork({...sample,details:{...sample.details,source:"YouTube API"}}),"");
 `,context);
}
console.log("SmartTube local artwork renderer regression checks passed");

require('./android-history-display.test.cjs');
