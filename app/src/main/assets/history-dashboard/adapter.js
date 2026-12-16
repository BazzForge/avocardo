"use strict";
/* BUDDY_TV_NAVIGATION */
(function(){
  const pending=new Map(),reports=new Map(),reportIds=new WeakMap();let next=1,card,visible=[],artworkToken="",visibleIds=new Set();
  const bridge={
    user:{id:"buddy-device"},connection:{},states:Object.create(null),
    historyConnectionAvailable(){try{return BuddyHistory.connectionAvailable()===true;}catch(e){return false;}},
    saveHistoryExport(format,filename,bytes){
      if(!BuddyHistory.beginExport(format,filename,bytes.length))throw Error("Export unavailable");
      try{
        for(let start=0;start<bytes.length;start+=24576){
          const block=bytes.subarray(start,start+24576);
          let raw="";for(let i=0;i<block.length;i++)raw+=String.fromCharCode(block[i]);
          if(!BuddyHistory.exportChunk(btoa(raw)))throw Error("Export transfer failed");
        }
        if(!BuddyHistory.finishExport())throw Error("Export transfer incomplete");
      }catch(e){BuddyHistory.cancelExport();throw e;}
    },
    showHistoryNotice(data){
      const messages=[];
      if(data.cached_ms)messages.push("Showing downloaded household history");
      if(data.cached_previous_period)messages.push("Previous period shown — check the dates");
      const stamp=Number(data.cached_ms||data.downloaded_ms||0);
      if(stamp>0&&Number.isFinite(stamp)&&!data.cache_unavailable)messages.push("Last downloaded "+new Date(stamp).toLocaleString());
      if(Number(data.pending_seconds)>0)messages.push("Includes playback waiting to sync");
      if(data.pending_unavailable||data.snapshot_may_be_stale)messages.push("Some household activity may not be included yet");
      if(data.cache_unavailable)messages.push("Couldn’t save a copy for offline viewing");
      document.getElementById("notice").textContent=messages.join(" · ");
    },
    prepareRecent(data,recent){
      // Remove every previously attached transient thumbnail before the next
      // list is rendered. Only the current visible rows may carry a JPEG.
      for(const activity of visible){if(activity.android_display_jpeg){delete activity.android_display_jpeg;delete activity.display_thumbnail_source;}}
      visible=recent;artworkToken="";
      const ids=data.cached_ms?[]:[...new Set(recent.map(artworkKey).filter(Boolean))].slice(0,10);
      visibleIds=new Set(ids);
      const report=reportIds.get(data);
      if(!report)return;
      try{
        const result=JSON.parse(BuddyHistory.visible(report,JSON.stringify(ids)));
        artworkToken=typeof result.token==="string"?result.token:"";
        applyImages(result.images||{});
      }catch(e){}
    },
    offlineHistoryComparison(query){return this.callWS({type:"avocardo_history/overview",query,offline_comparison:true});},
    callWS(args){
      if(args.type!=="avocardo_history/overview")return Promise.reject(new Error("Local preferences only"));
      if(pending.size>=8)return Promise.reject(new Error("Too many requests"));
      return new Promise((resolve,reject)=>{
        const id=String(next++);
        const timer=setTimeout(()=>{pending.delete(id);reject(new Error("History request timed out"));},25000);
        pending.set(id,{resolve,reject,timer});
        try{BuddyHistory.request(JSON.stringify({id,query:args.query,...(args.offline_comparison===true?{offline_comparison:true}:{})}));}
        catch(e){clearTimeout(timer);pending.delete(id);reject(e);}
      });
    }
  };
  window.buddyHistoryReply=function(id,ok,payload){
    const p=pending.get(id);if(!p)return;pending.delete(id);clearTimeout(p.timer);
    if(!ok){p.reject(new Error("History unavailable"));return;}
    try{
      const data=JSON.parse(payload);
      const states=Object.create(null);
      for(const [key,name] of Object.entries(data.device_names||{}))if(typeof name==="string")states[key]={attributes:{friendly_name:name}};
      if(!data.comparison_snapshot)bridge.states=states;
      if(Array.isArray(data.video_week_hours))data.insights=Object.assign({},data.insights,{heatmap:data.video_week_hours});
      if(Number(data.pending_seconds)>0&&data.insights)delete data.insights.ranked;
      if(data.scope==="local"&&data.coverage_start===undefined)data.coverage_start=Object.keys(data.daily||{}).sort().find(k=>Number(data.daily[k])>0)||null;
      reportIds.set(data,id);reports.set(id,data);while(reports.size>8)reports.delete(reports.keys().next().value);
      p.resolve(data);

    }catch(e){p.reject(e);}
  };
  function videoId(activity){
    const video=activity?.details?.history_video_id;
    return activity?.provider==="SmartTube"&&activity.title&&typeof video==="string"&&/^[A-Za-z0-9_-]{11}$/.test(video)?video:"";
  }
  function posterKey(activity){
    const detail=activity?.details,url=detail?.poster_url;
    if(!activity?.title||!["film","episode"].includes(activity.type)||typeof url!=="string"||url.length>300||url.includes(".."))return "";
    if(detail.source==="TMDB"&&/^https:\/\/image\.tmdb\.org\/t\/p\/(?:w\d+|original)\/[A-Za-z0-9._-]+$/.test(url))return url;
    if(detail.source==="TVmaze"&&/^https:\/\/static\.tvmaze\.com\/uploads\/images\/[A-Za-z0-9_./-]+\.(?:jpg|jpeg|png)$/.test(url))return url;
    return "";
  }
  function artworkKey(activity){return videoId(activity)||posterKey(activity);}
  function applyImages(images){
    for(const activity of visible){
      const video=artworkKey(activity),image=video&&images[video];
      if(visibleIds.has(video)&&typeof image==="string"&&image.length<=43692&&image.startsWith("/9j/")&&/^[A-Za-z0-9+/]+={0,2}$/.test(image)){
        activity.android_display_jpeg=image;if(videoId(activity))activity.display_thumbnail_source="YouTube";
      }
    }
  }
  window.buddyHistoryArtwork=function(token,payload){
    if(!artworkToken||token!==artworkToken)return;
    try{applyImages(JSON.parse(payload));card.refreshAndroidDisplay();}catch(e){}
  };
  window.buddyHistoryDisplay=function(id,namesPayload,descriptionsPayload){
    const report=reports.get(id);if(!report||!Array.isArray(report.recent))return;
    try{
      const names=JSON.parse(namesPayload),descriptions=JSON.parse(descriptionsPayload);
      for(const activity of report.recent){
        const video=activity?.details?.history_video_id;
        if(activity?.provider!=="SmartTube"||!activity.title||typeof video!=="string"||!/^[A-Za-z0-9_-]{11}$/.test(video))continue;
        const title=names[video];
        if(typeof title==="string"&&title.trim()&&title.length<=300&&/^(?:ok(?: — .*)?|unknown|unavailable|none|\.\.\.|)$/i.test(String(activity.display_title||activity.title).trim())){activity.display_title=title;activity.display_title_source="YouTube Data API";}
        const description=descriptions[video];
        if(typeof description==="string"&&description.trim()&&description.length<=4800&&!activity.details?.synopsis){activity.display_synopsis=description;activity.display_synopsis_source="YouTube Data API";}
      }
      card.refreshAndroidDisplay();
    }catch(e){}
  };
  card=document.createElement("avocardo-history-query-card");
  card.setConfig({panel:"overview",period:"month",layout_id:"buddy-history"});
  card.hass=bridge;
  window.buddyOpenHistoryExport=()=>card.openHistoryExport();
  window.buddyRefreshHistory=()=>{if(card.form&&!card.submitButton?.disabled&&!card.layoutDraft&&!pending.size)card.form.requestSubmit();};
  document.getElementById("dashboard").append(card);
  // Android TV only. Prefer the nearest aligned action, not the browser's
  // tab order. Leave text/date/range editing and native selects to Chromium.
  if(window.buddyTvNavigation===true){
    const root=card.shadowRoot;
    root?.addEventListener("keydown",event=>{
      const direction={ArrowUp:[0,-1],ArrowDown:[0,1],ArrowLeft:[-1,0],ArrowRight:[1,0]}[event.key];
      if(!direction||event.defaultPrevented||event.altKey||event.ctrlKey||event.metaKey||event.shiftKey)return;
      const current=root.activeElement;
      const scope=root.querySelector("dialog[open]")||root;
      // A dialog can open after a redraw while focus still points to an
      // underlying control. Re-enter the modal before respecting native fields.
      const inScope=scope===root||!!current&&scope.contains(current);
      if(inScope&&current?.matches("select,input,textarea,[contenteditable=true]"))return;
      const items=[...scope.querySelectorAll("button,select,input,textarea,a[href],summary,[tabindex]")].filter(el=>
        el.tabIndex>=0&&!el.disabled&&!el.matches(":disabled")&&!el.closest("[hidden],[inert]")&&el.getClientRects().length&&getComputedStyle(el).visibility==="visible");
      if(!items.length){if(scope!==root){event.preventDefault();event.stopPropagation();}return;}
      let next=null;
      if(!inScope||!current||!items.includes(current)){if(scope!==root||event.key==="ArrowDown")next=items[0];}
      else{
        const r=current.getBoundingClientRect(),x=(r.left+r.right)/2,y=(r.top+r.bottom)/2;
        let best=Infinity;
        for(const el of items){
          if(el===current)continue;
          const b=el.getBoundingClientRect(),dx=(b.left+b.right)/2-x,dy=(b.top+b.bottom)/2-y;
          const forward=dx*direction[0]+dy*direction[1];
          if(forward<=1)continue;
          const cross=Math.abs(dx*direction[1]-dy*direction[0]);
          const aligned=direction[0]!==0?Math.min(r.bottom,b.bottom)>Math.max(r.top,b.top):Math.min(r.right,b.right)>Math.max(r.left,b.left);
          const score=forward+cross*3+(aligned?0:120);
          if(score<best){best=score;next=el;}
        }
      }
      if(next){event.preventDefault();next.focus({preventScroll:true});next.scrollIntoView({block:"nearest",inline:"nearest"});}
      else if(scope!==root){event.preventDefault();event.stopPropagation();} // Modal edges must not move focus behind the dialog.
    });
  }
  // A cached report is safe to show without a tunnel. Check again while it
  // remains visible, but do not close filters, details or unsaved edits.
  setInterval(()=>{
    if(document.hidden||!card.isConnected||!card.lastQuery||card.layoutDraft||!card.form||!card.submitButton||card.submitButton.disabled||pending.size)return;
    if(!bridge.historyConnectionAvailable())return;
    const root=card.shadowRoot;
    if(root?.querySelector('dialog[open], .event[aria-expanded="true"], .filter-shell:not([hidden])'))return;
    if([...root?.querySelectorAll(".activity select")||[]].some(s=>s.value))return;
    // Auto-refresh only the unfiltered standard period. Never replace an
    // unsaved custom date or filter selection.
    const q=card.lastQuery;
    if(Object.keys(q).length!==1||!["today","week","month","all"].includes(q.period)||card.period?.value||Object.values(card.filters||{}).some(s=>s.value))return;
    const current=card.latestData;
    if(current?.cached_ms)card.form.requestSubmit();
  },60000);
  function canvas(){document.body.style.background=card.style.getPropertyValue("--ht-canvas")||"#17201b";}
  new MutationObserver(canvas).observe(card,{attributes:true,attributeFilter:["history-theme","style"]});canvas();
})();