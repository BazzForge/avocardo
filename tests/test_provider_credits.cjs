// Exercise the actual card module with a minimal DOM/registry stub. Not a HA browser test.
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");
const crypto = require("node:crypto");
const source = fs.readFileSync(path.join(__dirname,"../home-assistant-card/viewmetry-card.js"),"utf8");
const registry = new Map();
const sandbox = {
  URL, URLSearchParams, TextDecoder, Uint8Array, Blob, performance, clearTimeout, HTMLElement: class {},
  window: {},
  customElements: {get:k=>registry.get(k),define:(k,v)=>registry.set(k,v)},
  document: {
    createElement(tag){return {tag,children:[],style:{},href:"",target:"",rel:"",referrerPolicy:"",textContent:"",append(...x){this.children.push(...x)},setAttribute(k,v){this[k]=v}}},
    createTextNode(t){return {textContent:t}}
  }
};
vm.createContext(sandbox);
vm.runInContext(source + "\nthis.testCredit = providerCreditUrl; this.testCredits = providerCredits; this.testLogo = TMDB_ATTRIBUTION_SVG; this.testPreviewId = localYoutubeId; this.testThumbnail = youtubeThumbnailUrl; this.testPreviewFetch = fetchYoutubePreview; this.testPreviewGate = YOUTUBE_PREVIEW_ENABLED; this.testCurrent = previewIsCurrent; this.testYoutubeBrand = YOUTUBE_PREVIEW_BRAND; this.testCardClass = MediaBridgeCard;",sandbox);
const get=sandbox.testCredit, fallback="https://www.themoviedb.org/";
const pattern=/^\/(movie|tv)\/[0-9]+(?:[-/][A-Za-z0-9-]+)*\/?$/;
assert.equal(get("https://www.themoviedb.org/movie/123-example?api_key=SECRET#token", "www.themoviedb.org",pattern,fallback),"https://www.themoviedb.org/movie/123-example");
for(const url of ["http://www.themoviedb.org/movie/123","https://www.themoviedb.org.evil.example/movie/123",new URL("https://www.themoviedb.org/movie/123").href.replace("://","://"+"user"+":"+"pass"+"@"),"https://www.themoviedb.org:444/movie/123","javascript:alert(1)","https://www.themoviedb.org/movie/123/../../account","https://www.themoviedb.org/movie/123%2Fbad","https://www.themoviedb.org/account"]) assert.equal(get(url,"www.themoviedb.org",pattern,fallback),fallback);
const credits=sandbox.testCredits({metadataSource:"TMDB",artworkSource:"tmdb",metadataUrl:"https://www.themoviedb.org/tv/123?private=1"});
assert.equal(credits.children.length,2);
assert.equal(credits.children[0].href,"https://www.themoviedb.org/");
assert.equal(credits.children[0].children[0].alt,"TMDB");
const original=fs.readFileSync(path.join(__dirname,"../app/src/main/assets/attribution/tmdb.svg"));
assert.equal(crypto.createHash("sha256").update(original).digest("hex"),"8e7b30f73a4020692ccca9c88bafe5dcb6f8a62a4c6bc55cd9ba82bb2cd95f6c");
assert.equal(sandbox.testLogo,original.toString("utf8"));
assert.equal(decodeURIComponent(credits.children[0].children[0].src.split(",")[1]),sandbox.testLogo);
assert.equal(credits.children[1].href,"https://www.themoviedb.org/tv/123");
assert.equal(credits.children[1].rel,"noopener noreferrer");
assert.equal(credits.children[1].referrerPolicy,"no-referrer");
assert.equal(credits.children[1].textContent,"This product uses the TMDB API but is not endorsed or certified by TMDB.");
const maze=sandbox.testCredits({metadataSource:"TVmaze",artworkSource:"TVmaze",metadataUrl:"https://www.tvmaze.com/episodes/123?private=1",metadataLicense:"CC BY-SA"});
assert.equal(maze.children.length,2);
assert.equal(maze.children[0].href,"https://www.tvmaze.com/episodes/123");
assert.equal(maze.children[1].href,"https://creativecommons.org/licenses/by-sa/4.0/");
const artOnly=sandbox.testCredits({metadataSource:"local",artworkSource:"TVmaze",metadataUrl:"https://evil.example/episodes/123"});
assert.equal(artOnly.children.length,1);
assert.equal(artOnly.children[0].href,"https://www.tvmaze.com/");
assert.equal(artOnly.children[0].textContent,"Artwork: TVmaze");
assert.equal(sandbox.testCredits({metadataSource:"local",artworkSource:"local"}),null);
for(const source of ["YouTube","YouTube (test)","SmartTube"]){
 const local=sandbox.testCredits({source,metadataSource:"Android media session",artworkSource:"Android media session"});
 assert.equal(local.children.length,1);
 assert.equal(local.children[0].href,"https://www.youtube.com/");
 assert.equal(local.children[0].textContent,"YouTube content · local Android media session");
}
// Explicit current provenance has its own credit; older markers still use the legacy label.
const apiTitle=sandbox.testCredits({source:"SmartTube",metadataSource:"YouTube Data API",artworkSource:"YouTube thumbnail"});
assert.equal(apiTitle.children.length,1);
assert.equal(apiTitle.children[0].textContent,"Title: YouTube Data API");
assert.equal(apiTitle.children[0].href,"https://www.youtube.com/");
const thumbnail=sandbox.testCredits({source:"SmartTube",metadataSource:"Android media session",artworkSource:"YouTube display thumbnail"});
assert.equal(thumbnail.children.length,1);
assert.equal(thumbnail.children[0].textContent,"Thumbnail: YouTube");
assert.equal(thumbnail.children[0].href,"https://www.youtube.com/");
const legacy=sandbox.testCredits({source:"SmartTube",metadataSource:"local",artworkSource:"YouTube thumbnail"});
assert.equal(legacy.children.length,1);
assert.match(legacy.children[0].textContent,/legacy external data/);
assert.equal(legacy.children[0].href,"https://www.youtube.com/");
// Mixed-provider data and artwork retain both credits without trusting foreign record URLs.
const mixed=sandbox.testCredits({metadataSource:"TVmaze",artworkSource:"TMDB",metadataUrl:"https://www.tvmaze.com/episodes/123?private=1"});
assert.equal(mixed.children.length,4);
assert.equal(mixed.children[0].href,"https://www.themoviedb.org/");
assert.equal(mixed.children[1].href,"https://www.themoviedb.org/");
assert.equal(mixed.children[2].href,"https://www.tvmaze.com/episodes/123");
assert.equal(mixed.children[3].href,"https://creativecommons.org/licenses/by-sa/4.0/");
for(const url of ["https://www.tvmaze.com.evil.example/episodes/123","https://www.tvmaze.com/episodes/123%2Fbad","https://www.tvmaze.com:444/episodes/123","https://www.tvmaze.com/episodes/123/../../account"]){
 const invalid=sandbox.testCredits({metadataSource:"TVmaze",metadataUrl:url});
 assert.equal(invalid.children[0].href,"https://www.tvmaze.com/");
}
assert.ok(registry.has("media-bridge-card"));
assert.ok(registry.has("media-bridge-card-editor"));
const id="abcdefghijk",local={online:true,active:true,source:"YouTube (test)",metadataSource:"Android media session",videoIdStatus:"identified",videoId:id};
assert.equal(sandbox.testPreviewGate,false);
const ytLogo=fs.readFileSync(path.join(__dirname,"../home-assistant-card/attribution/youtube.svg"));
assert.equal(crypto.createHash("sha256").update(ytLogo).digest("hex"),"56c86ce886ab93b159bd6100a2ce66d88470fd590fa4d7cf0f5dbdaf0ddb2e7e");
assert.equal(decodeURIComponent(sandbox.testYoutubeBrand.split(",")[1]),ytLogo.toString("utf8"));
assert.equal(sandbox.testPreviewId(local),id);
const p={id,deadline:5000,monotonicDeadline:4000,controller:new AbortController()};
assert.equal(sandbox.testCurrent(p,local,4999,3999),true);
assert.equal(sandbox.testCurrent(p,local,5000,3999),false);
assert.equal(sandbox.testCurrent(p,local,4999,4000),false);
assert.equal(sandbox.testCurrent(p,{...local,videoId:"12345678901"},4999,3999),false);
p.controller.abort();assert.equal(sandbox.testCurrent(p,local,4999,3999),false);
// Exercise the actual cleanup method independently of a full HA DOM.
const cleanupController=new AbortController(),keyInput={value:"test-key"},events=[];
const fakeDialog={open:true,close(){this.open=false;events.push("close")},replaceChildren(){events.push("clear")},remove(){events.push("remove")}};
const revoke=URL.revokeObjectURL;URL.revokeObjectURL=url=>events.push("revoke:"+url);
sandbox.document.removeEventListener=(name,fn)=>events.push(name);
sandbox.window.removeEventListener=(name,fn)=>events.push(name);
const fakeCard={_ytPreview:{controller:cleanupController,keyInput,dialog:fakeDialog,objectUrl:"blob:test",visibility:()=>{}}};
sandbox.testCardClass.prototype._clearYoutubePreview.call(fakeCard);
URL.revokeObjectURL=revoke;
assert.equal(fakeCard._ytPreview,null);assert.equal(cleanupController.signal.aborted,true);assert.equal(keyInput.value,"");
assert.deepEqual(events,["revoke:blob:test","visibilitychange","pagehide","close","clear","remove"]);
sandbox.testCardClass.prototype._clearYoutubePreview.call(fakeCard);
for(const patch of [{source:"SmartTube"},{metadataSource:"YouTube Data API"},{videoIdStatus:"matched_by_lookup"},{online:false},{active:false},{videoId:"bad"}])assert.equal(sandbox.testPreviewId({...local,...patch}),"");
assert.equal(sandbox.testThumbnail("https://i.ytimg.com/vi/"+id+"/hqdefault.jpg",id),"https://i.ytimg.com/vi/"+id+"/hqdefault.jpg");
for(const bad of ["https://evil.example/vi/"+id+"/hqdefault.jpg","https://i.ytimg.com/vi/12345678901/hqdefault.jpg","https://i.ytimg.com/vi/"+id+"/hqdefault.jpg?track=1","http://i.ytimg.com/vi/"+id+"/hqdefault.jpg"])assert.equal(sandbox.testThumbnail(bad,id),"");
const calls=[],credential="AIza"+"A".repeat(35),signal=new AbortController().signal;
const payload={items:[{id,snippet:{title:"Fictional video",channelTitle:"Example channel",description:"Example description",thumbnails:{high:{url:"https://i.ytimg.com/vi/"+id+"/hqdefault.jpg"}}}}]};
(async()=>{
 const result=await sandbox.testPreviewFetch(id,credential,signal,async(url,options)=>{
  calls.push({url,options});return calls.length===1?new Response(JSON.stringify(payload)):new Response(new Uint8Array([1,2,3]),{headers:{"content-type":"image/jpeg"}});
 });
 assert.equal(result.title,"Fictional video");assert.equal(result.image.size,3);assert.equal(calls.length,2);
 for(const {url,options} of calls){assert.equal(options.cache,"no-store");assert.equal(options.credentials,"omit");assert.equal(options.redirect,"error");assert.equal(options.referrerPolicy,"no-referrer");assert.ok(!url.includes(credential))}
 assert.equal(calls[0].options.headers["X-Goog-Api-Key"],credential);assert.equal(calls[1].options.headers,undefined);
 assert.ok(!calls[0].url.includes("search"));assert.ok(!calls[0].url.includes("statistics"));
 await assert.rejects(sandbox.testPreviewFetch(id,credential,signal,async()=>new Response(JSON.stringify({items:[{id:"12345678901",snippet:{}}]}))));
 await assert.rejects(sandbox.testPreviewFetch(id,credential,signal,async()=>new Response("x".repeat(131073))));
 const aborter=new AbortController();aborter.abort();await assert.rejects(sandbox.testPreviewFetch(id,credential,aborter.signal,async()=>{throw Error("Must not fetch")}));
 console.log("PASS: provider credits and isolated YouTube preview boundaries (mock network; gate closed)");
})().catch(e=>{console.error(e);process.exitCode=1});
