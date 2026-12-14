"use strict";
(function(){
  const pending=new Map();let next=1,card;
  const bridge={
    user:{id:"buddy-device"},connection:{},states:Object.create(null),
    callWS(args){
      if(args.type!=="avocardo_history/overview")return Promise.reject(new Error("Local preferences only"));
      if(pending.size>=8)return Promise.reject(new Error("Too many requests"));
      return new Promise((resolve,reject)=>{
        const id=String(next++);
        const timer=setTimeout(()=>{pending.delete(id);reject(new Error("History request timed out"));},25000);
        pending.set(id,{resolve,reject,timer});
        try{BuddyHistory.request(JSON.stringify({id,query:args.query}));}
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
      bridge.states=states;
      if(Array.isArray(data.video_week_hours))data.insights=Object.assign({},data.insights,{heatmap:data.video_week_hours});
      if(Number(data.pending_seconds)>0&&data.insights)delete data.insights.ranked;
      if(data.scope==="local"&&data.coverage_start===undefined)data.coverage_start=Object.keys(data.daily||{}).sort().find(k=>Number(data.daily[k])>0)||null;
      p.resolve(data);
      const messages=[];
      if(data.cached_ms)messages.push("Offline household snapshot");
      if(Number(data.pending_seconds)>0)messages.push("Includes unsynchronised playback");
      if(data.pending_unavailable||data.snapshot_may_be_stale)messages.push("Household totals may be incomplete");
      if(data.cache_unavailable)messages.push("Offline cache unavailable");
      document.getElementById("notice").textContent=messages.join(" · ");
    }catch(e){p.reject(e);}
  };
  card=document.createElement("avocardo-history-query-card");
  card.setConfig({panel:"overview",period:"month",layout_id:"buddy-history"});
  card.hass=bridge;
  document.getElementById("dashboard").append(card);
  function canvas(){document.body.style.background=card.style.getPropertyValue("--ht-canvas")||"#17201b";}
  new MutationObserver(canvas).observe(card,{attributes:true,attributeFilter:["history-theme","style"]});canvas();
})();