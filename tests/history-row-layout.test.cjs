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

for(const path of ["custom_components/avocardo_history/history-card.js","app/src/main/assets/history-dashboard/history-card.js"]){
 const source=fs.readFileSync(path,"utf8");
 assert.match(source,/button\.event\[aria-expanded="true"\]\{grid-template-columns:minmax\(0,1fr\)/);
 assert.match(source,/\.event-detail \.detail-art img\{display:block;width:100%;height:auto/);
 assert.match(source,/\[aria-expanded="true"\] \.event-meta\{display:none!important/);
 const context=vm.createContext({HTMLElement:class{},customElements:{get(){},define(){}},window:{customCards:[]},check:assert.equal});
 vm.runInContext(source,context);
 vm.runInContext(`
 const makeRow=()=>({expanded:"false",setAttribute(key,value){if(key==="aria-expanded")this.expanded=value;}});
 const makeDetail=()=>({hidden:true,contents:null,replaceChildren(){this.contents=null;}});
 const a=makeRow(),b=makeRow(),one=makeDetail(),two=makeDetail();
 const feed={querySelectorAll(selector){return selector===".event-detail"?[one,two]:[a,b];}};
 const card={activityDetails(panel,activity){panel.contents=activity;}};
 const toggle=(row,panel,name)=>AvocardoHistoryQueryCard.prototype.toggleActivity.call(card,feed,row,panel,name,"date");
 toggle(a,one,"First");check(a.expanded,"true");check(one.hidden,false);check(one.contents,"First");check(two.hidden,true);
 toggle(b,two,"Second");check(a.expanded,"false");check(one.hidden,true);check(one.contents,null);check(b.expanded,"true");check(two.hidden,false);check(two.contents,"Second");
 toggle(b,two,"Second");check(b.expanded,"false");check(two.hidden,true);check(two.contents,null);
 `,context);
}
console.log("Expanded activity accordion and full-width artwork regression checks passed");

for(const path of ["custom_components/avocardo_history/history-card.js","app/src/main/assets/history-dashboard/history-card.js"]){
 const css=fs.readFileSync(path,"utf8");
 assert.match(css,/\.layout-tile>\.activity \.feed,\.result>\.activity \.feed\{height:auto;min-height:0;max-height:none;overflow:auto;flex:1 1 clamp\(320px,80cqw,620px\)/);
 assert.doesNotMatch(css,/\.layout-tile>\.activity \.feed\{max-height:clamp/);
}
console.log("Recent activity flexible height regression checks passed");

const rowEditorSource=fs.readFileSync("custom_components/avocardo_history/history-card.js","utf8");
assert.match(rowEditorSource,/\.studio-layout\.is-editing>\.row-move-tools\{grid-column:1\/-1/);
assert.match(rowEditorSource,/\.studio-layout\.is-editing\{margin-top:20px/);
assert.match(rowEditorSource,/rowBar=element\("div",grid\)/);
assert.doesNotMatch(rowEditorSource,/rowBar=element\("div",tile\)/);
assert.match(rowEditorSource,/grid\.insertBefore\(control\.bar,tile\)/);
assert.match(rowEditorSource,/for\(const \{bar\} of rowControls\.values\(\)\)bar\.hidden=true/);
assert.match(rowEditorSource,/if\(width===lastRowWidth\)return/);
console.log("Full-width editing row headers and resize guard regression checks passed");

assert.match(rowEditorSource,/\.studio-layout\.is-editing\{margin-top:20px;row-gap:14px;padding-block:12px 24px/);
assert.match(rowEditorSource,/\.row-drop-indicator\{[^}]*height:24px/);
assert.match(rowEditorSource,/const low=prev\?prev\.bottom-3:bounds\.top-8/);
assert.match(rowEditorSource,/const high=next\?next\.top\+3:bounds\.bottom\+8/);
assert.match(rowEditorSource,/y:\(gapStart\+gapEnd\)\/2/);
console.log("Larger row insertion target regression checks passed");
