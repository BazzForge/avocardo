const fs=require("node:fs"),vm=require("node:vm"),assert=require("node:assert/strict");
const path="app/src/main/assets/history-dashboard/";
const context=vm.createContext({HTMLElement:class{},customElements:{get(){},define(){}},window:{customCards:[]}});
vm.runInContext(fs.readFileSync(path+"history-card.js","utf8"),context);
vm.runInContext(`
const activity={provider:"SmartTube",title:"OK — Creator",details:{history_video_id:"AbCdEf123_-"},android_display_jpeg:"/9j/AA=="};
check(historyArtwork(activity),"data:image/jpeg;base64,/9j/AA==");
check(historyArtwork({...activity,android_display_jpeg:"https://example.com/image"}),"");
check(historyArtwork({...activity,details:{history_video_id:"bad"}}),"");
check(historyArtwork({...activity,provider:"Plex"}),"");
const poster={provider:"Plex",type:"episode",title:"Example",details:{source:"TMDB",poster_url:"https://image.tmdb.org/t/p/w500/example.jpg"},android_display_jpeg:"/9j/AA=="};
check(historyArtwork(poster),"data:image/jpeg;base64,/9j/AA==");
check(historyArtwork({...poster,android_display_jpeg:undefined}),"");
check(historyArtwork({...poster,details:{source:"TMDB",poster_url:"https://example.com/private.jpg"}}),"");
const title={textContent:"OK"}, event={_avocardoActivity:activity,querySelector(q){return q===".event-title"?title:null;}};
let thumbnails=0;
const fake={result:{querySelectorAll(){return [event]}},activityThumbnail(){thumbnails++;}};
activity.display_title="Recovered title";
AvocardoHistoryQueryCard.prototype.refreshAndroidDisplay.call(fake);
check(title.textContent,"Recovered title");check(thumbnails,1);
`,Object.assign(context,{check:assert.equal}));
assert.match(fs.readFileSync(path+"adapter.js","utf8"),/window\.buddyHistoryDisplay/);
assert.match(fs.readFileSync(path+"index.html","utf8"),/img-src data:; connect-src 'none'/);

assert.match(fs.readFileSync(path+"history-card.js","utf8"),/this\.connection\?\.prepareRecent\?\.\(data,recent\)/);
(async()=>{
  let bridge,request,visibleRequest,redraws=0,token=0,refreshTick,refreshes=0,online=true;
  const card={setConfig(){},set hass(value){bridge=value;},style:{getPropertyValue(){return "";}},
    refreshAndroidDisplay(){redraws++;}};
  const els={notice:{},dashboard:{append(){}}};
  const window={};
  const adapter=vm.createContext({
    window,document:{createElement(){return card;},getElementById(key){return els[key];},body:{style:{}}},
    MutationObserver:class{observe(){}},setTimeout(){return 1;},clearTimeout(){},
    setInterval(callback,ms){assert.equal(ms,60000);refreshTick=callback;return 1;},
    BuddyHistory:{
      connectionAvailable(){return online;},
      request(body){request=JSON.parse(body);},
      visible(report,ids){visibleRequest={report,ids:JSON.parse(ids)};return JSON.stringify({token:String(++token),images:{"AbCdEf123_-":"/9j/AA=="}});}
    }
  });
  vm.runInContext(fs.readFileSync(path+"adapter.js","utf8"),adapter);
  const p=bridge.callWS({type:"avocardo_history/overview",query:{period:"month"}});
  const mainId=request.id;
  const rowA={title:"Recovered title",provider:"SmartTube",details:{history_video_id:"AbCdEf123_-"}};
  const rowB={title:"Other",provider:"SmartTube",details:{history_video_id:"ZyXwVu987_-"}};
  window.buddyHistoryReply(request.id,true,JSON.stringify({recent:[rowA,rowB]}));
  const report=await p;
  bridge.showHistoryNotice({cached_ms:123,cached_previous_period:true});
  const originalNotice=els.notice.textContent;
  assert.match(originalNotice,/Previous period shown/);
  const comparison=bridge.callWS({type:"avocardo_history/overview",query:{period:"custom",start:"2026-11-01",end:"2026-11-30"}});
  const comparisonId=request.id;
  window.buddyHistoryReply(comparisonId,true,JSON.stringify({recent:[],updated_ms:456}));
  await comparison;
  assert.equal(els.notice.textContent,originalNotice,"comparison response must not replace visible history notice");
  bridge.showHistoryNotice({cache_unavailable:true,downloaded_ms:456});
  assert.match(els.notice.textContent,/Couldn’t save/);
  assert.doesNotMatch(els.notice.textContent,/Last downloaded/);
  bridge.prepareRecent(report,report.recent);
  assert.equal(report.recent[0].android_display_jpeg,"/9j/AA==","cached image available synchronously before render");
  assert.deepEqual(visibleRequest.ids,["AbCdEf123_-","ZyXwVu987_-"]);
  bridge.prepareRecent(report,[report.recent[1]]);
  assert.equal(report.recent[0].android_display_jpeg,undefined,"evicted row drops embedded JPEG");
  assert.deepEqual(visibleRequest.ids,["ZyXwVu987_-"]);
  window.buddyHistoryArtwork("1",JSON.stringify({"AbCdEf123_-":"/9j/AA==","ZyXwVu987_-":"/9j/AA=="}));
  assert.equal(report.recent[1].android_display_jpeg,undefined,"late obsolete callback ignored");
  window.buddyHistoryArtwork("2",JSON.stringify({"AbCdEf123_-":"/9j/AA==","ZyXwVu987_-":"/9j/AA=="}));
  assert.equal(report.recent[0].android_display_jpeg,undefined,"never attach images outside visible list");
  assert.equal(report.recent[1].android_display_jpeg,"/9j/AA==");
  assert.equal(redraws,1);
  window.buddyHistoryDisplay(mainId,JSON.stringify({"AbCdEf123_-":"Recovered title"}),JSON.stringify({"AbCdEf123_-":"Video synopsis","ZyXwVu987_-":"Second synopsis"}));
  assert.equal(report.recent[0].display_synopsis,"Video synopsis");
  assert.equal(report.recent[1].display_synopsis,"Second synopsis");
  assert.equal(report.recent[0].display_synopsis_source,"YouTube Data API");
  bridge.prepareRecent(report,[]);
  assert.equal(report.recent[1].android_display_jpeg,undefined);
  const many=Array.from({length:11},(_,i)=>({title:"Example",provider:"SmartTube",details:{history_video_id:String(i).padStart(11,"0")}}));
  bridge.prepareRecent(report,many);
  assert.equal(visibleRequest.ids.length,10);
  const extraId=many[10].details.history_video_id;
  window.buddyHistoryArtwork(String(token),JSON.stringify({[extraId]:"/9j/AA=="}));
  assert.equal(many[10].android_display_jpeg,undefined,"artwork cannot extend beyond ten requested IDs");
  bridge.prepareRecent(report,[]);
  assert.deepEqual(visibleRequest.ids,[]);
  assert.equal(typeof refreshTick,"function");
  Object.assign(card,{
    isConnected:true,lastQuery:{period:"month"},latestData:{cached_ms:123},
    form:{requestSubmit(){refreshes++;}},submitButton:{disabled:false},
    period:{value:""},filters:{provider:{value:""}},
    shadowRoot:{querySelector(){return null;},querySelectorAll(){return [];}}
  });
  online=false;refreshTick();assert.equal(refreshes,0,"do not redraw downloaded history while disconnected");
  online=true;refreshTick();assert.equal(refreshes,1,"downloaded history is retried after reconnection");
  card.layoutDraft=[];refreshTick();assert.equal(refreshes,1,"do not interrupt editing");
  card.layoutDraft=null;
  card.filters.provider.value="Plex";refreshTick();assert.equal(refreshes,1,"preserve an unsaved filter");
  card.filters.provider.value="";
  card.shadowRoot.querySelector=()=>({});refreshTick();assert.equal(refreshes,1,"do not close open details or dialogs");
  card.shadowRoot.querySelector=()=>null;
  card.latestData={downloaded_ms:456};refreshTick();assert.equal(refreshes,1,"do not repeatedly redraw live history");
  card.latestData={cached_ms:123};card.submitButton.disabled=true;refreshTick();assert.equal(refreshes,1,"do not overlap queries");
  card.submitButton.disabled=false;refreshTick();assert.equal(refreshes,2,"resume retries when safe");
  const proto=vm.runInContext("AvocardoHistoryQueryCard.prototype",context);
  let requests=0;
  await proto.loadExtendedData.call({config:{panel:"overview"},connection:{callWS(){requests++;throw Error("Unexpected offline comparison");}}},{period:"month"},{cached_ms:123},1);
  assert.equal(requests,0,"downloaded reports never request a live comparison");
})().catch(error=>{console.error(error);process.exitCode=1;});

