const assert = require("node:assert/strict");
const fs = require("node:fs");
const vm = require("node:vm");
const path = require("node:path");
const context = {HTMLElement:class {},window:{},customElements:{get(){},define(){}},URL};
const source = fs.readFileSync(process.env.CARD_FILE||path.join(__dirname,"../home-assistant-card/viewmetry-card.js"),"utf8");
vm.runInNewContext(source.replace("function mediaData(","globalThis.readData=mediaData; function mediaData("),context);
const attrs = {captured_at_ms:100000,session_count:0,android_session_count:0,android_plex_session_count:0,
  plex_monitor_enabled:true,plex_reader_status:"episode_unavailable",plex_foreground_age_ms:1000,
  plex_audio_probe:"anonymous_device_activity",plex_audio_movie_count:1,plex_audio_media_count:1};
function read(attributes,state="idle",now=103000){
  return context.readData({states:{bridge:{state,attributes}}},{entity:"bridge"},now);
}
function check(attributes,state){
  const d=read(attributes,state);
  if(state==="idle"){
    assert.equal(d.active,false);
    assert.equal(d.title,"");
    if(attributes.plex_audio_media_count!==attributes.plex_audio_movie_count){assert.equal(d.plexHint,"");return;}
    assert.match(d.plexHint,attributes.plex_audio_movie_count?/source unconfirmed/:/No media audio/);
  }else{
    assert.equal(d.active,true);
    assert.equal(d.plexHint,"");
  }
}
for(const n of [1,1,0,0,0,0,1,1])check({...attrs,plex_audio_movie_count:n,plex_audio_media_count:n},"idle");
for(const state of ["buffering","playing","paused"])check({...attrs,app:"Plex",title:"Example"},state);
for(const key of Object.keys(attrs))assert.equal(read({...attrs,[key]:undefined}).plexHint,"",key);
for(const change of [{android_session_count:1},{plex_foreground_age_ms:5001},{plex_audio_media_count:2},
  {plex_audio_movie_count:0},{plex_monitor_enabled:false},{plex_reader_status:"not_foreground"}])
  assert.equal(read({...attrs,...change}).plexHint,"");
assert.equal(read(attrs,"unavailable").plexHint,"");
assert.equal(read(attrs,"idle",115001).plexHint,"");
if(process.env.REPLAY)for(const {attributes,state} of JSON.parse(fs.readFileSync(process.env.REPLAY)))check(attributes,state);
