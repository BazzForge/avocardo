// Execute the actual frontend source with minimal browser registration stubs.
const fs = require("node:fs");
const vm = require("node:vm");
const assert = require("node:assert/strict");
const source = fs.readFileSync("home-assistant-card/viewmetry-card.js","utf8");
const context = vm.createContext({URL, console, HTMLElement:class {}, customElements:{get(){return undefined},define(){}}, window:{customCards:[]}, performance:{now:()=>0}});
vm.runInContext(source,context);
vm.runInContext(`
const testNow = 1700000000000;
const settings = config({entity:"sensor.test"});
function sample(app,content_type,extra={}){
 return mediaData({states:{"sensor.test":{state:"playing",attributes:{app,content_type,state:"playing",title:"Example",artist:"Creator",album:"Collection",captured_at_ms:testNow,...extra}}}},settings,testNow);
}
for(const [app,type] of [["Spotify","music"],["AntennaPod","podcast"],["Smart AudioBook Player","audiobook"],["org.example.player","music"]]){
 const d=sample(app,type);
 check(d.category,type);check(d.artist,"Creator");check(d.album,"Collection");
 check(posterRatio(settings,d),"1/1");check(posterFit(settings,d),"contain");
}
function timed(state,extra={},offset=5000){return mediaData({states:{"sensor.test":{state,attributes:{app:"SmartTube",content_type:"video",title:"Example",captured_at_ms:testNow,position_ms:10000,duration_ms:30000,remaining_ms:20000,speed:1,...extra}}}},settings,testNow+offset);}
check(timed("playing").position,15000);
check(timed("playing").remaining,15000);
check(timed("playing").playing,true);
check(timed("paused").position,10000);
check(timed("buffering").position,10000);
check(timed("playing",{speed:2}).position,20000);
check(timed("playing",{},25000).position,30000);
check(timed("playing",{},60000).position,10000);
check(timed("playing",{speed:null}).position,10000);
const video=sample("Grayjay","video");
check(video.artist,"");check(posterRatio(settings,video),"16/9");check(posterFit(settings,video),"contain");
check(posterRatio(settings,sample("Plex","film")),"2/3");
check(sample("AntennaPod","podcast",{album:"Creator"}).album,"");
check(mediaCategory("constructor","unknown"),"");
check(categoryLabel("constructor"),"");
check(categoryLabel("audiobook"),"Audiobook");
const thumbSample={app:"SmartTube",video_id:"vcTWltkrEFo",video_id_status:"identified"};
const thumbSettings=config({smarttube_thumbnail_fallback:true});
check(smartTubeThumbnail(thumbSample,thumbSettings,true),"https://i.ytimg.com/vi/vcTWltkrEFo/mqdefault.jpg");
check(smartTubeThumbnail(thumbSample,settings,true),"");
check(smartTubeThumbnail(thumbSample,thumbSettings,false),"");
check(smartTubeThumbnail({...thumbSample,video_id_status:"conflicting_ids"},thumbSettings,true),"");
check(smartTubeThumbnail({...thumbSample,video_id:"../../abcde"},thumbSettings,true),"");
check(smartTubeThumbnail({...thumbSample,app:"Plex"},thumbSettings,true),"");
check(Object.hasOwn(exportDesign(thumbSettings),"smarttube_thumbnail_fallback"),false);
check(demoData("AntennaPod").category,"podcast");
check(demoData("AntennaPod").title,"Example podcast episode");
check(demoData("Smart AudioBook Player").artist,"Example author");
check(demoData("Spotify").album,"Example album");
check(demoData("Spotify").director,"");
check(demoData("Spotify").duration,235000);
check(demoData("TiviMate").live,true);
check(demoData("TiviMate").channel,"Example channel");
check(posterRatio(settings,demoData("TiviMate")),"1/1");
check(posterRatio(settings,demoData("Grayjay")),"16/9");
check(posterRatio(config({poster_ratio:"portrait"}),sample("Spotify","music")),"2/3");
check(posterFit(config({poster_fit:"cover"}),sample("Spotify","music")),"cover");

const deployed=config({device_title:"Private room name",channel_logos:false,smarttube_thumbnail_fallback:false,entity:"sensor.private",artwork_entity:"image.private",player:"media_player.private",volume_entity:"media_player.volume",remote_entity:"remote.private",scripts:{find:"script.private"},media_bridge_editor_id:"local-unique",editor_dashboard:"private-dashboard",editor_access:"both",history_path:"/private/history",poster:"right",visible:{artist:false}});
const design=exportDesign(deployed);
for(const key of LOCAL_CONFIG_KEYS.filter(k=>k!=="type"))check(Object.hasOwn(design,key),false);
check(design.poster,"right");
check(Object.hasOwn(design,"device_title"),false);
check(Object.hasOwn(design,"channel_logos"),false);
check(JSON.stringify(design).includes("Private room name"),false);
const imported=importDesign(deployed,{...design,poster:"top",device_title:"Other room",channel_logos:true,smarttube_thumbnail_fallback:true,entity:"sensor.other",editor_dashboard:"other",media_bridge_editor_id:"duplicate",history_path:"/other/history",scripts:{find:"script.other"}});
check(imported.poster,"top");
check(imported.device_title,"Private room name");
check(imported.channel_logos,false);
check(imported.smarttube_thumbnail_fallback,false);
const optedIn=config({...deployed,channel_logos:true,smarttube_thumbnail_fallback:true});
check(resetDesign(optedIn).channel_logos,true);
check(resetDesign(optedIn).smarttube_thumbnail_fallback,true);
check(importDesign(optedIn,{...design,channel_logos:false,smarttube_thumbnail_fallback:false}).channel_logos,true);
for(const key of LOCAL_CONFIG_KEYS)check(JSON.stringify(imported[key]),JSON.stringify(deployed[key]));
const reset=resetDesign(deployed);
check(reset.poster,DEFAULT.poster);
check(reset.visible.artist,DEFAULT.visible.artist);
for(const key of LOCAL_CONFIG_KEYS)check(JSON.stringify(reset[key]),JSON.stringify(deployed[key]));
const card = Object.create(MediaBridgeCard.prototype);
card._c=settings;
let redraws=0;
card.render=()=>{redraws++};
const entity={state:"playing",attributes:{app:"Spotify",content_type:"music",title:"Example",state:"playing",captured_at_ms:Date.now()}};
const h={states:{"sensor.test":entity},services:{},user:{is_admin:false}};
card.hass=h;
check(redraws,1);
card.hass={...h,states:{"sensor.test":{...entity,attributes:{...entity.attributes,diagnostic_counter:5,captured_at_ms:Date.now()}}}};
check(redraws,1);
card.hass={...h,states:{"sensor.test":{...entity,attributes:{...entity.attributes,title:"Another track"}}}};
check(redraws,2);
card._dragging=true;card.hass=h;check(redraws,2);
card._dragging=false;card._refreshLive();check(redraws,3);
card._preview=true;card.hass=h;check(redraws,3);
card._preview=false;
check(JSON.parse(card._liveSignature(Date.now()+200000))[0].online,false);

`,Object.assign(context,{check:assert.equal}));
console.log("Now Playing media parity checks passed");
