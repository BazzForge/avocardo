// AvoCARDo Player 0.1.12-dev — isolated YouTube preview lifecycle checks
const FIELDS=[["device","Device title"],["status","Connection status"],["source","App / source"],["title","Media title"],["series","Series / episode"],["year","Release year"],["runtime","Runtime"],["genre","Genre"],["artist","Artist"],["album","Album"],["rating","Rating"],["director","Director"],["cast","Cast"],["channel","TV channel"],["schedule","TV schedule"],["next_programme","Next programme"],["synopsis","Synopsis"],["poster","Artwork"],["progress","Progress bar"],["seek","Seek slider"],["volume_popup","Volume popup"],["elapsed","Elapsed time"],["remaining","Remaining time"],["duration","Total duration"],["percent","Progress percentage"],["timing_status","Timing quality"],["previous","Previous"],["rewind","Rewind"],["play","Play / pause"],["forward","Fast forward"],["next","Next"],["volume","Volume"],["back","Back"],["home","Home"],["menu","Menu"],["dpad","Directional pad"],["power","Power"],["find","Find remote"],["history","History shortcut"],["synopsis_heading","Synopsis heading"],["remote_heading","Remote controls heading"],["media_group","Media layout"],["metadata_group","Metadata layout"],["timings_group","Timing layout"],["buttons_group","Remote button layout"],["header_group","Header layout"],["volume_slider","Volume slider"],["volume_label","Volume label"],["mute","Mute button"],["volume_up","Volume up"],["volume_down","Volume down"],["up","D-pad up"],["down","D-pad down"],["left","D-pad left"],["right","D-pad right"],["ok","D-pad OK"]];
const ORDER=["header","media","synopsis","progress","controls"];
const APP_COLORS={Plex:"#E5A00D",SmartTube:"#FF3838",TiviMate:"#2196F3",Spotify:"#1DB954",YouTube:"#FF3838",Grayjay:"#53BEE3",AntennaPod:"#63B9A0","Smart AudioBook Player":"#CFAA72"};
function appColor(source,colors){const key=Object.keys(APP_COLORS).find(k=>source?.toLowerCase()===k.toLowerCase()||source?.toLowerCase()===k.toLowerCase()+" (test)");return key?(hex(colors?.[key])||APP_COLORS[key]):""}
function sourceColors(c,d){const colour=d.online&&d.active?appColor(d.source,c.app_colors):"";return {label:c.source_app_color?colour:"",border:c.border_app_color?colour:"",progress:c.progress_app_color?colour:""}}
const APP_FIELDS=["device","status","source","title","series","year","runtime","genre","artist","album","rating","director","cast","channel","schedule","next_programme","poster","synopsis","progress","seek","elapsed","remaining","duration","percent","timing_status"];
function appKey(source){return Object.keys(APP_COLORS).find(k=>typeof source==="string"&&(source.toLowerCase()===k.toLowerCase()||source.toLowerCase()===k.toLowerCase()+" (test)"))||""}
function appVisibility(c,source){const override=c.app_visibility?.[appKey(source)];const v={...c.visible};for(const k of APP_FIELDS)if(typeof override?.[k]==="boolean")v[k]=override[k];return v}
function historyPath(v){return typeof v==="string"&&/^\/[a-zA-Z0-9_-]+(?:\/[a-zA-Z0-9_-]+)*\/?$/.test(v)?v:""}
const DEFAULT={"type":"custom:media-bridge-card","entity":"","artwork_entity":"","plex_show_artwork_entity":"","plex_season_artwork_entity":"","plex_artwork":"show","player":"","volume_entity":"","remote_entity":"","find_remote_entity":"","device_title":"","preset":"Modern","poster":"left","poster_width":100,"poster_height":0,"poster_ratio":"auto","poster_fit":"auto","poster_opacity":100,"poster_blur":0,"width":0,"min_height":0,"padding":14,"gap":10,"radius":16,"columns":6,"background":"","background_opacity":100,"accent":"#38bdf8","text_color":"","secondary_color":"","card_border":false,"border_color":"#52606d","border_width":1,"card_border_style":"solid","card_border_mode":"legacy","card_margin_top":0,"card_margin_bottom":0,"card_margin_side":0,"card_alignment":"center","source_app_color":false,"border_app_color":false,"progress_app_color":false,"app_colors":{},"app_visibility":{},"history_button":false,"history_path":"/viewmetry-history/history","history_position":"header","history_label":false,"editor_access":"cog","editor_dashboard":"","media_bridge_editor_id":"","synopsis":"dropdown","synopsis_expanded":false,"synopsis_lines":0,"remote_mode":"visible","volume_mode":"popup","volume_mute":true,"volume_percent":true,"volume_orientation":"horizontal","volume_timeout":0,"progress_height":6,"channel_logos":false,"smarttube_thumbnail_fallback":false,"button_style":"filled","button_size":36,"button_labels":false,"seek_seconds":30,"power_action":"off","confirm_power":true,"idle":"status","order":["header","media","synopsis","progress","controls"],"control_order":["previous","rewind","play","forward","next","volume","back","home","menu","dpad","power","find"],"visible":{"seek":false,"volume_popup":true,"device":true,"status":true,"source":true,"title":true,"series":true,"year":true,"runtime":true,"genre":false,"artist":true,"album":true,"rating":true,"director":false,"cast":false,"channel":true,"schedule":true,"next_programme":true,"synopsis":true,"poster":true,"progress":true,"elapsed":true,"remaining":true,"duration":false,"percent":false,"timing_status":true,"previous":true,"rewind":true,"play":true,"forward":true,"next":true,"volume":true,"back":false,"home":false,"menu":false,"dpad":false,"power":true,"find":true},"styles":{},"scripts":{}};
const ICONS={"previous":"skip-previous","rewind":"rewind","play":"play-pause","forward":"fast-forward","next":"skip-next","volume":"volume-high","back":"arrow-left","home":"home","menu":"menu","power":"power","find":"remote-tv","dpad":"gamepad"};
const LABELS={"device":"Device title","status":"Connection status","source":"App / source","title":"Media title","series":"Series / episode","year":"Release year","runtime":"Runtime","genre":"Genre","artist":"Artist","album":"Album","rating":"Rating","director":"Director","cast":"Cast","channel":"TV channel","schedule":"TV schedule","next_programme":"Next programme","synopsis":"Synopsis","poster":"Artwork","progress":"Progress bar","elapsed":"Elapsed time","remaining":"Remaining time","duration":"Total duration","percent":"Progress percentage","timing_status":"Timing quality","previous":"Previous","rewind":"Rewind","play":"Play / pause","forward":"Fast forward","next":"Next","volume":"Volume","back":"Back","home":"Home","menu":"Menu","dpad":"Directional pad","power":"Power","find":"Find remote"};
const CSS=":host{display:block;color:var(--primary-text-color);font-family:var(--paper-font-body1_-_font-family,inherit)}*{box-sizing:border-box}ha-card{overflow:visible;position:relative}.wrap{display:flex;flex-direction:column;min-width:0}.row{display:flex;align-items:center;gap:8px;min-width:0}.header{justify-content:space-between;flex-wrap:wrap;font-size:.85em}.status{font-size:.8em}.meta{flex:1;min-width:0;display:flex;flex-direction:column;gap:4px;overflow-wrap:anywhere}.muted{color:var(--mb-secondary,var(--secondary-text-color));font-size:.86em}.title{font-size:1.4em;font-weight:650;line-height:1.15}.poster{flex-shrink:0;max-width:48%;border-radius:10px;overflow:hidden;object-fit:cover;aspect-ratio:2/3}.poster.top{width:100%!important;max-width:100%;aspect-ratio:16/9}.poster.top.audio-art{width:min(100%,var(--mb-art-width,180px))!important;max-width:100%}.placeholder{background:linear-gradient(145deg,#20364b,#101a27);display:grid;place-items:center;color:#a6c8e3;min-height:65px}.bar{height:6px;background:var(--divider-color,#485564);border-radius:999px;overflow:hidden}.bar>div{height:100%;background:var(--mb-accent);border-radius:inherit}.times{display:flex;justify-content:space-between;flex-wrap:wrap;gap:5px;font-size:.79em}.buttons{display:flex;justify-content:center;align-items:center;gap:6px;flex-wrap:wrap;min-width:0}.buttons .control{max-width:100%;min-width:min(100%,var(--mb-button));overflow-wrap:anywhere}.header>.spacer{min-width:0}.header>.control{flex-shrink:0}.control{display:inline-flex;align-items:center;justify-content:center;gap:4px;cursor:pointer;border:0;color:inherit;background:var(--secondary-background-color,#293540);border-radius:9px;min-width:var(--mb-button);min-height:var(--mb-button);font:inherit;padding:5px}.control.outlined{border:1px solid var(--divider-color);background:transparent}.control.icons{background:transparent}.control:disabled{opacity:.35;cursor:default}.control:focus-visible,summary:focus-visible{outline:2px solid var(--mb-accent);outline-offset:2px}.control ha-icon{--mdc-icon-size:22px}.synopsis{white-space:pre-wrap;overflow-wrap:anywhere;font-size:.9em;line-height:1.45}.synopsis.clamped{display:-webkit-box;-webkit-box-orient:vertical;overflow:hidden}summary{cursor:pointer;font-weight:600}.popup{position:absolute;right:10px;bottom:58px;z-index:3;background:var(--card-background-color,#18232d);color:var(--primary-text-color);border:1px solid var(--divider-color);border-radius:12px;padding:12px;box-shadow:0 6px 24px #0005;width:min(220px,95%)}input[type=range]{width:100%;accent-color:var(--mb-accent)}.dpad{display:grid;grid-template-columns:repeat(3,auto);justify-content:center;gap:4px}.error{color:var(--error-color,#f66);font-size:.8em}.backdrop{position:absolute;inset:0;overflow:hidden;border-radius:inherit;pointer-events:none}.backdrop img{width:100%;height:100%;object-fit:cover}.wrap{position:relative}.spacer{flex:1}.hold-target{touch-action:pan-y;-webkit-touch-callout:none;user-select:none;-webkit-user-select:none;cursor:pointer}.hold-target:focus-visible{outline:2px solid var(--mb-accent);outline-offset:3px;border-radius:5px}.header:has(> .spacer:only-child){display:none}";
const EDITCSS=":host{display:block;color:var(--primary-text-color);font:inherit}*{box-sizing:border-box}.editor{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1fr);gap:16px;align-items:start}.settings{max-height:68vh;overflow:auto;min-width:0;padding-right:4px}.preview{position:sticky;top:0;min-width:0;max-height:68vh;overflow:auto}.group{border:1px solid var(--divider-color);border-radius:9px;margin:0 0 8px;padding:10px}.group>summary{font-weight:600;cursor:pointer}.field{display:flex;flex-direction:column;gap:5px;margin:10px 0;font-size:13px}.check{display:flex;align-items:center;gap:7px;margin:8px 0;font-size:13px}input,select,button{font:inherit;color:inherit;max-width:100%}input:not([type=checkbox]):not([type=color]),select{width:100%;padding:7px;background:var(--secondary-background-color);border:1px solid var(--divider-color);border-radius:5px}input[type=color]{width:40px;height:30px;padding:0;border:0}button{border:1px solid var(--divider-color);background:var(--secondary-background-color);padding:5px 8px;border-radius:6px;cursor:pointer}.row{display:flex;align-items:center;gap:6px;flex-wrap:wrap}.help{font-size:12px;color:var(--secondary-text-color)}.preview-label{font-size:13px;font-weight:600;margin-bottom:8px}.order{display:flex;align-items:center;justify-content:space-between;gap:5px;margin:5px 0;font-size:12px}.swatch{display:flex;align-items:center;gap:6px}.swatch input[type=text]{flex:1;min-width:0}.scrollhint{font-size:12px;color:var(--secondary-text-color);margin-bottom:8px}@media(max-width:560px){.editor{display:flex;flex-direction:column-reverse;gap:8px}.settings{width:100%;max-height:55vh}.preview{width:100%;max-height:30vh;position:sticky;top:0;background:var(--card-background-color);z-index:4}}";
function clamp(v,min,max,fallback=min){const n=Number(v);return Number.isFinite(n)?Math.max(min,Math.min(max,n)):fallback}

function str(v){return v===null||v===undefined||["unknown","unavailable","None","null",""].includes(String(v))?"":Array.isArray(v)?v.map(x=>typeof x==="object"?x.name||"":String(x)).filter(Boolean).join(", "):typeof v==="object"?"":String(v)}

function num(v){return v===null||v===undefined||v===""||!Number.isFinite(Number(v))?null:Number(v)}

function clock(v){if(v===null||v<0)return "";let s=Math.floor(v/1000),h=Math.floor(s/3600),m=Math.floor(s/60)%60;return (h?h+":"+String(m).padStart(2,"0"):m)+":"+String(s%60).padStart(2,"0")}

