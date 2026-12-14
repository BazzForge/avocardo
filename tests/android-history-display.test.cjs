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
const title={textContent:"OK"}, event={_avocardoActivity:activity,querySelector(q){return q===".event-title"?title:null;}};
let thumbnails=0;
const fake={result:{querySelectorAll(){return [event]}},activityThumbnail(){thumbnails++;}};
activity.display_title="Recovered title";
AvocardoHistoryQueryCard.prototype.refreshAndroidDisplay.call(fake);
check(title.textContent,"Recovered title");check(thumbnails,1);
`,Object.assign(context,{check:assert.equal}));
assert.match(fs.readFileSync(path+"adapter.js","utf8"),/window\.buddyHistoryDisplay/);
assert.match(fs.readFileSync(path+"index.html","utf8"),/img-src data:; connect-src 'none'/);