// TV D-pad selection should favor the aligned action and leave native fields alone.
{
  let onKey,focused,scrolled,prevented=0,stopped=0,modal=null;
  const make=(x,y)=>({tabIndex:0,disabled:false,closest(){return null;},getClientRects(){return [1];},
    getBoundingClientRect(){return {left:x,top:y,right:x+40,bottom:y+30};},
    matches(){return false;},focus(){focused=this;},scrollIntoView(){scrolled=this;}});
  const first=make(0,0),below=make(0,80),right=make(50,0),diagonal=make(55,40);
  const root={activeElement:first,addEventListener(name,fn){assert.equal(name,"keydown");onKey=fn;},
    querySelector(){return modal;},querySelectorAll(){return [first,diagonal,below,right];}};
  const card={shadowRoot:root,setConfig(){},set hass(v){},style:{getPropertyValue(){return "";}}};
  const ctx=vm.createContext({window:{buddyTvNavigation:true},document:{createElement(){return card;},getElementById(){return {append(){}};},body:{style:{}}},
    MutationObserver:class{observe(){}},setInterval(){},getComputedStyle(){return {visibility:"visible"};}});
  vm.runInContext(fs.readFileSync(path+"adapter.js","utf8"),ctx);
  const key=k=>onKey({key:k,preventDefault(){prevented++;},stopPropagation(){stopped++;}});
  key("ArrowDown");assert.equal(focused,below);assert.equal(scrolled,below);
  key("ArrowRight");assert.equal(focused,right);
  first.matches=q=>q.includes("select");key("ArrowDown");assert.equal(prevented,2,"do not hijack native form controls");
  // An open dialog is authoritative even when focus is left on a native field
  // behind it. Any arrow enters the dialog instead of scrolling the old page.
  const modalAction=make(10,10),modalRight=make(80,10),disabled=make(0,0);
  disabled.matches=q=>q===":disabled";
  modal={contains:el=>[modalAction,modalRight,disabled].includes(el),querySelectorAll:()=>[disabled,modalAction,modalRight]};
  key("ArrowUp");assert.equal(focused,modalAction);assert.equal(prevented,3);
  root.activeElement=modalAction;
  key("ArrowRight");assert.equal(focused,modalRight);
  root.activeElement=modalRight;
  key("ArrowRight");assert.equal(stopped,1,"do not escape modal at right edge");
  modal.querySelectorAll=()=>[];
  key("ArrowLeft");assert.equal(stopped,2,"empty modal also traps arrows");
}