function hex(v){return typeof v==="string"&&/^#[0-9a-f]{6}$/i.test(v)?v:""}

function rgba(v,opacity){const c=hex(v);return c?c+Math.round(clamp(opacity,0,100,100)*2.55).toString(16).padStart(2,"0"):""}

// Designs are portable; deployment identity and device actions are local.
const LOCAL_CONFIG_KEYS=["type","entity","artwork_entity","plex_show_artwork_entity","plex_season_artwork_entity","player","volume_entity","remote_entity","find_remote_entity","device_title","scripts","media_bridge_editor_id","editor_dashboard","editor_access","history_path","channel_logos","smarttube_thumbnail_fallback"];
function exportDesign(c){
 const design={type:DEFAULT.type};
 for(const key of Object.keys(DEFAULT))if(!LOCAL_CONFIG_KEYS.includes(key)&&Object.hasOwn(c,key))design[key]=c[key];
 return design;
}
function importDesign(current,design){
 if(!design||typeof design!=="object"||Array.isArray(design)||design.type!==DEFAULT.type)throw Error("Not an AvoCARDo card design");
 const next={...current};
 for(const key of Object.keys(DEFAULT))if(!LOCAL_CONFIG_KEYS.includes(key)&&Object.hasOwn(design,key))next[key]=design[key];
 return config(next);
}
function resetDesign(current){
 const next={};
 for(const key of LOCAL_CONFIG_KEYS)if(Object.hasOwn(current,key))next[key]=current[key];
 return config(next);
}
function config(c={}){return {...DEFAULT,...c,app_colors:{...APP_COLORS,...c.app_colors},app_visibility:{...c.app_visibility},visible:{...DEFAULT.visible,...c.visible},styles:{...c.styles},scripts:{...c.scripts},order:[...new Set([...(Array.isArray(c.order)?c.order:ORDER),...ORDER])].filter(k=>ORDER.includes(k)),control_order:[...new Set([...(Array.isArray(c.control_order)?c.control_order:DEFAULT.control_order),...DEFAULT.control_order])].filter(k=>DEFAULT.control_order.includes(k))}}

// Display only. Never create a media item or infer ownership from device audio.
function plexActivityHint(e,a,now){
 const age=now-a.captured_at_ms;
 if(e?.state!=="idle"||a.app||a.session_count!==0||a.android_session_count!==0||
    a.android_plex_session_count!==0||a.plex_monitor_enabled!==true||
    a.plex_reader_status!=="episode_unavailable"||a.plex_audio_probe!=="anonymous_device_activity"||
    !Number.isFinite(a.plex_foreground_age_ms)||a.plex_foreground_age_ms<0||a.plex_foreground_age_ms>5000||
    !Number.isFinite(age)||age<0||age>15000)return "";
 if(a.plex_audio_media_count===1&&a.plex_audio_movie_count===1)return "Plex open · Movie audio detected · source unconfirmed";
 if(a.plex_audio_media_count===0&&a.plex_audio_movie_count===0)return "Plex open · No media audio detected";
 return "";
}
function mediaCategory(source,type){const t=str(type).toLowerCase();if(["film","episode","video","live_tv","music","podcast","audiobook"].includes(t))return t;const known={Spotify:"music",AntennaPod:"podcast","Smart AudioBook Player":"audiobook",Grayjay:"video",SmartTube:"video",YouTube:"video","YouTube (test)":"video"};return Object.hasOwn(known,source)?known[source]:""}
function audioCategory(type){return ["music","podcast","audiobook"].includes(type)}
function categoryLabel(type){const labels={film:"Film",episode:"TV episode",video:"Video",live_tv:"Live TV",music:"Music",podcast:"Podcast",audiobook:"Audiobook"};return Object.hasOwn(labels,type)?labels[type]:""}
function smartTubeThumbnail(a,c,session){
 if(c.smarttube_thumbnail_fallback!==true||!session||a.app!=="SmartTube"||a.video_id_status!=="identified"||typeof a.video_id!=="string"||!(/^[A-Za-z0-9_-]{11}$/).test(a.video_id))return "";
 return "https://i.ytimg.com/vi/"+a.video_id+"/mqdefault.jpg";
}
function plexPosterImage(h,c,a,kind){
 if(a["plex_"+kind+"_artwork_available"]!==true)return "";
 const key="plex_"+kind+"_artwork",device=h?.entities?.[c.entity]?.device_id;
 const explicit=c[key+"_entity"];
 const inferred=c.artwork_entity?.replace(/_artwork$/,"_"+key);
 const candidates=explicit?[explicit]:[inferred,...(device?Object.entries(h?.entities||{}).filter(([id,e])=>id.startsWith("image.")&&e.device_id===device&&e.platform==="mqtt"&&id.endsWith("_"+key)).map(([id])=>id):[])];
 for(const id of new Set(candidates.filter(Boolean))){
  if(id===c.artwork_entity||!id.startsWith("image."))continue;
  const registered=h?.entities?.[id];if(device&&registered?.device_id&&registered.device_id!==device)continue;
  const image=h?.states?.[id],pic=image?.attributes?.entity_picture;
  if(image&&image.state!=="unavailable"&&typeof pic==="string"&&pic.startsWith("/api/image_proxy/"))return pic;
 }
 return "";
}
// Last-played mode is a history display, not evidence of a new session.
function sameOrIdleSource(d,last){
 return !!last&&(!d.source||d.source===last.source)&&(!d.source||!d.title||d.title===last.title);
}
function mediaData(h,c,now=Date.now()){
 const e=h?.states?.[c.entity],a=e?.attributes||{},p=h?.states?.[c.player],pa=p?.attributes||{};
 const online=!!e&&e.state!=="unavailable"&&num(a.captured_at_ms)!==null&&now-num(a.captured_at_ms)<180000&&now-num(a.captured_at_ms)>-60000;
 const source=str(a.app),category=mediaCategory(source,a.content_type),playerApp=(str(pa.app_id)+" "+str(pa.app_name)).toLowerCase();
 const tvSource=source.toLowerCase()==="tivimate"||playerApp.includes("tivimate")||playerApp.includes("ar.tvplayer");
 const obs=Date.parse(a.tivimate_observed_at||"");
 const live=online&&a.tivimate_mode==="live_tv"&&tvSource&&!!str(a.tivimate_last_channel)&&Number.isFinite(obs)&&now-obs>=-60000&&now-obs<1800000&&(!source||source.toLowerCase()==="tivimate")&&(source.toLowerCase()==="tivimate"||a.tivimate_foreground_status==="tivimate_foreground"||["playing","paused","buffering"].includes(p?.state));
 const vod=online&&source.toLowerCase()==="tivimate"&&a.tivimate_mode==="vod"&&!!str(a.title)&&!!str(a.tivimate_vod_progress_status);
 const session=online&&!!source&&!!str(a.title)&&["playing","paused","buffering"].includes(str(a.state)||e.state);
 const active=live||vod||session;
 const timing=live?str(a.tivimate_programme_progress_status):vod?str(a.tivimate_vod_progress_status):"";
 let duration=num(a[live?"tivimate_programme_duration_ms":"duration_ms"]),position=num(a[live?"tivimate_programme_position_ms":"position_ms"]),remaining=num(a[live?"tivimate_programme_remaining_ms":"remaining_ms"]);
 if(!duration||duration<0)duration=null;
 if(position!==null&&(position<0||duration!==null&&position>duration))position=null;
 if(remaining!==null&&(remaining<0||duration!==null&&remaining>duration))remaining=null;
 if(duration!==null&&position!==null&&remaining===null)remaining=duration-position;
 if(live&&["observation_stale","estimated_end_reached","unavailable"].includes(timing)){position=null;remaining=null}
 const age=now-num(a.captured_at_ms),speed=num(a.speed);
 if(session&&!live&&!vod&&(str(a.state)||e.state)==="playing"&&position!==null&&speed!==null&&speed>0&&speed<=4&&age>=0&&age<=45000){position+=age*speed;if(duration!==null){position=Math.min(duration,position);remaining=duration-position;}else if(remaining!==null)remaining=Math.max(0,remaining-age*speed);}
 let pct=duration&&position!==null?position/duration*100:null;
 const series=str(a.series_name),season=num(a.season_number),episode=num(a.episode_number);
 const date=str(a.release_date),year=str(a.release_year)||(/^\d{4}/.test(date)?date.slice(0,4):"");
 const artwork=h?.states?.[c.artwork_entity];const pic=artwork?.attributes?.entity_picture;
 const artworkTransition=a.artwork_transition===true;
 // Only HA's own entity proxy; never fetch arbitrary media metadata URLs.
 let image=!artworkTransition&&(session||vod)&&!live&&a.artwork_available===true&&artwork?.state!=="unavailable"&&typeof pic==="string"&&pic.startsWith("/api/image_proxy/")?pic:"";
 let plexArtworkKind="";
 if(!artworkTransition&&session&&!live&&source==="Plex"&&category==="episode"){
  const order=c.plex_artwork==="episode"?[]:c.plex_artwork==="season"?["season","show"]:["show","season"];
  for(const kind of order){const poster=plexPosterImage(h,c,a,kind);if(poster){image=poster;plexArtworkKind=kind;break;}}
 }
 const externalThumbnail=!artworkTransition&&!image&&!live?smartTubeThumbnail(a,c,session):"";
 if(externalThumbnail)image=externalThumbnail;
 if(live&&c.channel_logos&&typeof a.tivimate_channel_logo_url==="string"){try{const u=new URL(a.tivimate_channel_logo_url);if(u.protocol==="https:"&&["i.imgur.com","upload.wikimedia.org"].includes(u.hostname)&&!u.username&&!u.password&&!u.search&&!u.hash&&!u.port)image=u.href}catch{}}
 return {plexHint:online&&!active?plexActivityHint(e,a,now):"",videoId:str(a.video_id),videoIdStatus:str(a.video_id_status),metadataSource:str(a.metadata_source),metadataLicense:str(a.metadata_license),metadataUrl:str(a.metadata_url),artworkSource:plexArtworkKind?"Plex server":externalThumbnail?"YouTube display thumbnail":str(a.artwork_source),plexArtworkKind,online,active,live,vod,source:live?"TiviMate":source,category:live?"live_tv":category,title:live?str(a.tivimate_programme_title)||str(a.tivimate_last_channel):str(a.episode_title)||str(a.film_title)||str(a.title),series:!live?[series,season!==null&&episode!==null?"S"+String(season).padStart(2,"0")+"E"+String(episode).padStart(2,"0"):""].filter(Boolean).join(" · "):"",year:live?"":year,runtime:clock(duration),genre:live?"":str(a.genre),artist:!live&&audioCategory(category)?str(a.artist):"",album:!live&&audioCategory(category)&&![str(a.title),str(a.artist)].some(v=>v.toLowerCase()===str(a.album).toLowerCase())?str(a.album):"",rating:live?"":str(a.rating),director:live?"":str(a.director),cast:live?"":str(a.cast),channel:live?str(a.tivimate_last_channel):"",schedule:live?[str(a.tivimate_programme_start_display)||str(a.tivimate_programme_start),str(a.tivimate_programme_end_display)||str(a.tivimate_programme_end)].filter(Boolean).join(" – "):"",next_programme:live?str(a.tivimate_next_programme):"",synopsis:live?str(a.tivimate_programme_description):str(a.synopsis)||str(a.description),duration,position,remaining,pct,timing_status:timing.includes("estimated")?"Estimated progress · playback not verified":timing.includes("last")||timing.includes("stale")?"Last observed · not live":timing.includes("observed")?"Observed timing · playback not verified":live?"Channel observed · playback not verified":"",image,playing:session&&(str(a.state)||e.state)==="playing",device:str(e?.attributes?.friendly_name).replace(/ state$/i,"")||"AvoCARDo",state:online?(active?"Active":"Idle"):"Offline"};
}

function demoData(source="Plex"){
 const category=source==="TiviMate"?"live_tv":mediaCategory(source,"")||"film";
 const samples={
  music:["Example track","Example artist","Example album",235000],
  podcast:["Example podcast episode","Example host","Example podcast",2820000],
  audiobook:["Example chapter","Example author","Example audiobook",3600000],
  video:["Example video","","",840000],
  live_tv:["Example programme","","",1800000],
  film:["Example film","","",6480000]
 };
 const [title,artist,album,duration]=samples[category]||["Example media","","",1200000];
 const position=Math.round(duration*.3915),film=category==="film",live=category==="live_tv";
 return {online:true,active:true,source,category,title,artist,album,live,series:"",year:film?"2026":"",runtime:clock(duration),genre:film?"Drama":"",rating:film?"7.8":"",director:film?"Example director":"",cast:film?"Example cast":"",channel:live?"Example channel":"",schedule:live?"16:00 – 16:30":"",next_programme:live?"Next example programme":"",synopsis:film||live?"Sample programme description for the card preview.":"",duration,position,remaining:duration-position,pct:position/duration*100,playing:true,device:"NVIDIA Shield",state:"Active",image:"",timing_status:""};
}

function el(tag,props={},...children){const n=document.createElement(tag);for(const [k,v] of Object.entries(props)){if(v===null||v===undefined)continue;if(k==="class")n.className=v;else if(k==="text")n.textContent=v;else if(k==="style")Object.assign(n.style,v);else if(k.startsWith("on")&&typeof v==="function")n.addEventListener(k.slice(2),v);else if(k in n&&!k.startsWith("aria-"))n[k]=v;else n.setAttribute(k,String(v))}for(const x of children.flat(Infinity)){if(x!==null&&x!==undefined)n.append(typeof x==="string"?document.createTextNode(x):x)}return n}

// Attribute recognised external data even if optional media-source labels are hidden.
// Never open arbitrary URLs from MQTT. Construct link targets from strict provider allowlists.
function providerCreditUrl(raw,host,pathRegex,fallback){
 try{const u=new URL(raw);if(u.protocol==="https:"&&u.hostname===host&&!u.username&&!u.password&&!u.port&&pathRegex.test(u.pathname))return u.origin+u.pathname}catch{}
 return fallback;
}
// Original TMDB approved Alt short (blue) SVG; see licensing-review.md for provenance.
const TMDB_ATTRIBUTION_SVG="<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" viewBox=\"0 0 273.42 35.52\"><defs><style>.cls-1{fill:url(#linear-gradient);}</style><linearGradient id=\"linear-gradient\" y1=\"17.76\" x2=\"273.42\" y2=\"17.76\" gradientUnits=\"userSpaceOnUse\"><stop offset=\"0\" stop-color=\"#90cea1\"/><stop offset=\"0.56\" stop-color=\"#3cbec9\"/><stop offset=\"1\" stop-color=\"#00b3e5\"/></linearGradient></defs><title>Asset 3</title><g id=\"Layer_2\" data-name=\"Layer 2\"><g id=\"Layer_1-2\" data-name=\"Layer 1\"><path class=\"cls-1\" d=\"M191.85,35.37h63.9A17.67,17.67,0,0,0,273.42,17.7h0A17.67,17.67,0,0,0,255.75,0h-63.9A17.67,17.67,0,0,0,174.18,17.7h0A17.67,17.67,0,0,0,191.85,35.37ZM10.1,35.42h7.8V6.92H28V0H0v6.9H10.1Zm28.1,0H46V8.25h.1L55.05,35.4h6L70.3,8.25h.1V35.4h7.8V0H66.45l-8.2,23.1h-.1L50,0H38.2ZM89.14.12h11.7a33.56,33.56,0,0,1,8.08,1,18.52,18.52,0,0,1,6.67,3.08,15.09,15.09,0,0,1,4.53,5.52,18.5,18.5,0,0,1,1.67,8.25,16.91,16.91,0,0,1-1.62,7.58,16.3,16.3,0,0,1-4.38,5.5,19.24,19.24,0,0,1-6.35,3.37,24.53,24.53,0,0,1-7.55,1.15H89.14Zm7.8,28.2h4a21.66,21.66,0,0,0,5-.55A10.58,10.58,0,0,0,110,26a8.73,8.73,0,0,0,2.68-3.35,11.9,11.9,0,0,0,1-5.08,9.87,9.87,0,0,0-1-4.52,9.17,9.17,0,0,0-2.63-3.18A11.61,11.61,0,0,0,106.22,8a17.06,17.06,0,0,0-4.68-.63h-4.6ZM133.09.12h13.2a32.87,32.87,0,0,1,4.63.33,12.66,12.66,0,0,1,4.17,1.3,7.94,7.94,0,0,1,3,2.72,8.34,8.34,0,0,1,1.15,4.65,7.48,7.48,0,0,1-1.67,5,9.13,9.13,0,0,1-4.43,2.82V17a10.28,10.28,0,0,1,3.18,1,8.51,8.51,0,0,1,2.45,1.85,7.79,7.79,0,0,1,1.57,2.62,9.16,9.16,0,0,1,.55,3.2,8.52,8.52,0,0,1-1.2,4.68,9.32,9.32,0,0,1-3.1,3A13.38,13.38,0,0,1,152.32,35a22.5,22.5,0,0,1-4.73.5h-14.5Zm7.8,14.15h5.65a7.65,7.65,0,0,0,1.78-.2,4.78,4.78,0,0,0,1.57-.65,3.43,3.43,0,0,0,1.13-1.2,3.63,3.63,0,0,0,.42-1.8A3.3,3.3,0,0,0,151,8.6a3.42,3.42,0,0,0-1.23-1.13A6.07,6.07,0,0,0,148,6.9a9.9,9.9,0,0,0-1.85-.18h-5.3Zm0,14.65h7a8.27,8.27,0,0,0,1.83-.2,4.67,4.67,0,0,0,1.67-.7,3.93,3.93,0,0,0,1.23-1.3,3.8,3.8,0,0,0,.47-1.95,3.16,3.16,0,0,0-.62-2,4,4,0,0,0-1.58-1.18,8.23,8.23,0,0,0-2-.55,15.12,15.12,0,0,0-2.05-.15h-5.9Z\"/></g></g></svg>";
// Private preview remains gated until the official, unmodified brand asset has
// been verified and browser/provider checks are complete. Never use a remote logo.
// Google-hosted current wordmark candidate, unmodified. Google/YouTube trademark,
// not part of the project's Apache licence. See licensing-review.md for provenance.
// The feature remains closed until the brand-use and real-browser checks are signed off.
const YOUTUBE_PREVIEW_SVG = "<!--LINT.IfChange-->\n<svg xmlns=\"http://www.w3.org/2000/svg\" id=\"yt-ringo2-svg\" width=\"93\" height=\"20\" viewBox=\"0 0 93 20\">\n  <g>\n    <path d=\"M14.4848 20C14.4848 20 23.5695 20 25.8229 19.4C27.0917 19.06 28.0459 18.08 28.3808 16.87C29 14.65 29 9.98 29 9.98C29 9.98 29 5.34 28.3808 3.14C28.0459 1.9 27.0917 0.94 25.8229 0.61C23.5695 0 14.4848 0 14.4848 0C14.4848 0 5.42037 0 3.17711 0.61C1.9286 0.94 0.954148 1.9 0.59888 3.14C0 5.34 0 9.98 0 9.98C0 9.98 0 14.65 0.59888 16.87C0.954148 18.08 1.9286 19.06 3.17711 19.4C5.42037 20 14.4848 20 14.4848 20Z\" fill=\"#FF0033\"/>\n    <path d=\"M19 10L11.5 5.75V14.25L19 10Z\" fill=\"white\"/>\n  </g>\n  <g id=\"youtube-paths\">\n    <path d=\"M37.1384 18.8999V13.4399L40.6084 2.09994H38.0184L36.6984 7.24994C36.3984 8.42994 36.1284 9.65994 35.9284 10.7999H35.7684C35.6584 9.79994 35.3384 8.48994 35.0184 7.22994L33.7384 2.09994H31.1484L34.5684 13.4399V18.8999H37.1384Z\"/>\n    <path d=\"M44.1003 6.29994C41.0703 6.29994 40.0303 8.04994 40.0303 11.8199V13.6099C40.0303 16.9899 40.6803 19.1099 44.0403 19.1099C47.3503 19.1099 48.0603 17.0899 48.0603 13.6099V11.8199C48.0603 8.44994 47.3803 6.29994 44.1003 6.29994ZM45.3903 14.7199C45.3903 16.3599 45.1003 17.3899 44.0503 17.3899C43.0203 17.3899 42.7303 16.3499 42.7303 14.7199V10.6799C42.7303 9.27994 42.9303 8.02994 44.0503 8.02994C45.2303 8.02994 45.3903 9.34994 45.3903 10.6799V14.7199Z\"/>\n    <path d=\"M52.2713 19.0899C53.7313 19.0899 54.6413 18.4799 55.3913 17.3799H55.5013L55.6113 18.8999H57.6012V6.53994H54.9613V16.4699C54.6812 16.9599 54.0312 17.3199 53.4212 17.3199C52.6512 17.3199 52.4113 16.7099 52.4113 15.6899V6.53994H49.7812V15.8099C49.7812 17.8199 50.3613 19.0899 52.2713 19.0899Z\"/>\n    <path d=\"M62.8261 18.8999V4.14994H65.8661V2.09994H57.1761V4.14994H60.2161V18.8999H62.8261Z\"/>\n    <path d=\"M67.8728 19.0899C69.3328 19.0899 70.2428 18.4799 70.9928 17.3799H71.1028L71.2128 18.8999H73.2028V6.53994H70.5628V16.4699C70.2828 16.9599 69.6328 17.3199 69.0228 17.3199C68.2528 17.3199 68.0128 16.7099 68.0128 15.6899V6.53994H65.3828V15.8099C65.3828 17.8199 65.9628 19.0899 67.8728 19.0899Z\"/>\n    <path d=\"M80.6744 6.26994C79.3944 6.26994 78.4744 6.82994 77.8644 7.73994H77.7344C77.8144 6.53994 77.8744 5.51994 77.8744 4.70994V1.43994H75.3244L75.3144 12.1799L75.3244 18.8999H77.5444L77.7344 17.6999H77.8044C78.3944 18.5099 79.3044 19.0199 80.5144 19.0199C82.5244 19.0199 83.3844 17.2899 83.3844 13.6099V11.6999C83.3844 8.25994 82.9944 6.26994 80.6744 6.26994ZM80.7644 13.6099C80.7644 15.9099 80.4244 17.2799 79.3544 17.2799C78.8544 17.2799 78.1644 17.0399 77.8544 16.5899V9.23994C78.1244 8.53994 78.7244 8.02994 79.3944 8.02994C80.4744 8.02994 80.7644 9.33994 80.7644 11.7299V13.6099Z\"/>\n    <path d=\"M92.6517 11.4999C92.6517 8.51994 92.3517 6.30994 88.9217 6.30994C85.6917 6.30994 84.9717 8.45994 84.9717 11.6199V13.7899C84.9717 16.8699 85.6317 19.1099 88.8417 19.1099C91.3817 19.1099 92.6917 17.8399 92.5417 15.3799L90.2917 15.2599C90.2617 16.7799 89.9117 17.3999 88.9017 17.3999C87.6317 17.3999 87.5717 16.1899 87.5717 14.3899V13.5499H92.6517V11.4999ZM88.8617 7.96994C90.0817 7.96994 90.1717 9.11994 90.1717 11.0699V12.0799H87.5717V11.0699C87.5717 9.13994 87.6517 7.96994 88.8617 7.96994Z\"/>\n  </g>\n</svg>\n<!--LINT.ThenChange(//depot/google3/java/com/google/video/youtube/web/frontend/actions/mainapp/desktop_masthead.soy)-->";
const YOUTUBE_PREVIEW_BRAND = "data:image/svg+xml;charset=utf-8,"+encodeURIComponent(YOUTUBE_PREVIEW_SVG);
const YOUTUBE_PREVIEW_ENABLED = false;
const YOUTUBE_PREVIEW_TTL_MS = 5 * 60 * 1000;
function previewIsCurrent(p,d,now=Date.now(),mono=performance.now()){
 return !!p&&Number.isFinite(p.deadline)&&Number.isFinite(p.monotonicDeadline)&&now<p.deadline&&mono<p.monotonicDeadline&&localYoutubeId(d)===p.id&&!p.controller?.signal.aborted;
}
function localYoutubeId(d){
 return d?.online&&d?.active&&["youtube","youtube (test)"].includes(str(d.source).toLowerCase())&&d.metadataSource==="Android media session"&&d.videoIdStatus==="identified"&&/^[A-Za-z0-9_-]{11}$/.test(d.videoId)?d.videoId:"";
}
function youtubeThumbnailUrl(raw,id){
 try{const u=new URL(raw);if(u.protocol==="https:"&&u.hostname==="i.ytimg.com"&&!u.username&&!u.password&&!u.port&&!u.search&&!u.hash&&u.pathname.split("/")[2]===id&&/^\/(vi|vi_webp)\/[A-Za-z0-9_-]{11}\/[A-Za-z0-9_-]+\.(jpg|webp|png)$/.test(u.pathname))return u.href}catch{}
 return "";
}
async function boundedResponse(response,limit){
 if(!response.ok||!response.body?.getReader)throw new Error("Unavailable response");
 const declared=Number(response.headers.get("content-length")||0);if(declared>limit)throw new Error("Oversize response");
 const reader=response.body.getReader(),chunks=[];let size=0;
 try{for(;;){const {done,value}=await reader.read();if(done)break;size+=value.length;if(size>limit)throw new Error("Oversize response");chunks.push(value)}}catch(e){try{await reader.cancel()}catch{}throw e}finally{reader.releaseLock()}
 const bytes=new Uint8Array(size);let offset=0;for(const c of chunks){bytes.set(c,offset);offset+=c.length}return bytes;
}
async function fetchYoutubePreview(id,key,signal,request=fetch){
 if(!/^[A-Za-z0-9_-]{11}$/.test(id)||!/^AIza[A-Za-z0-9_-]{35}$/.test(key)||signal?.aborted)throw new Error("Invalid preview request");
 const options={method:"GET",cache:"no-store",credentials:"omit",redirect:"error",referrerPolicy:"no-referrer",signal};
 // Only exact, locally reported IDs. No search, no OAuth, no statistics.
 const query=new URLSearchParams({part:"snippet",id,fields:"items(id,snippet(title,channelTitle,description,publishedAt,thumbnails))"});
 const response=await request("https://www.googleapis.com/youtube/v3/videos?"+query,{...options,headers:{"X-Goog-Api-Key":key}});
 const raw=JSON.parse(new TextDecoder().decode(await boundedResponse(response,128*1024)));
 const item=Array.isArray(raw.items)&&raw.items.length===1&&raw.items[0]?.id===id?raw.items[0]:null;
 if(!item?.snippet||signal?.aborted)throw new Error("Video unavailable");
 const sn=item.snippet;
 const data={title:typeof sn.title==="string"?sn.title:"",channel:typeof sn.channelTitle==="string"?sn.channelTitle:"",description:typeof sn.description==="string"?sn.description:"",published:typeof sn.publishedAt==="string"?sn.publishedAt:"",image:null};
 // Only a thumbnail URL returned for this exact video, never a guessed URL.
 const url=youtubeThumbnailUrl(sn.thumbnails?.high?.url||sn.thumbnails?.medium?.url||sn.thumbnails?.default?.url,id);
 if(url&&!signal?.aborted)try{
   const image=await request(url,options);const type=(image.headers.get("content-type")||"").split(";")[0];
   if(["image/jpeg","image/png","image/webp"].includes(type))data.image=new Blob([await boundedResponse(image,1024*1024)],{type});
 }catch{}
 if(signal?.aborted)throw new Error("Preview cancelled");
 return data;
}
function providerCredits(d){
 const found=new Set();
 const sources=[d.metadataSource,d.artworkSource].map(x=>str(x).toLowerCase());
 const nodes=[];
 const credit=(id,text,url)=>{if(found.has(id))return;found.add(id);nodes.push(el("a",{text,href:url,target:"_blank",rel:"noopener noreferrer",referrerPolicy:"no-referrer",style:{color:"var(--primary-text-color)",textDecoration:"underline"}}));};
 const target=(host,pathRegex,fallback)=>providerCreditUrl(d.metadataUrl,host,pathRegex,fallback);
 if(sources.some(x=>x.includes("tmdb"))){
  nodes.push(el("a",{href:"https://www.themoviedb.org/",target:"_blank",rel:"noopener noreferrer",referrerPolicy:"no-referrer",style:{display:"inline-flex",alignItems:"center"}},el("img",{src:"data:image/svg+xml;charset=utf-8,"+encodeURIComponent(TMDB_ATTRIBUTION_SVG),alt:"TMDB",style:{width:"96px",height:"auto",maxWidth:"100%",objectFit:"contain"}})));
  credit("tmdb","This product uses the TMDB API but is not endorsed or certified by TMDB.",target("www.themoviedb.org",/^\/(movie|tv)\/[0-9]+(?:[-/][A-Za-z0-9-]+)*\/?$/,"https://www.themoviedb.org/"));
 }
 if(sources.some(x=>x.includes("tvmaze"))){
  const dataFromMaze=str(d.metadataSource).toLowerCase().includes("tvmaze");
  credit("tvmaze",dataFromMaze?"Data: TVmaze":"Artwork: TVmaze",target("www.tvmaze.com",/^\/(shows|episodes)\/[0-9]+(?:[-/][A-Za-z0-9-]+)*\/?$/,"https://www.tvmaze.com/"));
  if(dataFromMaze)credit("tvmaze-license","CC BY-SA 4.0 (data)","https://creativecommons.org/licenses/by-sa/4.0/");
 }
 if(d.metadataSource==="YouTube Data API")credit("youtube","Title: YouTube Data API",localYoutubeId(d)?"https://www.youtube.com/watch?v="+localYoutubeId(d):"https://www.youtube.com/");
 else if(d.artworkSource==="YouTube display thumbnail")credit("youtube","Thumbnail: YouTube",localYoutubeId(d)?"https://www.youtube.com/watch?v="+localYoutubeId(d):"https://www.youtube.com/");
 else if(sources.some(x=>x.includes("youtube")))credit("youtube","Content / metadata: YouTube (legacy external data)","https://www.youtube.com/");
 else if(["smarttube","youtube","youtube (test)"].includes(str(d.source).toLowerCase()))credit("youtube","YouTube content · local Android media session",localYoutubeId(d)?"https://www.youtube.com/watch?v="+localYoutubeId(d):"https://www.youtube.com/");
 return nodes.length?el("div",{style:{display:"flex",flexWrap:"wrap",gap:"4px 12px",fontSize:"11px",lineHeight:"1.4",paddingTop:"2px"}},nodes):null;
}

function icon(name){return el("ha-icon",{icon:"mdi:"+name})}

function styleItem(n,c,k){
 const s=c.styles[k]||{},t=n.style;
 if(hex(s.color))t.color=s.color;
 if(hex(s.background))t.background=s.background;
 if(Number(s.font_size)>0)t.fontSize=clamp(s.font_size,8,80)+"px";
 if(["300","400","500","600","700","800"].includes(String(s.font_weight)))t.fontWeight=String(s.font_weight);
 if(Number(s.line_height)>0)t.lineHeight=String(clamp(s.line_height,0.8,2.5));
 if(Number(s.width)>0){t.width=clamp(s.width,1,100)+"%";t.maxWidth="100%";if(k==="poster")t.setProperty("width",clamp(s.width,1,100)+"%","important")}
 if(Number(s.height)>0){t.minHeight=clamp(s.height,4,400)+"px";if(k==="poster"||k==="progress")t.height=clamp(s.height,4,400)+"px"}
 if(s.padding!=null)t.padding=clamp(s.padding,0,48)+"px";
 if(s.padding_x!=null)t.paddingInline=clamp(s.padding_x,0,48)+"px";
 if(s.padding_y!=null)t.paddingBlock=clamp(s.padding_y,0,48)+"px";
 if(s.margin_top!=null)t.marginTop=clamp(s.margin_top,0,48)+"px";
 if(s.margin_bottom!=null)t.marginBottom=clamp(s.margin_bottom,0,48)+"px";
 if(s.radius!=null)t.borderRadius=clamp(s.radius,0,60)+"px";
 if(["left","center","right","justify"].includes(s.align))t.textAlign=s.align;
 if(["start","center","end","stretch"].includes(s.position)){
  t.alignSelf=s.position;
  if(s.position==="center"){t.marginInlineStart="auto";t.marginInlineEnd="auto"}
  if(s.position==="end")t.marginInlineStart="auto";
  if(s.position==="start")t.marginInlineEnd="auto";
 }
 if(["flex-start","center","flex-end","space-between","space-around","space-evenly"].includes(s.justify))t.justifyContent=s.justify;
 if(["flex-start","center","flex-end","stretch","baseline"].includes(s.cross_align))t.alignItems=s.cross_align;
 if(s.gap!=null)t.gap=clamp(s.gap,0,40)+"px";
 if(s.opacity!=null)t.opacity=String(clamp(s.opacity,0,100)/100);
 if(s.border)t.border=clamp(s.border_width??1,1,12)+"px "+(["solid","dashed","dotted","double"].includes(s.border_style)?s.border_style:"solid")+" "+(hex(s.border_color)||hex(c.border_color)||"#52606d");
 if(Number(s.icon_size)>0)for(const ico of n.querySelectorAll?.("ha-icon")||[]){ico.style.setProperty("--mdc-icon-size",clamp(s.icon_size,8,64)+"px");ico.style.width=clamp(s.icon_size,8,64)+"px";ico.style.height=clamp(s.icon_size,8,64)+"px"}
 if(n.tagName==="BUTTON"&&Number(s.height)>0)t.minHeight=clamp(s.height,24,120)+"px";
 if(n.tagName==="INPUT"&&n.type==="range"&&hex(s.color))t.accentColor=s.color;
 return n
}
function cardFrame(c,appColours){
 const mode=["legacy","theme","none","fixed","app"].includes(c.card_border_mode)?c.card_border_mode:"legacy";
 const fixed=hex(c.border_color)||"#52606d",style=["solid","dashed","dotted","double"].includes(c.card_border_style)?c.card_border_style:"solid";
 const line=colour=>clamp(c.border_width,1,12)+"px "+style+" "+colour;
 if(mode==="none")return "none";
 if(mode==="theme")return undefined;
 if(mode==="fixed")return line(fixed);
 if(mode==="app")return line(appColours.border||fixed);
 return c.card_border||appColours.border?line(appColours.border||fixed):undefined
}
function posterRatio(c,d){
 const ratios={portrait:"2/3",landscape:"16/9",square:"1/1",classic:"4/3"};
 if(c.poster_ratio!=="auto"&&ratios[c.poster_ratio])return ratios[c.poster_ratio];
 if(d.live||audioCategory(mediaCategory(d.source,d.category)))return "1/1";
 if(d.plexArtworkKind)return "2/3";
 if(mediaCategory(d.source,d.category)==="video"||c.poster==="top")return "16/9";
 return "2/3";
}
function posterFit(c,d){return ["cover","contain","fill"].includes(c.poster_fit)?c.poster_fit:(d.plexArtworkKind||d.live||audioCategory(mediaCategory(d.source,d.category))||mediaCategory(d.source,d.category)==="video"?"contain":"cover")}
function cardSpacing(c){return {top:clamp(c.card_margin_top,0,48),bottom:clamp(c.card_margin_bottom,0,64),side:clamp(c.card_margin_side,0,48)}}

class MediaBridgeCard extends HTMLElement {
 constructor(){super();this.attachShadow({mode:"open"});this._syn=null;this._remote=null;this._volumeOpen=false;this._demoVolume=65;this._demoMute=false}
 static getConfigElement(){return document.createElement("media-bridge-card-editor")}
 static getStubConfig(hass){const match=Object.entries(hass?.states||{}).find(([id,e])=>id.startsWith("sensor.")&&Object.hasOwn(e.attributes||{},"captured_at_ms")&&Object.hasOwn(e.attributes||{},"app"));return {type:"custom:media-bridge-card",entity:match?.[0]||""}}
 setConfig(c){this._recoveredTitle=null;this._titleRequest=null;this._clearYoutubePreview();this._c=config(c);this._signature="";this.render()}
 set hass(h){this._h=h;this._refreshLive()}
 _liveSignature(now=Date.now()){
  const c=this._c,player=this._target(c.player),volume=this._target(c.volume_entity||c.player);
  const capabilities=["previous","next","rewind","forward","seek","volume","mute","volume_up","volume_down","play","power","back","home","menu","up","down","left","right","ok","find"].map(key=>this._cap(key));
  const d=mediaData(this._h,c,now),sample=mediaData(this._h,c,num(this._h?.states?.[c.entity]?.attributes?.captured_at_ms)??now);return JSON.stringify([{...this._displayRecoveredTitle(d),position:sample.position,remaining:sample.remaining,pct:sample.pct},player?.state,volume?.attributes?.volume_level,volume?.attributes?.is_volume_muted,this._canEdit(),capabilities]);
 }
 _refreshLive(){
  if(!this._c||this._preview)return;
  if(this._ytPreview&&!previewIsCurrent(this._ytPreview,mediaData(this._h,this._c)))this._clearYoutubePreview();
  if(this._dragging||this._hold)return;
  this._syncRecoveredTitle();
  const signature=this._liveSignature();if(signature===this._signature)return;
  this.render();this._signature=signature;
 }
 _titleCandidate(){
  if(!this._c||!this.isConnected||this._preview||this._editor||!this._h?.user?.is_admin||!this._h?.callWS)return "";
  const d=mediaData(this._h,this._c);return d.active&&d.source==="SmartTube"&&d.videoIdStatus==="identified"&&/^[A-Za-z0-9_-]{11}$/.test(d.videoId)&&/^(ok|unknown|unavailable|none|\.\.\.)$/i.test(d.title.trim())?this._c.entity+"|"+d.videoId:"";
 }
 _syncRecoveredTitle(){
  const candidate=this._titleCandidate(),now=Date.now();
  if(this._recoveredTitle?.candidate!==candidate)this._recoveredTitle=null;
  if(!candidate){this._titleRequest=null;return;}
  if(this._recoveredTitle?.expires>now||this._titleRequest?.candidate===candidate)return;
  const token={candidate};this._titleRequest=token;
  this._h.callWS({type:"avocardo_history/live_video_title",entity_id:this._c.entity}).then(result=>{
   if(this._titleRequest!==token||this._titleCandidate()!==candidate)return;
   const title=typeof result?.title==="string"&&result.title.length<=300&&result.video_id===candidate.split("|")[1]&&result.source==="YouTube Data API"?result.title:"";
   this._recoveredTitle={candidate,title,expires:Date.now()+Math.min(60000,Math.max(1000,(Number(result?.ttl_seconds)||30)*1000))};
   if(!this._dragging&&!this._hold){this._signature="";this.render();}
  }).catch(()=>{if(this._titleRequest===token)this._recoveredTitle={candidate,title:"",expires:Date.now()+60000};}).finally(()=>{if(this._titleRequest===token)this._titleRequest=null;});
 }
 _displayRecoveredTitle(d){
  const r=this._recoveredTitle;
  if(r?.title&&r.expires>Date.now()&&r.candidate===this._titleCandidate())return {...d,title:r.title,metadataSource:"YouTube Data API",metadataUrl:"https://www.youtube.com/watch?v="+d.videoId};
  return d;
 }
 _tickPlaybackClock(){
  if(!this._c||this._preview||this._editor||this._dragging||this._hold||!this.isConnected||document.hidden)return;
  const d=mediaData(this._h,this._c);if(!d.active||!d.playing||d.live||d.vod)return;
  for(const n of this.shadowRoot.querySelectorAll("[data-playback-clock]")){const k=n.dataset.playbackClock;const value=k==="elapsed"?clock(d.position):k==="remaining"?(d.remaining===null?"":"−"+clock(d.remaining)):(d.pct===null?"":Math.round(d.pct)+"%");if(n.textContent!==value)n.textContent=value;}
  const bar=this.shadowRoot.querySelector(".bar[role=progressbar]");if(bar&&d.pct!==null){bar.setAttribute("aria-valuenow",Math.round(d.pct));bar.firstElementChild.style.width=clamp(d.pct,0,100)+"%";}
  const seek=this.shadowRoot.querySelector("input[aria-label=\"Seek playback\"]");if(seek&&d.position!==null&&this.shadowRoot.activeElement!==seek)seek.value=Math.floor(d.position/1000);
 }
 getCardSize(){return 5}
 getGridOptions(){return {columns:clamp(this._c?.columns,2,12,6),min_columns:2,rows:"auto",min_rows:2}}
 connectedCallback(){clearInterval(this._clockTimer);this._clockTimer=setInterval(()=>this._tickPlaybackClock(),1000);clearInterval(this._ageTimer);this._refreshLive();this._ageTimer=setInterval(()=>this._refreshLive(),30000)}
 disconnectedCallback(){this._recoveredTitle=null;this._titleRequest=null;clearInterval(this._clockTimer);this._clearYoutubePreview();this._cancelHold();clearInterval(this._ageTimer);clearTimeout(this._timer);clearTimeout(this._dragTimer)}
 set preview(v){this._preview=!!v;this._signature="";this.render()}
 _clearYoutubePreview(){
  const p=this._ytPreview;if(!p)return;this._ytPreview=null;
  clearTimeout(p.expiry);clearTimeout(p.networkTimeout);p.controller?.abort();
  if(p.objectUrl)URL.revokeObjectURL(p.objectUrl);
  if(p.keyInput)p.keyInput.value="";
  document.removeEventListener("visibilitychange",p.visibility);window.removeEventListener("pagehide",p.visibility);
  if(p.dialog.open)p.dialog.close();p.dialog.replaceChildren();p.dialog.remove();
  p.keyInput=null;p.objectUrl=null;p.controller=null;
 }
 _openYoutubePreview(id){
  if(!YOUTUBE_PREVIEW_ENABLED||!YOUTUBE_PREVIEW_BRAND||this._editor||this._preview||localYoutubeId(mediaData(this._h,this._c))!==id)return;
  this._clearYoutubePreview();
  const dialog=el("dialog",{style:{maxWidth:"min(520px, 90vw)",maxHeight:"85vh",overflow:"auto",background:"var(--card-background-color, #202020)",color:"var(--primary-text-color, white)",border:"1px solid var(--divider-color)",borderRadius:"12px",padding:"20px"}});
  const p={id,dialog,controller:null,objectUrl:null,deadline:Date.now()+YOUTUBE_PREVIEW_TTL_MS,monotonicDeadline:performance.now()+YOUTUBE_PREVIEW_TTL_MS};this._ytPreview=p;
  const close=()=>{if(this._ytPreview===p)this._clearYoutubePreview()};
  p.visibility=()=>close();
  document.addEventListener("visibilitychange",p.visibility);window.addEventListener("pagehide",p.visibility);
  p.expiry=setTimeout(close,YOUTUBE_PREVIEW_TTL_MS);
  dialog.addEventListener("cancel",event=>{event.preventDefault();close()});
  dialog.addEventListener("close",close);
  const link=(text,href)=>el("a",{text,href,target:"_blank",rel:"noopener noreferrer",referrerPolicy:"no-referrer"});
  const source=el("a",{href:"https://www.youtube.com/watch?v="+id,target:"_blank",rel:"noopener noreferrer",referrerPolicy:"no-referrer",style:{display:"inline-block",padding:"24px",background:"#fff"}},el("img",{src:YOUTUBE_PREVIEW_BRAND,alt:"YouTube",style:{height:"24px",width:"auto",display:"block"}}));
  const key=el("input",{type:"password",autocomplete:"off",spellcheck:false,placeholder:"Restricted YouTube Data API key","aria-label":"API key",style:{width:"100%"}});
  p.keyInput=key;
  const consent=el("input",{type:"checkbox"});
  const info=el("div",{text:"By choosing Load, you agree to the YouTube Terms and this preview privacy notice. Your current locally identified video ID and entered API key go directly to Google; an API-returned thumbnail may be fetched from YouTube's image host. No Google account login, HA service call, MQTT message, history metric or persistent app storage is used. The preview clears on close, media change, page hide or after five minutes. Browser/network infrastructure may keep independent logs. This does not delete anything held by YouTube. Use a restricted key intended for your browser origin.",style:{margin:"12px 0",fontSize:"13px"}});
  const result=el("div",{role:"status"});
  const load=el("button",{type:"button",text:"Load current video details",onclick:async()=>{
   if(this._ytPreview!==p||p.controller||!consent.checked)return;if(!previewIsCurrent(p,mediaData(this._h,this._c))){close();return}
   const credential=key.value.trim();key.value="";if(!/^AIza[A-Za-z0-9_-]{35}$/.test(credential)){result.textContent="Enter a restricted YouTube Data API key.";return}
   load.disabled=true;key.disabled=true;consent.disabled=true;result.textContent="Loading public video details…";
   p.controller=new AbortController();p.networkTimeout=setTimeout(()=>p.controller.abort(),12000);
   try{
    const data=await fetchYoutubePreview(id,credential,p.controller.signal);
    if(this._ytPreview!==p||!previewIsCurrent(p,mediaData(this._h,this._c))){close();return}
    if(data.image)p.objectUrl=URL.createObjectURL(data.image);
    result.replaceChildren(el("div",{text:data.title}),el("div",{text:data.channel}),el("div",{text:data.published}),p.objectUrl?el("img",{src:p.objectUrl,alt:"YouTube thumbnail",style:{width:"100%",height:"auto",objectFit:"contain"}}):el("div",{text:"Thumbnail unavailable"}),el("div",{text:data.description,style:{whiteSpace:"pre-wrap",overflowWrap:"anywhere"}}));
   }catch{if(this._ytPreview===p){if(!previewIsCurrent(p,mediaData(this._h,this._c)))close();else result.textContent="Preview unavailable. Check your restricted key and browser network access."}}
   finally{clearTimeout(p.networkTimeout)}
  }});
  dialog.append(el("h3",{text:"Optional YouTube preview"}),source,info,link("YouTube Terms","https://www.youtube.com/t/terms"),document.createTextNode(" · "),link("Google Privacy Policy","https://policies.google.com/privacy"),el("label",{style:{display:"block",margin:"12px 0"}},consent," I agree to the terms and preview privacy notice."),key,load,result,el("button",{type:"button",text:"Clear and close",onclick:close}));
  document.body.append(dialog);try{dialog.showModal()}catch{close()}
 }
 _serviceAvailable(domain,service){return !!this._h?.services?.[domain]?.[service]}
 _target(id){const e=this._h?.states?.[id];return e&&e.state!=="unavailable"?e:null}
 _findRemoteEntity(){
  const c=this._c,h=this._h,explicit=c.find_remote_entity;
  const valid=id=>typeof id==="string"&&id.startsWith("button.")&&!!this._target(id);
  if(explicit)return valid(explicit)?explicit:"";
  const registry=h?.entities||{},source=registry[c.entity],device=source?.device_id;
  const expected=c.entity?.startsWith("sensor.")&&c.entity.endsWith("_state")?"button."+c.entity.slice(7,-6)+"_find_remote":"";
  if(device){
   const candidates=Object.entries(registry).filter(([id,e])=>e.device_id===device&&(!e.platform||e.platform==="mqtt")&&id.endsWith("_find_remote")&&valid(id)).map(([id])=>id);
   if(candidates.length===1)return candidates[0];
   return "";
  }
  return expected&&valid(expected)?expected:"";
 }
 _cap(key){if(this._preview)return true;const c=this._c,script=c.scripts[key];if(script)return script.startsWith("script.")&&!!this._target(script)&&this._serviceAvailable("script","turn_on");if(key==="find")return !!this._findRemoteEntity()&&this._serviceAvailable("button","press");if(["back","home","menu","up","down","left","right","ok"].includes(key))return !!this._target(c.remote_entity)&&this._serviceAvailable("remote","send_command");const volume=["volume","mute","volume_up","volume_down"].includes(key),id=volume?(c.volume_entity||c.player):c.player,e=this._target(id),f=Number(e?.attributes?.supported_features||0);if(!e||!id.startsWith("media_player."))return false;const map={previous:[16,"media_previous_track"],next:[32,"media_next_track"],rewind:[2,"media_seek"],forward:[2,"media_seek"],seek:[2,"media_seek"],volume:[4,"volume_set"],mute:[8,"volume_mute"],volume_up:[1024,"volume_up"],volume_down:[1024,"volume_down"],play:[e.state==="playing"?1:16384,"media_play_pause"],power:c.power_action==="on"?[128,"turn_on"]:c.power_action==="toggle"?(e.state==="off"?[128,"turn_on"]:[256,"turn_off"]):[256,"turn_off"]};const pair=map[key];return !!pair&&!!(f&pair[0])&&this._serviceAvailable("media_player",pair[1])}
 async _command(key,value){
  if(this._preview){if(key==="volume")this._demoVolume=value;if(key==="play")this._demoPlaying=!(this._demoPlaying??true);if(key==="seek")this._demoPosition=value*1000;if(key==="mute")this._demoMute=!this._demoMute;this._message="Preview: "+key;this.render();return}
  if(!this._cap(key))return;
  const c=this._c,script=c.scripts[key],vol=["volume","mute","volume_up","volume_down"].includes(key);let domain="media_player",service,data={entity_id:vol?(c.volume_entity||c.player):c.player};
  if(key==="power"&&c.confirm_power&&!window.confirm("Send power command?"))return;
  if(script){domain="script";service="turn_on";data={entity_id:script}}
  else if(key==="find"){domain="button";service="press";data={entity_id:this._findRemoteEntity()};if(!data.entity_id)return;}
  else if(["back","home","menu","up","down","left","right","ok"].includes(key)){domain="remote";service="send_command";data={entity_id:c.remote_entity,command:{back:"BACK",home:"HOME",menu:"MENU",up:"DPAD_UP",down:"DPAD_DOWN",left:"DPAD_LEFT",right:"DPAD_RIGHT",ok:"DPAD_CENTER"}[key]}}
  else {const e=this._target(data.entity_id);const map={previous:"media_previous_track",next:"media_next_track",play:"media_play_pause",volume:"volume_set",mute:"volume_mute",volume_up:"volume_up",volume_down:"volume_down",seek:"media_seek",rewind:"media_seek",forward:"media_seek",power:c.power_action==="on"?"turn_on":c.power_action==="toggle"&&e?.state==="off"?"turn_on":"turn_off"};service=map[key];if(key==="volume")data.volume_level=clamp(value,0,100)/100;if(key==="mute")data.is_volume_muted=!e?.attributes?.is_volume_muted;if(["seek","rewind","forward"].includes(key)){let pos=num(e?.attributes?.media_position),dur=num(e?.attributes?.media_duration);if(key!=="seek"&&(pos===null||dur===null)){this._message="Seek position unavailable";this.render();return}data.seek_position=key==="seek"?clamp(value,0,dur??value):clamp(pos+(key==="forward"?1:-1)*clamp(c.seek_seconds,1,600,30),0,dur)}}
  if(!service)return;try{await this._h.callService(domain,service,data);this._message=""}catch(err){this._message="Command failed: "+String(err?.message||err).slice(0,160);this.render()}
 }
 _button(key,ico,label,action,disabled=false){const c=this._c;return styleItem(el("button",{type:"button",class:"control "+(c.button_style==="filled"?"":c.button_style),title:label,"aria-label":label,disabled,onclick:action},icon(ico),c.button_labels?el("span",{text:label}):null),c,key)}
 _volumeTimer(){clearTimeout(this._timer);if(this._c.volume_timeout>0)this._timer=setTimeout(()=>{this._volumeOpen=false;this.render()},clamp(this._c.volume_timeout,1,120)*1000)}
 _volumePanel(popup){const c=this._c,e=this._target(c.volume_entity||c.player),level=this._preview?this._demoVolume:(num(e?.attributes?.volume_level)===null?null:Math.round(e.attributes.volume_level*100)),muted=this._preview?this._demoMute:!!e?.attributes?.is_volume_muted;const n=el("div",{class:popup?"popup":"row",role:popup?"group":undefined,"aria-label":"Volume"});const label=styleItem(el("span",{text:c.volume_percent&&level!==null?(muted?"Muted":level+"%"):"Volume"}),c,"volume_label");const range=el("input",{type:"range",min:0,max:100,value:level??0,disabled:!this._cap("volume")||level===null,"aria-label":"Volume level",oninput:e=>{label.textContent=c.volume_percent?e.target.value+"%":"Volume";this._volumeTimer()},onpointerdown:()=>{this._dragging=true;clearTimeout(this._timer);clearTimeout(this._dragTimer);this._dragTimer=setTimeout(()=>{this._dragging=false},10000)},onchange:e=>{this._dragging=false;this._command("volume",Number(e.target.value));this._volumeTimer()},onpointercancel:()=>{this._dragging=false}});styleItem(range,c,"volume_slider");if(c.volume_orientation==="vertical"&&popup){range.style.writingMode="vertical-lr";range.style.direction="rtl";range.style.height="110px";range.style.width="auto"}if(popup)n.append(el("div",{class:"row"},label,el("span",{class:"spacer"}),this._button("volume","close","Close",()=>{this._volumeOpen=false;this.render()})),range);else n.append(range,label);if(c.volume_mute)n.append(this._button("mute",muted?"volume-off":"volume-high",muted?"Unmute":"Mute",()=>{this._command("mute");this._volumeTimer()},!this._cap("mute")));return styleItem(n,c,popup?"volume_popup":"volume")}
 _canEdit(){return !this._editor&&!this._preview&&!!this._c?.media_bridge_editor_id&&!!this._c?.editor_dashboard&&/^[a-zA-Z0-9_-]+$/.test(this._c.editor_dashboard)&&!!this._h?.user?.is_admin}
 _cancelHold(){if(this._hold){clearTimeout(this._hold.timer);this._hold=null}}
 _wireHold(root,targets){
  if(!this._canEdit()||!["hold-media","hold-card","both"].includes(this._c.editor_access))return;
  const all=this._c.editor_access==="hold-card",nodes=targets.filter(Boolean);
  const focusTargets=all||!nodes.length?[root]:nodes;
  for(const n of focusTargets){n.classList.add("hold-target");n.tabIndex=0;n.setAttribute("aria-label",(n.getAttribute("aria-label")||n.getAttribute("alt")||n.textContent?.trim().slice(0,90)||"AvoCARDo")+" — hold to edit");if(n.tagName==="IMG")n.draggable=false}
  const eligible=e=>{const t=e.target;if(!t?.closest||t.closest("button,input,summary,select,textarea,a,[role=button]"))return false;return all||!nodes.length||nodes.some(n=>n===t||n.contains(t))};
  root.addEventListener("pointerdown",e=>{
   if(e.button!==0||e.isPrimary===false||!eligible(e))return;this._cancelHold();
   const hold={id:e.pointerId,x:e.clientX,y:e.clientY,timer:0};this._hold=hold;
   hold.timer=setTimeout(()=>{if(this._hold!==hold||!this.isConnected)return;this._cancelHold();this._editHomeCard()},650);
  });
  root.addEventListener("pointermove",e=>{const h=this._hold;if(h&&h.id===e.pointerId&&Math.hypot(e.clientX-h.x,e.clientY-h.y)>10)this._cancelHold()});
  for(const type of ["pointerup","pointercancel","pointerleave","lostpointercapture"])root.addEventListener(type,e=>{if(this._hold?.id===e.pointerId)this._cancelHold()});
  root.addEventListener("contextmenu",e=>{if(eligible(e)){e.preventDefault();if(e.button===2){this._cancelHold();this._editHomeCard()}}});
  root.addEventListener("keydown",e=>{if(focusTargets.includes(e.target)&&["Enter"," "].includes(e.key)){e.preventDefault();this._editHomeCard()}});
 }
 async _editHomeCard(){
  if(this._editor||this._preview||!this._h?.user?.is_admin||!this._canEdit()||this._editOpening||document.getElementById("mb-home-editor-dialog"))return;
  this._editOpening=true;
  const h=this._h,dashboard=this._c.editor_dashboard,cardId=this._c.media_bridge_editor_id;
  const locate=cfg=>{const matches=[];function visit(node,parent,key){if(!node||typeof node!=="object")return;if(Array.isArray(node)){node.forEach((x,i)=>visit(x,node,i));return}if(node.type==="custom:media-bridge-card"&&node.media_bridge_editor_id===cardId)matches.push({parent,key,card:node});for(const k of ["views","sections","cards","card","elements"])if(node[k])visit(node[k],node,k)}visit(cfg,null,null);if(matches.length!==1||!matches[0].parent)throw Error("Card ID must identify exactly one card in this storage dashboard.");return matches[0]};
  try{
   const initial=await h.callWS({type:"lovelace/config",url_path:dashboard}),old=locate(initial).card,baseline=JSON.stringify(old);
   const dialog=el("dialog",{id:"mb-home-editor-dialog",style:{width:"min(980px,96vw)",maxWidth:"96vw",maxHeight:"90dvh",padding:"16px",border:"1px solid var(--divider-color,#52606d)",borderRadius:"16px",background:"var(--card-background-color,#15191e)",color:"var(--primary-text-color,#fff)",boxSizing:"border-box",overflow:"auto"}});
   const editor=document.createElement("media-bridge-card-editor");editor.setConfig(old);editor.hass=h;
   let draft=old,busy=false;
   editor.addEventListener("config-changed",e=>{draft=e.detail.config});
   const msg=el("div",{role:"status",style:{padding:"8px 0"}});
   const cancel=el("button",{type:"button",text:"Cancel",onclick:()=>{if(!busy)dialog.close()}});
   const save=el("button",{type:"button",text:"Save card",onclick:async()=>{
    if(busy)return;busy=true;save.disabled=true;cancel.disabled=true;msg.textContent="Saving…";
    try{
     const latest=await h.callWS({type:"lovelace/config",url_path:dashboard}),target=locate(latest);
     if(JSON.stringify(target.card)!==baseline)throw Error("The card changed elsewhere. Close this editor and reopen.");
     const changed={...target.card,...draft,type:"custom:media-bridge-card",media_bridge_editor_id:cardId,editor_dashboard:dashboard};
     target.parent[target.key]=changed;
     await h.callWS({type:"lovelace/config/save",url_path:dashboard,config:latest});
     const verified=locate(await h.callWS({type:"lovelace/config",url_path:dashboard})).card;
     if(JSON.stringify(verified)!==JSON.stringify(changed))throw Error("Save could not be verified; reload the dashboard before retrying.");
     dialog.close();this.setConfig(verified);
    }catch(e){msg.textContent=String(e?.message||e).slice(0,240);busy=false;save.disabled=false;cancel.disabled=false}
   }});
   const footer=el("div",{style:{display:"flex",gap:"10px",justifyContent:"flex-end",padding:"10px 0",position:"sticky",bottom:"0",background:"var(--card-background-color,#15191e)"}},cancel,save);
   dialog.append(el("h2",{text:"Edit AvoCARDo Player",style:{margin:"0 0 12px"}}),editor,msg,footer);
   dialog.addEventListener("cancel",e=>{if(busy)e.preventDefault()});
   dialog.addEventListener("close",()=>dialog.remove(),{once:true});document.body.append(dialog);
   try{dialog.showModal()}catch(e){dialog.remove();throw e}
  }catch(e){this._message="Cannot open editor: "+String(e?.message||e).slice(0,160);this.render()}
  finally{this._editOpening=false}
 }
 render(){
  if(!this.shadowRoot||!this._c||this._hold)return;if(this._ytPreview&&!previewIsCurrent(this._ytPreview,mediaData(this._h,this._c)))this._clearYoutubePreview();let c=this._c;let d=this._preview?demoData(this._demoSource||"Plex"):mediaData(this._h,c);if(!this._preview){if(this._lastEntity!==c.entity){this._lastEntity=c.entity;this._lastMedia=null}if(d.active)this._lastMedia={...d};else if(this._lastMedia&&!sameOrIdleSource(d,this._lastMedia))this._lastMedia=null;if(!d.active&&this._lastMedia?.artworkSource==="YouTube display thumbnail"){this._lastMedia={...this._lastMedia,image:"",artworkSource:""}}if(!d.active&&!d.plexHint&&d.online&&c.idle==="last"&&this._lastMedia){d={...this._lastMedia,active:true,playing:false,online:true,timing_status:"Last played · not live",state:"Idle",position:null,remaining:null,pct:null}}if(!d.online)this._lastMedia=null}if(this._preview){d.source=this._demoSource||d.source;d.playing=this._demoPlaying??true;if(this._demoPosition!=null){d.position=clamp(this._demoPosition,0,d.duration);d.remaining=d.duration-d.position;d.pct=d.position/d.duration*100}}if(!this._preview)d=this._displayRecoveredTitle(d);c={...c,visible:appVisibility(c,d.active||this._preview?d.source:"")};const display=d.active||this._preview,appColours=sourceColors(c,d);if(c.card_border_mode==="app"&&d.online&&d.active)appColours.border=appColor(d.source,c.app_colors);const borderColour=appColours.border||(hex(c.border_color)||"#52606d"),accentColour=appColours.progress||(hex(c.accent)||"#38bdf8");
  const root=el("ha-card",{style:{width:c.width>0?"min(100%,"+clamp(c.width,100,1800)+"px)":"100%",minHeight:clamp(c.min_height,0,1000)+"px",borderRadius:clamp(c.radius,0,60)+"px",background:rgba(c.background,c.background_opacity)||"var(--ha-card-background,var(--card-background-color))",border:cardFrame(c,appColours),color:hex(c.text_color)||"var(--primary-text-color)","--mb-accent":hex(c.accent)||"#38bdf8","--mb-secondary":hex(c.secondary_color)||"var(--secondary-text-color)","--mb-button":clamp(c.button_size,24,80)+"px"}});
  // CSS custom properties need setProperty, not a style object assignment.
  root.style.setProperty("--mb-accent",accentColour);root.style.setProperty("--mb-secondary",hex(c.secondary_color)||"var(--secondary-text-color)");root.style.setProperty("--mb-button",clamp(c.button_size,24,80)+"px");
  const wrap=el("div",{class:"wrap",style:{padding:clamp(c.padding,0,48)+"px",gap:clamp(c.gap,0,40)+"px"}});
  if(!this._preview&&!display&&c.idle==="hidden"){this.style.display="none";this.style.padding="0";this.shadowRoot.replaceChildren();return}this.style.display="block";const spacing=cardSpacing(c);this.style.boxSizing="border-box";this.style.padding=spacing.top+"px "+spacing.side+"px "+spacing.bottom+"px";root.style.marginInlineStart=c.card_alignment==="left"?"0":"auto";root.style.marginInlineEnd=c.card_alignment==="right"?"0":"auto";
  const holdTargets=[];
  const item=(key,value,cls="muted")=>{if(!c.visible[key]||!str(value))return null;const n=styleItem(el("div",{class:cls,text:str(value)}),c,key);if(["elapsed","remaining","percent"].includes(key))n.dataset.playbackClock=key;if(key==="source"&&appColours.label)n.style.color=appColours.label;if(["source","title","series","device"].includes(key))holdTargets.push(n);return n};
  const editButton=(this._canEdit()&&["cog","both"].includes(c.editor_access))?el("button",{type:"button",class:"control icons",title:"Edit AvoCARDo card","aria-label":"Edit AvoCARDo card",onclick:()=>this._editHomeCard()},icon("cog-outline")):null;
  const path=historyPath(c.history_path);
  const historyButton=c.history_button&&path?styleItem(el("button",{type:"button",class:"control "+c.button_style,title:"View playback history","aria-label":"View playback history",onclick:()=>{if(this._editor||this._preview){this._message="Preview: History shortcut";this.render();return}history.pushState(null,"",path);window.dispatchEvent(new CustomEvent("location-changed",{detail:{replace:false}}))}},icon("chart-box-outline"),c.history_label?el("span",{text:"History"}):null),c,"history"):null;
  const headerHistory=c.history_position!=="footer"?historyButton:null;
  const deviceLabel=item("device",c.device_title||d.device,""),statusLabel=item("status",d.online?"● Connected":"● Offline","status");const header=deviceLabel||statusLabel||editButton||headerHistory?el("div",{class:"row header"},deviceLabel,el("span",{class:"spacer"}),statusLabel,headerHistory,editButton):null;
  const meta=styleItem(el("div",{class:"meta"},item("source",[d.source,categoryLabel(d.category)].filter(Boolean).join(" · ")),item("title",d.title,"title"),item("series",d.series),item("year",d.year),item("runtime",d.runtime),item("genre",d.genre),item("artist",d.artist),item("album",d.album),item("rating",d.rating?"★ "+d.rating:""),item("director",d.director?"Director: "+d.director:""),item("cast",d.cast?"Cast: "+d.cast:""),item("channel",d.channel),item("schedule",d.schedule),item("next_programme",d.next_programme?"Next: "+d.next_programme:"")),c,"metadata_group");
  let poster=null;if(c.visible.poster&&c.poster!=="hidden"&&(d.image||this._preview)){poster=d.image?el("img",{src:d.image,alt:"Media artwork",decoding:"async",referrerPolicy:"no-referrer",class:"poster"+(c.poster==="top"?" top":"")}):el("div",{class:"poster placeholder"+(c.poster==="top"?" top":""),"aria-label":"Example artwork"},icon("movie-open"));poster.style.width=clamp(c.poster_width,40,500)+"px";poster.style.setProperty("--mb-art-width",clamp(c.poster_width,40,500)+"px");if(c.poster_ratio==="auto"&&audioCategory(d.category))poster.classList.add("audio-art");poster.style.aspectRatio=posterRatio(c,d);poster.style.objectFit=posterFit(c,d);poster.style.height="auto";if(c.poster_height>0)poster.style.height=clamp(c.poster_height,40,700)+"px";poster.style.opacity=clamp(c.poster_opacity,0,100)/100;poster.style.filter="blur("+clamp(c.poster_blur,0,24)+"px)";styleItem(poster,c,"poster");if(c.poster!=="background")holdTargets.push(poster)}
  const media=styleItem(el("div",{class:"row",style:{flexDirection:c.poster==="top"?"column":"row"}},c.poster==="left"||c.poster==="top"?poster:null,meta,c.poster==="right"?poster:null),c,"media_group");if(header)styleItem(header,c,"header_group");
  if(c.poster==="background"&&d.image&&c.visible.poster&&!d.live)root.append(el("div",{class:"backdrop",style:{opacity:clamp(c.poster_opacity,0,100)/100}},el("img",{src:d.image,alt:"",referrerPolicy:"no-referrer",style:{filter:"blur("+clamp(c.poster_blur,0,24)+"px)"}})));
  let synopsis=null;if(c.visible.synopsis&&d.synopsis&&c.synopsis!=="hidden"){const body=styleItem(el("div",{class:"synopsis"+(c.synopsis_lines>0?" clamped":""),text:d.synopsis}),c,"synopsis");if(c.synopsis_lines>0)body.style.webkitLineClamp=clamp(c.synopsis_lines,1,30);if(c.synopsis==="dropdown"){synopsis=el("details",{open:this._syn??c.synopsis_expanded},styleItem(el("summary",{text:"Synopsis"}),c,"synopsis_heading"),body);synopsis.addEventListener("toggle",()=>{this._syn=synopsis.open})}else synopsis=body}
  const progress=el("div",{});if(c.visible.progress&&d.pct!==null&&d.pct!==undefined){const bar=styleItem(el("div",{class:"bar",role:"progressbar","aria-valuenow":Math.round(d.pct),"aria-valuemin":0,"aria-valuemax":100},el("div",{style:{width:clamp(d.pct,0,100)+"%"}})),c,"progress");bar.style.height=(Number(c.styles.progress?.height)>0?clamp(c.styles.progress.height,4,100):clamp(c.progress_height,2,24))+"px";if(hex(c.styles.progress?.color)&&!appColours.progress)bar.firstElementChild.style.background=c.styles.progress.color;progress.append(bar)}
  if(c.visible.seek&&d.duration>0&&d.position!==null&&!d.live){const seek=el("input",{type:"range",min:0,max:Math.floor(d.duration/1000),value:Math.floor(d.position/1000),"aria-label":"Seek playback",disabled:!this._cap("seek"),onpointerdown:()=>{this._dragging=true;clearTimeout(this._dragTimer);this._dragTimer=setTimeout(()=>{this._dragging=false},10000)},onpointercancel:()=>{this._dragging=false},onchange:e=>{this._dragging=false;this._command("seek",Number(e.target.value))}});progress.append(styleItem(seek,c,"seek"))}
  const times=styleItem(el("div",{class:"times"},item("elapsed",clock(d.position)),item("remaining",d.remaining!==null&&d.remaining!==undefined?"−"+clock(d.remaining):""),item("duration",clock(d.duration)),item("percent",d.pct!==null&&d.pct!==undefined?Math.round(d.pct)+"%":"")),c,"timings_group");if(times.childElementCount)progress.append(times);const timing=item("timing_status",d.timing_status);if(timing)progress.append(timing);
  const buttons=styleItem(el("div",{class:"buttons"}),c,"buttons_group"),controlBox=el("div",{style:{display:"flex",flexDirection:"column",gap:"8px"}});
  for(const key of c.control_order){if(!c.visible[key])continue;if(key==="dpad"){const pad=el("div",{class:"dpad"});for(const [k,i] of [["",""],["up","chevron-up"],["",""],["left","chevron-left"],["ok","checkbox-blank-circle-outline"],["right","chevron-right"],["",""],["down","chevron-down"],["",""]])pad.append(k?this._button(k,i,k,()=>this._command(k),!this._cap(k)):el("span"));controlBox.append(styleItem(pad,c,"dpad"));continue}if(key==="volume"){if(c.volume_mode==="hidden")continue;if(c.volume_mode==="popup"){const e=this._target(c.volume_entity||c.player),muted=this._preview?this._demoMute:!!e?.attributes?.is_volume_muted;buttons.append(this._button(key,muted?"volume-off":"volume-high","Volume",()=>{this._volumeOpen=!this._volumeOpen;this._volumeTimer();this.render()},!this._cap("volume")&&!this._cap("mute")))}else if(c.volume_mode==="slider")controlBox.append(this._volumePanel(false));else{for(const [k,i,l] of [["volume_down","volume-minus","Volume down"],["mute","volume-off","Mute"],["volume_up","volume-plus","Volume up"]])if(k!=="mute"||c.volume_mute)buttons.append(this._button(k,i,l,()=>this._command(k),!this._cap(k)))}continue}const player=this._target(c.player);const ico=key==="play"?((player?.state==="playing"||this._preview&&d.playing)?"pause":"play"):ICONS[key];buttons.append(this._button(key,ico,LABELS[key],()=>this._command(key),!this._cap(key)))}
  if(buttons.childElementCount)controlBox.prepend(buttons);let controls=controlBox;if(c.remote_mode==="hidden")controls=null;else if(c.remote_mode==="dropdown"){controls=el("details",{open:this._remote??false},styleItem(el("summary",{text:"Remote controls"}),c,"remote_heading"),controlBox);controls.addEventListener("toggle",()=>{this._remote=controls.open})}
  if(display){const sections={header,media,synopsis,progress,controls};for(const key of c.order){const n=sections[key];if(n&&n.childElementCount)wrap.append(n)}}else{if(header)wrap.append(header);const idleLabel=el("div",{class:"muted",text:!c.entity?"Select a AvoCARDo state sensor in the editor.":d.online?(d.plexHint||"Nothing playing"):"AvoCARDo offline or data stale"});holdTargets.push(idleLabel);wrap.append(idleLabel);if(controls)wrap.append(controls)}
  if(display&&!this._preview){const credits=providerCredits(d);if(credits)wrap.append(credits);const id=localYoutubeId(mediaData(this._h,this._c));if(YOUTUBE_PREVIEW_ENABLED&&YOUTUBE_PREVIEW_BRAND&&id&&!this._editor)wrap.append(el("button",{type:"button",class:"control",text:"View YouTube details",onclick:()=>this._openYoutubePreview(id)}))}
  if(historyButton&&c.history_position==="footer")wrap.append(el("div",{class:"row",style:{justifyContent:"flex-end"}},historyButton));
  if(this._volumeOpen&&c.volume_mode==="popup"&&c.visible.volume&&c.remote_mode!=="hidden")root.append(this._volumePanel(true));
  if(this._message)wrap.append(el("div",{class:"error",text:this._message}));root.append(wrap);this._wireHold(root,holdTargets.filter(n=>root.contains(n)));this.shadowRoot.replaceChildren(el("style",{text:CSS}),root)
 }
}

class MediaBridgeEditor extends HTMLElement {
 constructor(){super();this.attachShadow({mode:"open"});this._open=new Set(["Device and source"]);this._selected="title";this._previewMode="sample";this._previewWidth="auto";this._sampleApp="Plex";this._visibilityApp="Global"}
 setConfig(c){this._c=config(c);if(!this._built)this.build();else this.refresh()}
 set hass(h){this._h=h;if(!this._built&&this._c)this.build();if(this._card)this._card.hass=h;const sig=Object.keys(h?.states||{}).join("|");if(sig!==this._entitySignature){this._entitySignature=sig;if(this._built)this.build()}}
 _set(key,val,rebuild=false){this._c={...this._c,[key]:val};this.dispatchEvent(new CustomEvent("config-changed",{detail:{config:this._c},bubbles:true,composed:true}));if(rebuild)this.build();else this.refresh()}
 _patch(key,k,v){this._set(key,{...this._c[key],[k]:v})}
 _style(k,v){const id=this._selected;this._set("styles",{...this._c.styles,[id]:{...this._c.styles[id],[k]:v}})}
 refresh(){if(!this._card)return;this._card._demoSource=this._sampleApp;this._card._preview=this._previewMode==="sample";this._card._h=this._h;this._card.setConfig(this._c)}
 build(){
  if(!this._c)return;const previous=this.shadowRoot.querySelector(".settings"),old=previous?.scrollTop||0,c=this._c;
  // Native details toggle events are asynchronous. Snapshot the actual open state
  // before rebuilding so an immediately changed selector cannot close its group.
  if(previous)for(const group of previous.querySelectorAll(":scope > details.group")){const name=group.querySelector(":scope > summary")?.textContent;if(name){if(group.open)this._open.add(name);else this._open.delete(name)}}
  this._built=true;
  const groups=el("div",{class:"settings"}),preview=el("div",{class:"preview"});const add=(title,...items)=>{const n=el("details",{class:"group",open:this._open.has(title)},el("summary",{text:title}),...items);n.addEventListener("toggle",()=>{if(!n.isConnected)return;if(n.open)this._open.add(title);else this._open.delete(title)});groups.append(n)};
  const field=(label,node)=>el("label",{class:"field"},label,node);
  const check=(label,v,fn)=>el("label",{class:"check"},el("input",{type:"checkbox",checked:!!v,onchange:e=>fn(e.target.checked)}),label);
  const select=(label,value,options,fn)=>{const s=el("select",{onchange:e=>fn(e.target.value)});for(const o of options){const [v,l]=Array.isArray(o)?o:[o,o];s.append(el("option",{value:v,text:l,selected:v===value}))}s.value=value??"";return field(label,s)};
  const text=(label,value,fn)=>field(label,el("input",{type:"text",value:value||"",onchange:e=>fn(e.target.value)}));
  const slider=(label,value,min,max,fn,step=1)=>{const out=el("span",{text:label+" · "+value}),r=el("input",{type:"range",min,max,step,value,oninput:e=>{out.textContent=label+" · "+e.target.value;fn(Number(e.target.value))}});return el("label",{class:"field"},out,r)};
  const color=(label,value,fn)=>{const t=el("input",{type:"text",placeholder:"Theme / #RRGGBB",value:value||"",onchange:e=>{const v=e.target.value.trim();if(!v||hex(v)){p.value=hex(v)||"#000000";fn(v)}else e.target.value=value||""}});const p=el("input",{type:"color",value:hex(value)||"#000000",oninput:e=>{t.value=e.target.value;fn(e.target.value);sync(e.target.value)}});const hsl=v=>{const r=parseInt(v.slice(1,3),16)/255,g=parseInt(v.slice(3,5),16)/255,b=parseInt(v.slice(5,7),16)/255,max=Math.max(r,g,b),min=Math.min(r,g,b),d=max-min,l=(max+min)/2;let h=0;if(d)h=((max===r?(g-b)/d:max===g?(b-r)/d+2:(r-g)/d+4)*60+360)%360;return [Math.round(h),d?Math.round(d/(1-Math.abs(2*l-1))*100):0,Math.round(l*100)]};const fromHsl=(h,s,l)=>{s/=100;l/=100;const a=s*Math.min(l,1-l);const f=n=>{const k=(n+h/30)%12;return Math.round(255*(l-a*Math.max(-1,Math.min(k-3,9-k,1)))).toString(16).padStart(2,"0")};return "#"+f(0)+f(8)+f(4)};let vals=hsl(hex(value)||"#38bdf8");const ranges=[];const sync=v=>{vals=hsl(hex(v)||"#38bdf8");ranges.forEach((r,i)=>{r.value=vals[i];r.previousElementSibling.textContent=["Hue","Saturation","Lightness"][i]+" · "+vals[i]})};t.addEventListener("change",()=>{if(hex(t.value))sync(t.value)});const advanced=el("details",{},el("summary",{text:"Colour sliders"}));["Hue","Saturation","Lightness"].forEach((name,i)=>{const title=el("span",{text:name+" · "+vals[i]});const r=el("input",{type:"range",min:0,max:i===0?359:100,value:vals[i],oninput:e=>{vals[i]=Number(e.target.value);if(i===0&&vals[1]===0){vals[1]=100;if(vals[2]===0||vals[2]===100)vals[2]=50}const v=fromHsl(...vals);t.value=v;p.value=v;ranges.forEach((r,j)=>{r.value=vals[j];r.previousElementSibling.textContent=["Hue","Saturation","Lightness"][j]+" · "+vals[j]});fn(v)}});ranges.push(r);advanced.append(el("label",{class:"field"},title,r))});return el("div",{class:"field"},label,el("div",{class:"swatch"},p,t,el("button",{type:"button",text:"Theme",onclick:()=>{t.value="";fn("")}})),advanced)};
  const entity=(label,key,domain,preferred=false)=>{let opts=Object.entries(this._h?.states||{}).filter(([id,e])=>id.startsWith(domain+".")&&(!preferred||Object.hasOwn(e.attributes||{},"captured_at_ms"))).sort(([a],[b])=>a.localeCompare(b)).map(([id,e])=>[id,str(e.attributes?.friendly_name)||id]);if(c[key]&&!opts.some(o=>o[0]===c[key]))opts.unshift([c[key],c[key]]);return select(label,c[key],[["","Not selected"],...opts],v=>{this._set(key,v);if(key==="entity"&&v){const candidate=v.replace(/^sensor\./,"image.").replace(/_state$/,"_artwork");if(this._h?.states?.[candidate]&&!this._c.artwork_entity){this._set("artwork_entity",candidate,true)}}})};
  const vis=keys=>keys.map(k=>check(LABELS[k]||k,c.visible[k],v=>this._patch("visible",k,v)));
  const cs=(label,key,opts)=>select(label,c[key],opts,v=>this._set(key,v));
  const ck=(label,key)=>check(label,c[key],v=>this._set(key,v));
  const sl=(label,key,min,max)=>slider(label,c[key],min,max,v=>this._set(key,v));
  const col=(label,key)=>color(label,c[key],v=>this._set(key,v));
  const order=(key)=>this._c[key].map((k,i)=>el("div",{class:"order"},LABELS[k]||k,el("div",{class:"row"},...[-1,1].map(dir=>el("button",{type:"button",text:dir<0?"↑":"↓",disabled:i+dir<0||i+dir>=this._c[key].length,onclick:()=>{const arr=[...this._c[key]];[arr[i],arr[i+dir]]=[arr[i+dir],arr[i]];this._set(key,arr,true)}})))));
  add("Device and source",entity("AvoCARDo state sensor","entity","sensor",true),entity("Artwork image entity","artwork_entity","image"),text("Custom device title",c.device_title,v=>this._set("device_title",v)),...vis(["device","status","source"]));
  const presets=["Minimal","Modern","Cinema","Control centre"];
  add("Layout and dimensions",select("Preset",c.preset,presets,v=>{const visible={...DEFAULT.visible};if(v==="Minimal")for(const k of Object.keys(visible))visible[k]=["title","poster","progress"].includes(k);if(v==="Cinema"){visible.director=true;visible.genre=true}if(v==="Control centre")Object.assign(visible,{back:true,home:true,menu:true,dpad:true});this._c={...this._c,preset:v,visible,poster:v==="Cinema"?"top":"left",synopsis:v==="Minimal"?"hidden":"dropdown"};this._set("preset",v,true)}),sl("Maximum width (0 = automatic)","width",0,1200),sl("Minimum height","min_height",0,800),sl("Grid columns","columns",2,12),sl("Padding","padding",0,48),sl("Spacing","gap",0,40),el("div",{class:"help",text:"Section order"}),...order("order"));
  add("Artwork and poster",...vis(["poster"]),cs("Plex TV artwork","plex_artwork",[["show","TV show poster (default)"],["season","Season poster"],["episode","Episode thumbnail"]]),el("div",{class:"help",text:"Show and season posters require a matched Plex server lookup on Buddy. If unavailable, use the other poster, then the existing artwork. Films and other apps are unchanged."}),entity("Plex show artwork entity (optional)","plex_show_artwork_entity","image"),entity("Plex season artwork entity (optional)","plex_season_artwork_entity","image"),cs("Artwork position","poster",["left","right","top","background","hidden"]),sl("Poster width","poster_width",40,500),sl("Poster height (0 = automatic)","poster_height",0,700),cs("Artwork aspect ratio","poster_ratio",[["auto","Automatic by app"],["portrait","Portrait (2:3)"],["landscape","Landscape (16:9)"],["square","Square (1:1)"],["classic","Classic (4:3)"]]),cs("Artwork fit","poster_fit",[["auto","Automatic"],["contain","Fit entire image"],["cover","Fill / crop"],["fill","Stretch"]]),el("div",{class:"help",text:"Set poster height and the individual Artwork height to 0 to let the aspect ratio calculate the height. Automatic uses landscape for SmartTube / YouTube, square for Spotify and live TV, portrait for film and TV posters (top layout is landscape)."}),sl("Artwork opacity","poster_opacity",0,100),sl("Artwork blur","poster_blur",0,24),ck("SmartTube: allow external thumbnail fallback","smarttube_thumbnail_fallback"),el("div",{class:"help",text:"Optional display only. If local artwork is missing, your browser requests the identified video thumbnail from YouTube. YouTube receives your IP and video ID. No API key or History storage is used."}),ck("Allow external TV channel logos","channel_logos"),el("div",{class:"help",text:"Optional: the browser retrieves approved logo URLs directly. The image host may see your IP and requested channel logo."}));
  add("Media information",...vis(["title","series","year","runtime","genre","artist","album","rating","director","cast","channel","schedule","next_programme"]));
  const scope=this._visibilityApp,overrides=c.app_visibility?.[scope]||{};
  const overrideField=k=>select(LABELS[k]||k,typeof overrides[k]==="boolean"?(overrides[k]?"show":"hide"):"inherit",[["inherit","Global ("+(c.visible[k]?"shown":"hidden")+")"],["show","Always show"],["hide","Always hide"]],v=>{const next={...this._c.app_visibility},app={...next[scope]};if(v==="inherit")delete app[k];else app[k]=v==="show";if(Object.keys(app).length)next[scope]=app;else delete next[scope];this._set("app_visibility",next)});
  const subgroup=(label,keys)=>el("details",{class:"group",open:label==="Media metadata"},el("summary",{text:label}),...(scope==="Global"?vis(keys):keys.map(overrideField)));
  add("Visibility by app",el("div",{class:"help",text:"Global settings apply to every app unless an explicit app override is set. Always show still requires actual metadata. These settings affect information, artwork and timing, not remote actions."}),select("Edit visibility for",scope,[["Global","Global / all apps"],...Object.keys(APP_COLORS)],v=>{this._visibilityApp=v;if(v!=="Global"){this._sampleApp=v;this._previewMode="sample"}this.build()}),subgroup("Media metadata",["title","series","year","runtime","genre","artist","album","rating","director","cast","channel","schedule","next_programme"]),subgroup("Header, artwork and synopsis",["device","status","source","poster","synopsis"]),subgroup("Progress and timings",["progress","seek","elapsed","remaining","duration","percent","timing_status"]),scope!=="Global"?el("button",{type:"button",text:"Reset "+scope+" to global settings",onclick:()=>{const next={...this._c.app_visibility};delete next[scope];this._set("app_visibility",next,true)}}):el("div",{class:"help",text:"Existing per-app overrides are preserved when global settings change."}));
  add("History shortcut",ck("Show history button","history_button"),text("History dashboard path",c.history_path,v=>{if(historyPath(v))this._set("history_path",v);else{this._set("history_path",v);window.alert("Use a local Home Assistant path such as /viewmetry-history/history.")}}),cs("Button position","history_position",[["header","Card header"],["footer","Below the media and controls"]]),ck("Show History text beside icon","history_label"),el("div",{class:"help",text:"Optional shortcut to an installed history dashboard. It never changes playback or sends a device command. The shortcut is hidden if the media card itself is set to Hide card when idle."}));
  add("Synopsis",...vis(["synopsis"]),cs("Display","synopsis",["visible","dropdown","hidden"]),ck("Initially expanded","synopsis_expanded"),sl("Maximum lines (0 = unlimited)","synopsis_lines",0,30));
  add("Progress and timings",...vis(["progress","seek","elapsed","remaining","duration","percent","timing_status"]),sl("Progress thickness","progress_height",2,24),col("Progress colour","accent"),el("div",{class:"help",text:"Estimated and last-observed TiviMate timing is not verified playback. This build does not extrapolate beyond AvoCARDo's readings."}));
  add("Remote controls",entity("Playback media player","player","media_player"),entity("Volume target (optional)","volume_entity","media_player"),entity("Navigation remote (optional)","remote_entity","remote"),entity("Find remote button (optional override)","find_remote_entity","button"),cs("Remote visibility","remote_mode",["visible","dropdown","hidden"]),...vis(["previous","rewind","play","forward","next","back","home","menu","dpad","power","find"]),sl("Seek interval seconds","seek_seconds",5,120),cs("Power action","power_action",["off","on","toggle"]),ck("Confirm power command","confirm_power"),cs("Button style","button_style",["filled","outlined","icons"]),sl("Button size","button_size",24,80),ck("Show button labels","button_labels"),el("div",{class:"help",text:"Button order"}),...order("control_order"));
  add("Volume",...vis(["volume"]),cs("Volume display","volume_mode",["popup","slider","buttons","hidden"]),ck("Mute control","volume_mute"),ck("Volume percentage","volume_percent"),cs("Popup slider orientation","volume_orientation",["horizontal","vertical"]),sl("Close popup after seconds (0 = manual)","volume_timeout",0,120));
  const scripts=Object.entries(this._h?.states||{}).filter(([id])=>id.startsWith("script.")).map(([id,e])=>[id,str(e.attributes?.friendly_name)||id]);
  add("Custom button actions",el("div",{class:"help",text:"Optional script overrides take priority. Find remote uses the compatible Buddy MQTT button when available; select a button explicitly if needed."}),...["previous","rewind","play","forward","next","back","home","menu","up","down","left","right","ok","power","find"].map(k=>select(LABELS[k]||k,c.scripts[k]||"",[["","Default / unavailable"],...scripts],v=>this._patch("scripts",k,v))));
  add("App colours",ck("Colour source label by app","source_app_color"),ck("Colour card border by app","border_app_color"),ck("Colour progress bar by app","progress_app_color"),...Object.keys(APP_COLORS).map(k=>color(k+" colour",c.app_colors[k],v=>this._patch("app_colors",k,v||APP_COLORS[k]))),el("div",{class:"help",text:"Individual switches; the manual colour is used if no supported app is active. App border can be enabled independently of the fixed card border."}));
  add("Settings access",text("Storage dashboard URL path (without /)",c.editor_dashboard,v=>this._set("editor_dashboard",v.trim())),text("Unique card ID",c.media_bridge_editor_id,v=>this._set("media_bridge_editor_id",v.trim())),el("div",{class:"help",text:"Optional in-card editor: enter the storage dashboard URL slug and a unique card ID. Otherwise use Home Assistant’s native card editor. Only administrators can open the in-card editor."}),cs("Open settings","editor_access",[["hold-media","Hold poster, title or source"],["hold-card","Hold non-control area"],["cog","Settings cog"],["both","Cog and hold media"]]),el("div",{class:"help",text:"Hold for about 0.65 seconds. Scrolls and remote buttons are excluded. If artwork is hidden, hold the title, source or idle message. Keyboard users can focus these areas and press Enter. The standard Home Assistant editor is also available."}));
  add("Colours and background",col("Card background","background"),sl("Background opacity","background_opacity",0,100),col("Main text","text_color"),col("Secondary text","secondary_color"),col("Accent","accent"));
  add("Card border and outside spacing",cs("Border mode","card_border_mode",[["legacy","Existing / automatic"],["theme","Home Assistant theme"],["none","No border"],["fixed","Fixed colour"],["app","App colour"]]),ck("Fixed border (existing mode)","card_border"),col("Card border colour / fallback","border_color"),sl("Border thickness (px)","border_width",1,12),cs("Border style","card_border_style",["solid","dashed","dotted","double"]),sl("Corner radius (px)","radius",0,60),sl("Space above card (px)","card_margin_top",0,48),sl("Space below card (px)","card_margin_bottom",0,64),sl("Space at sides (px)","card_margin_side",0,48),cs("Card alignment","card_alignment",["left","center","right"]),el("div",{class:"help",text:"Outside spacing separates the card from neighbouring cards. Internal padding is in Layout and dimensions. App mode follows the active app; fixed colour is the fallback."}));
  const st=c.styles[this._selected]||{};
  const group=["media_group","metadata_group","timings_group","buttons_group","header_group","dpad","volume_popup"].includes(this._selected);
  const button=["history","previous","rewind","play","forward","next","volume","back","home","menu","power","find","up","down","left","right","ok","mute","volume_up","volume_down"].includes(this._selected);
  const graphical=["poster","progress","seek","volume_slider"].includes(this._selected);
  const sliderStyle=(name,key,min,max,def=0,step=1)=>slider(name,st[key]??def,min,max,v=>this._style(key,v),step);
  const chooseStyle=(name,key,opts)=>select(name,st[key]||"",[["","Default"],...opts],v=>this._style(key,v));
  const panel=(name,...fields)=>el("details",{class:"group",open:true},el("summary",{text:name}),...fields);
  add("Individual element styling",select("Element to edit",this._selected,FIELDS,v=>{this._selected=v;this._open.add("Individual element styling");this.build()}),
   panel("Size and position",...(!group&&!graphical?[sliderStyle("Font size (0 = default)","font_size",0,80),chooseStyle("Font weight","font_weight",[["300","Light"],["400","Normal"],["500","Medium"],["600","Semibold"],["700","Bold"],["800","Extra bold"]]),sliderStyle("Line height (0 = default)","line_height",0,2.5,0,0.1)]:[]),
   ...(button?[sliderStyle("Icon size (0 = default)","icon_size",0,64)]:[]),
   sliderStyle("Width % (0 = automatic)","width",0,100),sliderStyle("Minimum height / artwork or bar height (px)","height",0,400),
   ...(!graphical?[chooseStyle("Text justification","align",[["left","Left"],["center","Centre"],["right","Right"],["justify","Justified"]])]:[]),
   chooseStyle("Element alignment","position",[["start","Start"],["center","Centre"],["end","End"],["stretch","Stretch"]]),
   ...(group?[chooseStyle("Distribute items","justify",[["flex-start","Start"],["center","Centre"],["flex-end","End"],["space-between","Space between"],["space-around","Space around"],["space-evenly","Space evenly"]]),chooseStyle("Cross-axis alignment","cross_align",[["flex-start","Start"],["center","Centre"],["flex-end","End"],["stretch","Stretch"],["baseline","Baseline"]]),sliderStyle("Gap between items","gap",0,40,8)]:[])),
   panel("Colours",color(this._selected==="progress"?"Progress fill":"Text / icon colour",st.color,v=>this._style("color",v)),color(this._selected==="progress"?"Progress track":"Element background",st.background,v=>this._style("background",v)),sliderStyle("Opacity %","opacity",0,100,100),el("div",{class:"help",text:"App colour options take priority for the source label and progress fill when enabled."})),
   panel("Padding and spacing",sliderStyle("All sides padding (px)","padding",0,48),sliderStyle("Horizontal padding (px)","padding_x",0,48,st.padding??0),sliderStyle("Vertical padding (px)","padding_y",0,48,st.padding??0),sliderStyle("Space above (px)","margin_top",0,48),sliderStyle("Space below (px)","margin_bottom",0,48)),
   panel("Element border",check("Enable element border",st.border,v=>this._style("border",v)),color("Border colour",st.border_color,v=>this._style("border_color",v)),sliderStyle("Border thickness","border_width",1,12,1),chooseStyle("Border style","border_style",["solid","dashed","dotted","double"]),sliderStyle("Corner radius","radius",0,60)),
   el("button",{type:"button",text:"Reset selected element",onclick:()=>{const styles={...this._c.styles};delete styles[this._selected];this._set("styles",styles,true)}}));
  add("Idle and offline",cs("Idle behaviour","idle",[["status","Device status"],["last","Last played (while connected)"],["hidden","Hide card"]]));
  add("Import, export and reset",el("div",{class:"help",text:"Share appearance only. Device names and connections, scripts, dashboard identifiers, history destination, editor access and external artwork preferences remain local. Reset appearance preserves these settings."}),el("button",{type:"button",text:"Copy design JSON",onclick:async()=>{const design=exportDesign(this._c);try{await navigator.clipboard.writeText(JSON.stringify(design,null,2))}catch{window.prompt("Copy design JSON",JSON.stringify(design))}}}),el("button",{type:"button",text:"Import design JSON",onclick:()=>{try{const raw=window.prompt("Paste AvoCARDo design JSON");if(!raw)return;this._c=importDesign(this._c,JSON.parse(raw));this._set("preset",this._c.preset,true)}catch(e){window.alert("Import failed: "+e.message)}}}),el("button",{type:"button",text:"Reset appearance",onclick:()=>{this._c=resetDesign(this._c);this._set("preset",DEFAULT.preset,true)}}));
  this._card=document.createElement("media-bridge-card");preview.append(el("div",{class:"preview-label",text:"Live preview"}),select("Preview data",this._previewMode,[["sample","Sample media (no actions)"],["live","Live metadata (no actions)"]],v=>{this._previewMode=v;this.refresh()}),select("Sample app",this._sampleApp,Object.keys(APP_COLORS),v=>{this._sampleApp=v;this.refresh()}),select("Preview width",this._previewWidth,[["auto","Fit panel"],["320","Mobile"],["480","Tablet"],["720","Desktop"]],v=>{this._previewWidth=v;this._card.style.width=v==="auto"?"100%":v+"px";this._card.style.maxWidth="100%"}),this._card,el("div",{class:"help",text:"Preview does not send device commands."}));
  this._card.style.width=this._previewWidth==="auto"?"100%":this._previewWidth+"px";this._card.style.maxWidth="100%";this._card._editor=true;
  this.shadowRoot.replaceChildren(el("style",{text:EDITCSS}),el("div",{class:"editor"},groups,preview));groups.scrollTop=old;this.refresh()
 }
}
// Never issue commands from either editor preview mode.
const originalCommand=MediaBridgeCard.prototype._command;
MediaBridgeCard.prototype._command=function(key,value){if(this._editor&&!this._preview){this._message="Preview only";this.render();return}return originalCommand.call(this,key,value)};
if(!customElements.get("media-bridge-card"))customElements.define("media-bridge-card",MediaBridgeCard);
if(!customElements.get("media-bridge-card-editor"))customElements.define("media-bridge-card-editor",MediaBridgeEditor);
window.customCards=window.customCards||[];
if(!window.customCards.some(c=>c.type==="media-bridge-card"))window.customCards.push({type:"media-bridge-card",name:"AvoCARDo Player",description:"Configurable Android and Shield media dashboard",preview:true});
