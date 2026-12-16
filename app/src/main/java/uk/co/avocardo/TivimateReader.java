package uk.co.avocardo;

import android.accessibilityservice.AccessibilityService;
import android.app.UiModeManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.Locale;
import org.json.JSONObject;

/** Opt-in TiviMate-only reader. Never controls the UI, reads notifications, or exports a view tree. */
public final class TivimateReader extends AccessibilityService {
    private static boolean allowedPackage(CharSequence p){return p!=null&&("ar.tvplayer.tv".contentEquals(p)||"ar.tvplayer.mobile".contentEquals(p));}
    private static final String OPT_IN="tivimate_reader_enabled";
    private static final long MAX_AGE=30*60*1000L;
    private static final long MAX_ESTIMATE_AGE=5*60*1000L;
    private static volatile boolean connected=false;
    static boolean readerConnected(){return connected;}
    static boolean captureRequired(SharedPreferences p){return MonitoringPolicy.readerActive(connected,p.getBoolean(OPT_IN,false),p.getBoolean("monitor",true),p.getBoolean("monitor_tivimate",true));}
    private static volatile long scanAttempts=0;
    static long scanAttempts(){return scanAttempts;}
    private static volatile Observation last;
    private static volatile VodObservation vod;
    private static final long VOD_LAST_AGE=60000L;
    static final int DEFAULT_VOD_ESTIMATE_MINUTES=30;
    private static volatile int vodNodes=0,vodLabels=0,vodTimeLabels=0,vodTitleLabels=0,vodSingleTimes=0,vodSlashLabels=0,vodAlignedMatches=0;
    private static volatile boolean vodVisible=false;
    private static volatile long vodInferenceInvalidatedAt=-1;
    private static volatile String vodInferenceBreak="first_observation";
    private static volatile String vodStatus="awaiting_controls";
    private static final class VodObservation {
        final JSONObject fields;
        final long elapsed=SystemClock.elapsedRealtime(),wall=System.currentTimeMillis();
        final String pkg;
        final long changedAt;
        final boolean advancing,stationary,buffering,complete;
        final TivimatePlaybackPolicy.PauseEvidence pauseEvidence;
        VodObservation(JSONObject fields,String pkg,VodObservation prior,boolean priorVisible,boolean buffering,boolean complete){
            this.fields=fields;this.pkg=pkg;this.buffering=buffering;this.complete=complete;
            long p=fields.optLong("position_ms",-1);
            boolean same=prior!=null&&pkg.equals(prior.pkg)&&sameVod(fields,prior.fields);
            long old=same?prior.fields.optLong("position_ms",-1):-1;
            long age=same?elapsed-prior.changedAt:0,delta=p-old;
            long scanGap=same?elapsed-prior.elapsed:-1;
            boolean actualAdvance=!buffering&&complete&&same&&p>=0&&old>=0&&TivimatePlaybackPolicy.actualVodAdvance(delta,scanGap,age,prior.stationary);
            // Require actual successive advancing seconds at approximately normal speed.
            // Repeated identical samples do not renew movement evidence.
            changedAt=same&&p==old?prior.changedAt:elapsed;
            advancing=!buffering&&complete&&same&&p>=0&&old>=0&&(
                actualAdvance
                ||(delta==0&&prior.advancing&&age<=2500L));
            stationary=same&&p>=0&&p==old&&age>=5000L;
            String interruption=prior==null?vodInferenceBreak:!same?"content_changed":!priorVisible?"controls_interrupted":
                !prior.complete?"previous_scan_incomplete":prior.buffering?"previous_buffering":
                prior.elapsed<=vodInferenceInvalidatedAt?"session_interrupted":"none";
            pauseEvidence=TivimatePlaybackPolicy.PauseEvidence.next(prior==null?null:prior.pauseEvidence,interruption,p,old,
                fields.optLong("duration_ms",-1),elapsed,actualAdvance,fields.optString("tivimate_vod_transport_action","none"),
                buffering?"buffering_indicator":!complete?"incomplete_scan":"none");
        }
    }
    private static boolean sameVod(JSONObject a,JSONObject b){
        if(a.optLong("duration_ms",-1)!=b.optLong("duration_ms",-2))return false;
        for(String k:new String[]{"content_type","title","film_title","release_year","series_name","series_year","series_country","season_number","episode_number","episode_title"})
            if(!a.optString(k,"").equals(b.optString(k,"")))return false;
        return true;
    }
    static int vodEstimateMinutes(SharedPreferences p){
        int minutes=p.getInt("tivimate_vod_estimate_minutes",DEFAULT_VOD_ESTIMATE_MINUTES);
        return minutes==0||minutes==5||minutes==15||minutes==30||minutes==60?minutes:DEFAULT_VOD_ESTIMATE_MINUTES;
    }
    private static long vodAgeLimit(VodObservation v,SharedPreferences p){
        if(v==null||!v.advancing||!p.getBoolean("tivimate_vod_hidden_estimate",true))return VOD_LAST_AGE;
        long remaining=v.fields.optLong("remaining_ms",0);
        int minutes=vodEstimateMinutes(p);
        long limit=minutes==0?remaining:minutes*60000L;
        return Math.max(0,Math.min(limit,remaining));
    }
    private static volatile String scanStatus="awaiting_info_bar";
    private static volatile int scannedNodes=0, readableLabels=0, qualityLabels=0;
    private static volatile long scanWall=0,foregroundChecked=0;
    private static volatile boolean tiviForeground=false;
    private static volatile boolean infoBarVisible=false;
    private static volatile String foregroundPackage="";
    private static volatile boolean hiddenLiveLayout=false;
    private static volatile long liveVisibleAt=0;
    private static volatile String liveVisiblePackage="";
    private static volatile boolean guideVisible=false;
    private static volatile String guideSelectionStatus="awaiting_guide";
    private static volatile int guideScanNodes=0,guideScanLabels=0;
    private TivimateEpgSelection.Selection guideCandidate;
    private long guideCandidateAt=0,activationAt=0;
    private Rect activationBounds;
    private int guideViewportLeft,guideViewportTop;
    private boolean activationMatches;
    private void clearGuideCandidate(){guideCandidate=null;guideCandidateAt=0;activationAt=0;activationBounds=null;activationMatches=false;}
    private static void invalidateLiveContext(){hiddenLiveLayout=false;liveVisibleAt=0;liveVisiblePackage="";}
    private final Runnable foregroundPoll=new Runnable(){public void run(){
        if(!enabled())return;
        sample();
        if(enabled())handler.postDelayed(this,5000);
    }};
    private void updateForegroundPoll(){
        handler.removeCallbacks(foregroundPoll);
        if(enabled())handler.postDelayed(foregroundPoll,0);
        else {clearObservation();clearGuideCandidate();cancelScan();}
    }
    private boolean scanPending=false;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable sampleTask=()->{scanPending=false;sample();};
    private void cancelScan(){handler.removeCallbacks(sampleTask);scanPending=false;}
    private long lastScan=0;
    private SharedPreferences prefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceChanged=(p,k)->{
        if("tivimate_vod_reader_enabled".equals(k)&&!p.getBoolean(k,true)){vod=null;vodInferenceBreak="reader_disabled";}
        if(k==null||OPT_IN.equals(k)||"monitor".equals(k)||"monitor_tivimate".equals(k)){
            updateForegroundPoll();
            MediaListener.refreshCapture();
        }
    };
    private static final class Observation {
        final String channel;final long wall,elapsed;
        final JSONObject programme;
        final String zone,source;
        Observation(String channel,JSONObject programme){this(channel,programme,"information_bar");}
        Observation(String channel,JSONObject programme,String source){this.channel=channel;this.programme=programme;this.source=source;wall=System.currentTimeMillis();elapsed=SystemClock.elapsedRealtime();zone=java.time.ZoneId.systemDefault().getId();}

    }
    private static final class Label {
        final String text;final Rect bounds;
        Label(String text,Rect bounds){this.text=text;this.bounds=bounds;}
    }
    static boolean isTv(Context c){
        UiModeManager manager=(UiModeManager)c.getSystemService(Context.UI_MODE_SERVICE);
        return manager!=null&&manager.getCurrentModeType()==Configuration.UI_MODE_TYPE_TELEVISION;
    }
    private boolean enabled(){return prefs!=null&&captureRequired(prefs);}
    static void clearObservation(){invalidateLiveContext();guideVisible=false;guideSelectionStatus="awaiting_guide";guideScanNodes=guideScanLabels=0;last=null;vod=null;vodInferenceBreak="reader_reset";vodNodes=vodLabels=vodTimeLabels=vodTitleLabels=vodSingleTimes=vodSlashLabels=vodAlignedMatches=0;vodVisible=false;vodStatus="awaiting_controls";scanStatus="awaiting_info_bar";scannedNodes=readableLabels=qualityLabels=0;scanWall=0;foregroundChecked=0;tiviForeground=false;infoBarVisible=false;foregroundPackage="";}
    @Override protected void onServiceConnected(){
        super.onServiceConnected();
        if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(preferenceChanged);
        prefs=SecureSettings.open(this);
        prefs.registerOnSharedPreferenceChangeListener(preferenceChanged);
        connected=true;clearObservation();clearGuideCandidate();updateForegroundPoll();MediaListener.refreshCapture();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(!enabled()||event==null||!allowedPackage(event.getPackageName()))return;
        int type=event.getEventType();
        if(guideVisible&&(type==AccessibilityEvent.TYPE_VIEW_CLICKED||type==AccessibilityEvent.TYPE_VIEW_SELECTED)){
            AccessibilityNodeInfo src=event.getSource();
            if(src!=null)try{
                if(allowedPackage(src.getPackageName())&&!src.isPassword()&&!src.isEditable()){
                    Rect bounds=new Rect();src.getBoundsInScreen(bounds);
                    bounds.offset(-guideViewportLeft,-guideViewportTop);
                    activationBounds=bounds;activationAt=SystemClock.elapsedRealtime();
                    activationMatches=guideCandidate!=null&&guideCandidate.cell.matches(bounds.left,bounds.top,bounds.right,bounds.bottom);
                }
            }finally{src.recycle();}
        }
        if(scanPending)return;
        scanPending=true;
        handler.postDelayed(sampleTask,Math.max(150,750-(SystemClock.elapsedRealtime()-lastScan)));
    }
    private void sample(){
        if(!enabled())return;
        scanAttempts++;
        lastScan=SystemClock.elapsedRealtime();
        AccessibilityNodeInfo root=null;
        try{
            root=getRootInActiveWindow();
            foregroundChecked=SystemClock.elapsedRealtime();
            tiviForeground=root!=null&&allowedPackage(root.getPackageName());
            foregroundPackage=tiviForeground?root.getPackageName().toString():"";
            boolean priorVodVisible=vodVisible;
            infoBarVisible=false;vodVisible=false;hiddenLiveLayout=false;
            if(!tiviForeground){
                invalidateLiveContext();guideVisible=false;clearGuideCandidate();guideSelectionStatus="not_foreground";last=null;
                vod=null;vodInferenceBreak="not_foreground";vodStatus="not_foreground";
                if(prefs.getBoolean("tivimate_hidden_bar_estimate",false))last=null;
                scanStatus="awaiting_info_bar";return;
            }
            Rect viewport=new Rect();root.getBoundsInScreen(viewport);
            if(viewport.width()<240||viewport.height()<180){invalidateLiveContext();guideVisible=false;clearGuideCandidate();last=null;vod=null;vodInferenceBreak="unsupported_viewport";scanStatus="unsupported_viewport";return;}
            ArrayList<Label> labels=new ArrayList<>();
            int[] visited={0};
            collect(root,viewport,labels,visited,0,root.getPackageName().toString());
            scannedNodes=visited[0];readableLabels=labels.size();qualityLabels=0;
            for(Label label:labels)if(badge(label.text))qualityLabels++;
            scanWall=System.currentTimeMillis();
            ArrayList<TivimateEpgSelection.Cell> epg=new ArrayList<>();
            int[] epgVisited={0};boolean[] surface={false};
            collectGuide(root,viewport,epg,epgVisited,0,foregroundPackage,false,surface);
            guideScanNodes=epgVisited[0];guideScanLabels=epg.size();
            TivimateEpgSelection.Result guide=TivimateEpgSelection.match(epg,viewport.width(),viewport.height());
            if(guide.guide){
                guideVisible=true;guideViewportLeft=viewport.left;guideViewportTop=viewport.top;invalidateLiveContext();last=null;vod=null;vodInferenceBreak="guide_open";vodStatus="guide_open";
                TivimateEpgSelection.Selection chosen=guide.selection;
                if(chosen!=null){
                    if(guideCandidate!=null&&(!guideCandidate.channel.equals(chosen.channel)||!guideCandidate.title.equals(chosen.title)||!guideCandidate.start.equals(chosen.start)||!guideCandidate.end.equals(chosen.end))){activationMatches=false;activationBounds=null;activationAt=0;}
                    guideCandidate=chosen;guideCandidateAt=foregroundChecked;
                    if(activationBounds!=null&&foregroundChecked-activationAt<=TivimateEpgSelection.HANDOFF_MS)
                        activationMatches=chosen.cell.matches(activationBounds.left,activationBounds.top,activationBounds.right,activationBounds.bottom);
                    guideSelectionStatus=activationMatches?"guide_selection_seen":"guide_focused_programme";
                }else{clearGuideCandidate();guideSelectionStatus="guide_selection_unmatched";}
                scanStatus="guide_open";return;
            }
            boolean guideJustClosed=guideVisible;guideVisible=false;
            // Quality badges also appear in the VOD player, so verify its distinct
            // title + elapsed/duration layout before accepting a live channel.
            boolean vodEnabled=prefs.getBoolean("tivimate_vod_reader_enabled",true);
            ArrayList<Label> controls=new ArrayList<>();
            vodNodes=vodLabels=vodTimeLabels=vodTitleLabels=vodSingleTimes=vodSlashLabels=vodAlignedMatches=0;
            JSONObject fields=null;
            // Only non-sensitive booleans survive the bounded scan; no indicator text is retained.
            boolean[] blockers={false,false}; // visible buffering, incomplete traversal
            if(vodEnabled){
                int[] count={0};collectVod(root,viewport,controls,count,0,root.getPackageName().toString(),blockers);
                vodNodes=count[0];vodLabels=controls.size();
                blockers[1]|=vodNodes>=350||vodLabels>=100;
                fields=detectVod(controls,viewport);
            }
            if(fields!=null){
                invalidateLiveContext();clearGuideCandidate();guideSelectionStatus="vod_open";
                vod=new VodObservation(fields,root.getPackageName().toString(),vod,priorVodVisible,blockers[0],!blockers[1]);
                vodInferenceBreak=vod.pauseEvidence.lastReset;
                vodVisible=true;last=null;vodStatus="controls_observed";scanStatus="vod_observed";return;
            }
            String channel=detect(labels,viewport);
            if(channel!=null){
                JSONObject p=programme(labels,viewport,channel);
                // If a year/episode-labelled candidate has VOD timing evidence but
                // no live schedule range, do not misrepresent it as a live channel.
                boolean suspectVod=TivimatePlaybackPolicy.rejectSuspectLive(vodTitle(channel),p.has("tivimate_programme_duration_ms"));
                if(suspectVod){
                    invalidateLiveContext();last=null;vod=null;vodInferenceBreak="layout_unverified";vodStatus="vod_layout_unverified";scanStatus="vod_layout_unverified";return;
                }
                vod=null;vodInferenceBreak="live_tv";vodStatus="live_tv";infoBarVisible=true;
                liveVisibleAt=foregroundChecked;liveVisiblePackage=foregroundPackage;
                Observation prior=last;
                retainMatchingDescription(prior,channel,p);
                clearGuideCandidate();guideSelectionStatus="information_bar";
                if(prior==null||!"information_bar".equals(prior.source)||!prior.channel.equals(channel)||!prior.programme.toString().equals(p.toString()))last=new Observation(channel,p);
                scanStatus="channel_observed";
            }else{
                scanStatus=labels.isEmpty()?"no_visible_labels":"info_bar_not_matched";
                // Empty, uncapped scans can retain a recent channel candidate, never prove playback.
                boolean complete=visited[0]<350&&labels.size()<100&&(!vodEnabled||vodNodes<350&&!blockers[1]);
                boolean benign=true;for(Label label:labels)if(!badge(label.text)&&!label.text.matches("(?i)(live|now|\\d{1,2}:\\d{2})")){benign=false;break;}
                hiddenLiveLayout=complete&&!blockers[0]&&controls.isEmpty()&&(labels.isEmpty()||(surface[0]&&benign));
                if(guideJustClosed){
                    if(guideCandidate!=null&&TivimateEpgSelection.handoff(false,hiddenLiveLayout&&epgVisited[0]<500&&epg.size()<160,activationMatches,guideCandidateAt,activationAt,foregroundChecked)){
                        Observation selected=fromGuide(guideCandidate);
                        if(selected!=null){last=selected;liveVisibleAt=foregroundChecked;liveVisiblePackage=foregroundPackage;guideSelectionStatus="guide_to_player_candidate";scanStatus="guide_to_player_candidate";}
                        else guideSelectionStatus="guide_slot_not_current";
                    }else guideSelectionStatus="guide_closed_without_verified_selection";
                    clearGuideCandidate();
                }
                if(!hiddenLiveLayout||!foregroundPackage.equals(liveVisiblePackage)){invalidateLiveContext();last=null;}
                if(vodEnabled){
                    vodInferenceBreak=blockers[0]?"buffering_indicator":blockers[1]?"incomplete_scan":"controls_interrupted";
                    if(blockers[0]||blockers[1]||!controls.isEmpty()||!labels.isEmpty()||vod==null||!vod.pkg.equals(root.getPackageName().toString())||SystemClock.elapsedRealtime()-vod.elapsed>=vodAgeLimit(vod,prefs))vod=null;
                    vodStatus=blockers[0]?"buffering_indicator_visible":blockers[1]?"incomplete_scan":vod!=null?(vod.advancing&&prefs.getBoolean("tivimate_vod_hidden_estimate",true)?"estimated_controls_hidden":"last_observation_controls_hidden"):controls.isEmpty()?"no_accessible_controls":vodTimeLabels==0?"timing_not_matched":"title_or_layout_not_matched";
                }else{vod=null;vodInferenceBreak="reader_disabled";vodStatus="disabled";}
            }
        }catch(Exception ignored){invalidateLiveContext();guideVisible=false;clearGuideCandidate();last=null;tiviForeground=false;infoBarVisible=false;foregroundPackage="";vod=null;vodStatus="scan_error";vodInferenceBreak="scan_error";scanStatus="scan_error";}finally{if(root!=null)root.recycle();}
    }
    private static void collectGuide(AccessibilityNodeInfo node,Rect screen,ArrayList<TivimateEpgSelection.Cell> cells,int[] visited,int depth,String pkg,boolean inheritedFocus,boolean[] surface){
        if(node==null||depth>25||visited[0]++>=500||cells.size()>=160)return;
        if(node.getPackageName()==null||!pkg.contentEquals(node.getPackageName())||node.isPassword()||node.isEditable())return;
        String cls=node.getClassName()==null?"":node.getClassName().toString();
        if(cls.contains("EditText")||cls.contains("WebView"))return;
        Rect r=new Rect();node.getBoundsInScreen(r);
        boolean visible=node.isVisibleToUser()&&r.width()>0&&r.height()>0&&Rect.intersects(r,screen);
        if(visible&&(cls.contains("SurfaceView")||cls.contains("TextureView"))&&r.width()>=screen.width()*0.8&&r.height()>=screen.height()*0.8)surface[0]=true;
        boolean focus=node.isFocused()||inheritedFocus;
        if(visible){
            CharSequence raw=node.getText();
            if((raw==null||raw.length()==0)&&node.getChildCount()==0)raw=node.getContentDescription();
            if(raw!=null&&raw.length()<=1200){
                String text=raw.toString().replaceAll("[\\r\\n\\t]+"," ").trim();
                if(TivimateEpgSelection.safeText(text)||text.matches("[0-9:–—−\\- ]{5,24}"))
                    cells.add(new TivimateEpgSelection.Cell(text,r.left-screen.left,r.top-screen.top,r.right-screen.left,r.bottom-screen.top,focus));
            }
        }
        boolean childFocus=focus&&r.width()<screen.width()*0.65&&r.height()<screen.height()*0.20;
        for(int i=0;i<node.getChildCount()&&visited[0]<500&&cells.size()<160;i++){
            AccessibilityNodeInfo child=node.getChild(i);
            if(child!=null)try{collectGuide(child,screen,cells,visited,depth+1,pkg,childFocus,surface);}finally{child.recycle();}
        }
    }
    private static Observation fromGuide(TivimateEpgSelection.Selection selection){
        try{
            long[] timing=TivimateEpgSelection.currentTiming(selection.start,selection.end,System.currentTimeMillis(),java.time.ZoneId.systemDefault());
            if(timing==null)return null;
            JSONObject p=new JSONObject().put("tivimate_programme_title",selection.title).put("tivimate_programme_start",selection.start).put("tivimate_programme_end",selection.end)
                .put("tivimate_programme_duration_ms",timing[0]).put("tivimate_programme_remaining_ms",timing[1]).put("tivimate_programme_position_ms",timing[0]-timing[1]);
            if(!selection.description.isEmpty())p.put("tivimate_programme_description",selection.description).put("tivimate_programme_description_source","TiviMate EPG selection");
            return new Observation(selection.channel,p,"epg_selection");
        }catch(Exception e){return null;}
    }
    private static void retainMatchingDescription(Observation prior,String channel,JSONObject p){
        if(prior==null||!prior.channel.equals(channel))return;
        try{
            for(String k:new String[]{"tivimate_programme_title","tivimate_programme_start","tivimate_programme_end"})
                if(p.optString(k).isEmpty()||!p.optString(k).equals(prior.programme.optString(k)))return;
            if(!p.has("tivimate_programme_description")&&prior.programme.has("tivimate_programme_description"))
                p.put("tivimate_programme_description",prior.programme.get("tivimate_programme_description"))
                    .put("tivimate_programme_description_source",prior.programme.optString("tivimate_programme_description_source","Previous matching TiviMate observation"));
        }catch(Exception ignored){}
    }
    private static void collect(AccessibilityNodeInfo node,Rect screen,ArrayList<Label> labels,int[] visited,int depth,String packageName){
        if(node==null||depth>25||visited[0]++>=350||labels.size()>=100)return;
        if(node.getPackageName()==null||!packageName.contentEquals(node.getPackageName())||node.isPassword()||node.isEditable())return;
        String cls=node.getClassName()==null?"":node.getClassName().toString();
        if(cls.contains("EditText")||cls.contains("WebView"))return;
        Rect r=new Rect();node.getBoundsInScreen(r);
        if(node.isVisibleToUser()&&r.width()>0&&r.height()>0&&r.centerY()>=screen.top+screen.height()/2&&Rect.intersects(r,screen)){
            CharSequence t=node.getText();
            if((t==null||t.toString().trim().isEmpty())&&node.getChildCount()==0)t=node.getContentDescription();
            if(t!=null&&t.length()<=1200){
                String s=t.toString().replaceAll("[\\r\\n\\t]+"," ").trim();
                if(!s.isEmpty()&&!s.matches("(?is).*(https?://|rtsp://|://|www\\.|@|password|username|credential|token|playlist url|server url|api.?key|authorization|bearer\\s).*")&&!s.matches(".*[\\p{Cntrl}].*"))
                    {boolean duplicate=false;for(Label existing:labels)if(existing.text.equals(s)&&existing.bounds.equals(r)){duplicate=true;break;}if(!duplicate)labels.add(new Label(s,new Rect(r)));}
            }
        }
        for(int i=0;i<node.getChildCount()&&visited[0]<350&&labels.size()<100;i++){
            AccessibilityNodeInfo child=node.getChild(i);
            if(child!=null)try{collect(child,screen,labels,visited,depth+1,packageName);}finally{child.recycle();}
        }
    }
    private static boolean badge(String text){
        String s=text.trim().toUpperCase(Locale.ROOT);
        return s.matches("(?:\\d{2,3}(?:[.,]\\d+)?\\s*FPS|(?:\\d{3,4}[PI]|\\d{3,4}\\s*[X×]\\s*\\d{3,4}|4K|8K|UHD|FHD|HD|SD)|STEREO|MONO|DOLBY(?:\\s+DIGITAL(?:\\s+PLUS)?)?|[257]\\.[01]|HEVC|H\\.26[45]|HDR(?:10\\+?)?|HLG|AAC|AC3|EAC3)");
    }
    private static boolean strongBadge(String text){return text.toUpperCase(Locale.ROOT).matches("\\d{2,3}(?:[.,]\\d+)?\\s*FPS|STEREO|MONO|(?:\\d{3,4}[PI]|\\d{3,4}\\s*[X×]\\s*\\d{3,4})");}
    private static boolean candidate(String s){
        if(s.length()<2||s.length()>120||!s.matches(".*\\p{L}.*")||badge(s))return false;
        return !s.matches("(?i)(live|now|next|no information|no program(?:me)? information|settings|search|tv guide|channels|favorites|favourites|back|menu|play|pause|stop|record|info|audio|subtitles|catch.up|history|all channels|loading|error|\\d{1,2}:\\d{2}.*)");
    }
    /** Match the visible channel immediately left of a row of quality badges.
     * Programme times and elapsed-duration labels are not channel candidates. */
    private static String detect(ArrayList<Label> labels,Rect screen){
        String found=null;int tolerance=Math.max(8,screen.height()/40);
        for(Label anchor:labels){
            if(!strongBadge(anchor.text))continue;
            int left=anchor.bounds.left,count=0;
            java.util.HashSet<String> distinct=new java.util.HashSet<>();
            for(Label x:labels)if(badge(x.text)&&Math.abs(x.bounds.centerY()-anchor.bounds.centerY())<=tolerance){
                left=Math.min(left,x.bounds.left);
                if(distinct.add(x.text.toUpperCase(Locale.ROOT)))count++;
            }
            if(count<2)continue;
            Label chosen=null;
            for(Label x:labels){
                if(!candidate(x.text)||x.bounds.right>left+tolerance/2||Math.abs(x.bounds.centerY()-anchor.bounds.centerY())>tolerance)continue;
                if(x.text.matches("(?i).*(\\d{1,2}:\\d{2}|\\b\\d+\\s*(?:min(?:ute)?s?|hrs?|hours?)\\b).*"))continue;
                if(left-x.bounds.right>screen.width()/5)continue;
                if(chosen==null||x.bounds.right>chosen.bounds.right)chosen=x;
            }
            if(chosen==null)continue;
            for(Label x:labels){
                if(x==chosen||!candidate(x.text)||x.text.equals(chosen.text))continue;
                if(x.text.matches("(?i).*(\\d{1,2}:\\d{2}|\\b\\d+\\s*(?:min(?:ute)?s?|hrs?|hours?)\\b).*"))continue;
                if(Math.abs(x.bounds.centerY()-anchor.bounds.centerY())<=tolerance&&Math.abs(x.bounds.right-chosen.bounds.right)<=tolerance&&x.bounds.right<=left+tolerance/2)return null;
            }
            String channel=chosen.text.replaceFirst("^\\d{1,5}\\s+(?=\\p{L})","").trim();
            if(!candidate(channel))continue;
            if(found!=null&&!found.equals(channel))return null;
            found=channel;
        }
        return found;
    }

    private static final java.util.regex.Pattern RANGE=java.util.regex.Pattern.compile("^\\s*([01]?\\d|2[0-3]):([0-5]\\d)\\s*[–—−-]\\s*([01]?\\d|2[0-3]):([0-5]\\d)(?:\\s+(.+))?\\s*$");
    private static final java.util.regex.Pattern LEFT=java.util.regex.Pattern.compile("^\\s*(\\d{1,4})\\s*min(?:ute)?s?\\s*$",java.util.regex.Pattern.CASE_INSENSITIVE);
    private static String clock(java.util.regex.Matcher m,int i){return String.format(Locale.ROOT,"%02d:%02d",Integer.parseInt(m.group(i)),Integer.parseInt(m.group(i+1)));}
    private static int minutes(String s){return Integer.parseInt(s.substring(0,2))*60+Integer.parseInt(s.substring(3));}
    private static boolean programText(String s){return candidate(s)&&!RANGE.matcher(s).matches()&&!LEFT.matcher(s).matches()&&!s.matches("(?i)^\\d+\\s+.*");}
    private static int distance(int a,int b){return Math.abs(a-b);}
    private static JSONObject programme(ArrayList<Label> labels,Rect screen,String channel){
        JSONObject out=new JSONObject();
        try{
            // Only inspect labels geometrically associated with the already matched channel.
            Label ch=null;
            for(Label l:labels)if(l.text.replaceFirst("^\\d{1,5}\\s+(?=\\p{L})","").trim().equals(channel)){
                if(ch!=null&&!ch.bounds.equals(l.bounds))return out;
                ch=l;
            }
            if(ch==null)return out;
            int tol=Math.max(8,screen.height()/40),band=Math.max(tol*2,screen.height()/8);
            java.util.regex.Matcher channelNumber=java.util.regex.Pattern.compile("^(\\d{1,5})\\s+(?=\\p{L})").matcher(ch.text);
            if(channelNumber.find())out.put("tivimate_channel_number",Integer.parseInt(channelNumber.group(1)));
            else {
                // A standalone number must be immediately to the left of the matched channel,
                // on its row, with no intervening nonnumeric label.
                Label number=null;boolean ambiguousNumber=false;
                for(Label l:labels){
                    if(!l.text.matches("\\d{1,5}")||distance(l.bounds.centerY(),ch.bounds.centerY())>tol||l.bounds.right>ch.bounds.left||ch.bounds.left-l.bounds.right>Math.max(tol*3,screen.width()/20))continue;
                    boolean intervening=false;
                    for(Label x:labels)if(x!=l&&x!=ch&&distance(x.bounds.centerY(),ch.bounds.centerY())<=tol&&x.bounds.left>=l.bounds.right&&x.bounds.right<=ch.bounds.left&&!x.text.equals(l.text)){intervening=true;break;}
                    if(intervening)continue;
                    if(number!=null&&!number.text.equals(l.text))ambiguousNumber=true;
                    number=l;
                }
                if(number!=null&&!ambiguousNumber)out.put("tivimate_channel_number",Integer.parseInt(number.text));
            }
            Label timing=null;String start=null,end=null;
            Integer left=null;boolean leftConflict=false;
            for(Label l:labels){
                if(distance(l.bounds.centerY(),ch.bounds.centerY())>tol||l.bounds.right>ch.bounds.left+tol)continue;
                java.util.regex.Matcher m=RANGE.matcher(l.text);
                if(m.matches()&&m.group(5)==null){
                    String a=clock(m,1),b=clock(m,3);
                    if(timing!=null&&(!a.equals(start)||!b.equals(end)))return out;
                    timing=l;start=a;end=b;
                }
                java.util.regex.Matcher r=LEFT.matcher(l.text);
                if(r.matches()){
                    int n=Integer.parseInt(r.group(1));
                    if(left!=null&&left!=n)leftConflict=true;
                    left=n;
                }
            }
            if(timing==null)return out;
            int duration=(minutes(end)-minutes(start)+1440)%1440;
            if(duration<=0||duration>720)return out;
            out.put("tivimate_programme_start",start);out.put("tivimate_programme_end",end);
            out.put("tivimate_programme_duration_ms",duration*60000L);
            // The overlay's remaining minutes are independent of device time zone.
            if(left!=null&&!leftConflict&&left<=duration){
                out.put("tivimate_programme_remaining_ms",left*60000L);
                out.put("tivimate_programme_position_ms",(duration-left)*60000L);
                out.put("tivimate_programme_progress_pct",Math.round((duration-left)*1000.0/duration)/10.0);
            }
            Label title=null;
            for(Label l:labels){
                int delta=timing.bounds.centerY()-l.bounds.centerY();
                if(delta<=tol/2||delta>band||distance(l.bounds.left,timing.bounds.left)>tol*2||!programText(l.text))continue;
                if(title==null||l.bounds.centerY()>title.bounds.centerY())title=l;
                else if(distance(l.bounds.centerY(),title.bounds.centerY())<=tol&&!l.text.equals(title.text))return out;
            }
            if(title!=null)out.put("tivimate_programme_title",title.text);
            Label next=null;String nextTitle=null;
            for(Label l:labels){
                int delta=l.bounds.centerY()-timing.bounds.centerY();
                if(delta<=tol||delta>band*2||distance(l.bounds.left,timing.bounds.left)>tol*2)continue;
                java.util.regex.Matcher m=RANGE.matcher(l.text);
                if(!m.matches()||!clock(m,1).equals(end))continue;
                if(next!=null&&!next.text.equals(l.text))return out;
                next=l;nextTitle=m.group(5);
            }
            if(next!=null&&nextTitle==null){
                Label n=null;
                for(Label l:labels)if(l.bounds.left>=next.bounds.right-tol&&distance(l.bounds.centerY(),next.bounds.centerY())<=tol&&programText(l.text)){
                    if(n==null||l.bounds.left<n.bounds.left)n=l;
                }
                if(n!=null)nextTitle=n.text;
            }
            if(nextTitle!=null&&programText(nextTitle))out.put("tivimate_next_programme",nextTitle);
            // Descriptions must be a substantial text label aligned beneath the timing row
            // and before the next-programme row; never scan unrelated channel tiles.
            if(next!=null&&title!=null){
                Label desc=null;boolean ambiguous=false;
                for(Label l:labels){
                    if(l.bounds.centerY()<=timing.bounds.centerY()+tol/2||l.bounds.centerY()>=next.bounds.centerY()-tol/2||distance(l.bounds.left,timing.bounds.left)>tol*2)continue;
                    if(l.text.length()<24||l.text.equals(channel)||l.text.equals(title.text)||l.text.equals(nextTitle)||RANGE.matcher(l.text).matches()||LEFT.matcher(l.text).matches()||badge(l.text)||!l.text.matches(".*\\p{L}.*"))continue;
                    if(desc!=null&&!desc.text.equals(l.text))ambiguous=true;
                    desc=l;
                }
                if(desc!=null&&!ambiguous)out.put("tivimate_programme_description",desc.text);
            }
        }catch(Exception ignored){}
        return out;
    }


    // VOD layout is distinct from the live-TV quality-badge row. Keep the existing
    // live collector unchanged. Read only visible, bounded, same-package controls
    // in the lower half; never export labels or view trees.
    private static final java.util.regex.Pattern VOD_TIME=java.util.regex.Pattern.compile("^(\\d{1,3}:\\d{2}(?::\\d{2})?)\\s*/\\s*(\\d{1,3}:\\d{2}(?::\\d{2})?)$");
    private static final java.util.regex.Pattern VOD_SINGLE=java.util.regex.Pattern.compile("^\\d{1,3}:\\d{2}(?::\\d{2})?$");
    private static final java.util.regex.Pattern VOD_YEAR=java.util.regex.Pattern.compile("^(.+?)\\s*[\\(\\[]\\s*(19\\d{2}|20\\d{2})\\s*[\\)\\]]$");
    private static final java.util.regex.Pattern VOD_PART=java.util.regex.Pattern.compile("^/?\\s*(\\d{1,3}:\\d{2}(?::\\d{2})?)\\s*/?$");
    private static final java.util.regex.Pattern VOD_EPISODE=java.util.regex.Pattern.compile("(?i)^(.+?)\\s+(?:[-–—]\\s*)?S(\\d{1,2})\\s*E(\\d{1,3})(?:\\s*[-:–—]\\s*(.+))?$");
    private static final java.util.regex.Pattern SERIES_COUNTRY=java.util.regex.Pattern.compile("(?i)^(.+?)\\s*\\(([A-Z]{2})\\)$");
    private static void episodeFields(JSONObject out,java.util.regex.Matcher episode)throws Exception{
        String series=episode.group(1).trim();
        int year=0;String country="";
        java.util.regex.Matcher region=SERIES_COUNTRY.matcher(series);
        if(region.matches()){
            String code=region.group(2).toUpperCase(Locale.ROOT);
            if(java.util.Arrays.asList(Locale.getISOCountries()).contains(code)){country=code;series=region.group(1).trim();}
        }
        java.util.regex.Matcher date=VOD_YEAR.matcher(series);
        if(date.matches()){year=Integer.parseInt(date.group(2));series=date.group(1).trim();}
        // Also support a country marker preceding the year.
        if(country.isEmpty()){
            region=SERIES_COUNTRY.matcher(series);
            if(region.matches()&&java.util.Arrays.asList(Locale.getISOCountries()).contains(region.group(2).toUpperCase(Locale.ROOT))){
                country=region.group(2).toUpperCase(Locale.ROOT);series=region.group(1).trim();
            }
        }
        if(!candidate(series))throw new IllegalArgumentException("Series title missing");
        int season=Integer.parseInt(episode.group(2)),number=Integer.parseInt(episode.group(3));
        String title=episode.group(4)==null?"":episode.group(4).trim();
        out.put("content_type","episode_candidate").put("series_name",series).put("season_number",season).put("episode_number",number);
        out.put("title",title.isEmpty()?series:title);
        if(!title.isEmpty())out.put("episode_title",title);
        if(year>0)out.put("series_year",year);
        if(!country.isEmpty())out.put("series_country",country);
    }
    private static String vodClean(String s){
        String t=s.trim();
        // Retain the observed film title, including any prefix. Episode parsing is unchanged.
        if(!VOD_EPISODE.matcher(t).matches()&&VOD_YEAR.matcher(t).matches())return t;
        return s.replaceFirst("(?i)^[A-Z]{2,3}\\s+[-–]\\s+","").trim();
    }
    private static boolean vodTitle(String s){String t=vodClean(s);return candidate(t)&&(VOD_YEAR.matcher(t).matches()||VOD_EPISODE.matcher(t).matches());}
    private static void collectVod(AccessibilityNodeInfo node,Rect screen,ArrayList<Label> labels,int[] visited,int depth,String pkg,boolean[] blockers){
        if(node==null)return;
        if(depth>25||visited[0]++>=350||labels.size()>=100){blockers[1]=true;return;}
        if(node.getPackageName()==null||!pkg.contentEquals(node.getPackageName())||node.isPassword()||node.isEditable())return;
        String cls=node.getClassName()==null?"":node.getClassName().toString();
        if(cls.contains("EditText")||cls.contains("WebView"))return;
        Rect r=new Rect();node.getBoundsInScreen(r);
        boolean visible=node.isVisibleToUser()&&r.width()>0&&r.height()>0&&Rect.intersects(r,screen);
        if(visible){
            // Exact visible indicator labels only; a central indeterminate-looking progress widget is a conservative veto.
            boolean central=r.centerX()>=screen.left+screen.width()/4&&r.centerX()<=screen.right-screen.width()/4
                &&r.centerY()>=screen.top+screen.height()/4&&r.centerY()<=screen.bottom-screen.height()/4;
            if(TivimatePlaybackPolicy.bufferingLabel(node.getText())||TivimatePlaybackPolicy.bufferingLabel(node.getContentDescription())
                ||(central&&"android.widget.ProgressBar".equals(cls)&&node.getRangeInfo()==null))blockers[0]=true;
        }
        if(visible&&r.centerY()>=screen.top+screen.height()/2){
            String transport="none";
            if(node.isClickable()){
                transport=TivimatePlaybackPolicy.mergeTransport(TivimatePlaybackPolicy.transportLabel(node.getText()),TivimatePlaybackPolicy.transportLabel(node.getContentDescription()));
            }
            // Android may expose the explicit label on ACTION_CLICK rather than on the node.
            // Read only; never invoke an accessibility action or export a resource ID/raw label.
            for(AccessibilityNodeInfo.AccessibilityAction a:node.getActionList()){
                if(a.getId()==AccessibilityNodeInfo.ACTION_CLICK)
                    transport=TivimatePlaybackPolicy.mergeTransport(transport,TivimatePlaybackPolicy.transportLabel(a.getLabel()));
            }
            if(!"none".equals(transport)&&labels.size()<100){
                boolean duplicate=false;for(Label l:labels)if(l.text.equals(transport)&&l.bounds.equals(r)){duplicate=true;break;}
                if(!duplicate)labels.add(new Label(transport,new Rect(r)));
            }
            CharSequence[] values={node.getText(),node.getContentDescription()};
            for(CharSequence raw:values)if(raw!=null&&raw.length()<=160){
                String s=raw.toString().replaceAll("[\\r\\n\\t\\p{Zs}]+"," ").replaceAll("[\\u200E\\u200F\\u061C\\u202A-\\u202E\\u2066-\\u2069]","").replace('／','/').replace('∕','/').trim();
                if(s.matches("(?is).*(https?://|rtsp://|://|www\\.|@|password|username|credential|token|playlist url|server url|api.?key|authorization|bearer\\s).*")||s.matches(".*[\\p{Cntrl}].*"))continue;
                // Transport labels are collected separately as an allowlisted enum.
                if(!VOD_TIME.matcher(s).matches()&&!VOD_PART.matcher(s).matches()&&!s.equals("/")&&!vodTitle(s))continue;
                boolean duplicate=false;for(Label l:labels)if(l.text.equals(s)&&l.bounds.equals(r)){duplicate=true;break;}
                if(!duplicate&&labels.size()<100)labels.add(new Label(s,new Rect(r)));
            }
        }
        for(int i=0;i<node.getChildCount()&&visited[0]<350&&labels.size()<100;i++){
            AccessibilityNodeInfo child=node.getChild(i);
            if(child!=null)try{collectVod(child,screen,labels,visited,depth+1,pkg,blockers);}finally{child.recycle();}
        }
    }
    private static long vodMillis(String s){
        try{String[] parts=s.split(":");long sec=0;for(int i=0;i<parts.length;i++){int n=Integer.parseInt(parts[i]);if(i>0&&n>=60)return -1;sec=sec*60+n;}return sec*1000L;}catch(Exception e){return -1;}
    }
    private static final class VodMatch {
        final String name,transportAction;final long position,duration;
        VodMatch(String name,long position,long duration,String transportAction){this.name=name;this.position=position;this.duration=duration;this.transportAction=transportAction;}
        boolean same(VodMatch other){return name.equals(other.name)&&position==other.position&&duration==other.duration;}
    }
    private static VodMatch alignedVodTitle(ArrayList<Label> labels,Rect screen,Label time,long p,long d){
        if(p<0||d<60000L||d>12*3600000L||p>d)return null;
        // Screenshot shows the time row at the lower left, with the VOD title above it.
        if(time.bounds.centerY()<screen.top+screen.height()*2/3||time.bounds.left>screen.left+screen.width()/3)return null;
        int tol=Math.max(8,screen.height()/40);String name=null;
        for(Label l:labels){
            int dy=time.bounds.centerY()-l.bounds.centerY();
            if(!vodTitle(l.text)||dy<=tol/2||dy>screen.height()/3||Math.abs(l.bounds.left-time.bounds.left)>Math.max(tol*3,screen.width()/12))continue;
            String candidate=vodClean(l.text);
            if(name!=null&&!name.equals(candidate))return null;
            name=candidate;
        }
        String action="none";Rect actionBounds=null;
        for(Label l:labels){
            if(!("play".equals(l.text)||"pause".equals(l.text)||"ambiguous".equals(l.text))
                ||l.bounds.centerY()<screen.top+screen.height()/2
                ||Math.abs(l.bounds.centerY()-time.bounds.centerY())>screen.height()/3)continue;
            if(actionBounds!=null&&(!action.equals(l.text)||!actionBounds.equals(l.bounds))){action="ambiguous";break;}
            action=l.text;actionBounds=l.bounds;
            if("ambiguous".equals(action))break;
        }
        return name==null?null:new VodMatch(name,p,d,action);
    }
    private static JSONObject detectVod(ArrayList<Label> labels,Rect screen){
        try{
            ArrayList<VodMatch> matches=new ArrayList<>();
            ArrayList<Label> parts=new ArrayList<>();
            int tol=Math.max(8,screen.height()/40);
            for(Label l:labels){
                if(vodTitle(l.text))vodTitleLabels++;
                if(l.text.equals("/"))vodSlashLabels++;
                java.util.regex.Matcher m=VOD_TIME.matcher(l.text);
                if(m.matches()){
                    vodTimeLabels++;
                    VodMatch hit=alignedVodTitle(labels,screen,l,vodMillis(m.group(1)),vodMillis(m.group(2)));
                    if(hit!=null)matches.add(hit);
                }else if(VOD_PART.matcher(l.text).matches()){parts.add(l);vodSingleTimes++;}
            }
            // Some Android nodes expose "00:00", "/ 1:27:19" or "00:00 /",
            // while other versions expose two plain clocks with an unlabelled slash.
            // Match only adjacent left-to-right values on the same lower playback row,
            // with a unique year/episode-labelled title above. No clock guessing.
            for(Label a:parts)for(Label b:parts){
                if(a==b||a.bounds.centerX()>=b.bounds.centerX()||Math.abs(a.bounds.centerY()-b.bounds.centerY())>tol)continue;
                if(a.text.startsWith("/")||b.text.endsWith("/"))continue;
                int gap=b.bounds.left-a.bounds.right;
                if(gap< -tol||gap>Math.max(tol*3,screen.width()/12)||b.bounds.right>screen.left+screen.width()/2)continue;
                boolean intervening=false;
                for(Label mid:parts)if(mid!=a&&mid!=b&&Math.abs(mid.bounds.centerY()-a.bounds.centerY())<=tol&&mid.bounds.centerX()>a.bounds.centerX()&&mid.bounds.centerX()<b.bounds.centerX()&&!mid.text.equals(a.text)&&!mid.text.equals(b.text)){intervening=true;break;}
                if(intervening)continue;
                java.util.regex.Matcher ma=VOD_PART.matcher(a.text),mb=VOD_PART.matcher(b.text);
                if(!ma.matches()||!mb.matches())continue;
                long p=vodMillis(ma.group(1)),d=vodMillis(mb.group(1));
                if(p<0||d<60000L||d>12*3600000L||p>d)continue;
                vodTimeLabels++;
                VodMatch hit=alignedVodTitle(labels,screen,a,p,d);
                if(hit!=null)matches.add(hit);
            }
            vodAlignedMatches=matches.size();
            if(matches.isEmpty())return null;
            VodMatch hit=matches.get(0);
            String transportAction=hit.transportAction;
            for(VodMatch other:matches){
                if(!hit.same(other))return null;
                if(!transportAction.equals(other.transportAction))transportAction="ambiguous";
            }
            String name=hit.name;long pos=hit.position,duration=hit.duration;
            JSONObject out=new JSONObject().put("title",name).put("duration_ms",duration).put("position_ms",pos).put("remaining_ms",duration-pos).put("progress_pct",Math.round(1000.0*pos/duration)/10.0);
            java.util.regex.Matcher episode=VOD_EPISODE.matcher(name),film=VOD_YEAR.matcher(name);
            if(episode.matches()){
                episodeFields(out,episode);
            }else if(film.matches()){
                out.put("content_type","film_candidate").put("title",film.group(1).trim()).put("film_title",film.group(1).trim()).put("release_year",Integer.parseInt(film.group(2)));
            }else return null;
            out.put("tivimate_vod_transport_action",transportAction);
            return out;
        }catch(Exception e){return null;}
    }

    static void appendObservation(JSONObject state,Context c,SharedPreferences prefs){
        try{
            TivimateRefresh.append(c,state);
            if(!prefs.getBoolean("monitor_tivimate",true)){last=null;state.put("tivimate_reader_status","app_disabled");return;}
            boolean opt=prefs.getBoolean(OPT_IN,false);
            Observation seen=last;
            if(!opt||!connected||!prefs.getBoolean("monitor",true)){
                last=null;state.put("tivimate_reader_status",opt?"permission_required":"disabled");return;
            }
            if(scanWall>0){state.put("tivimate_scan_nodes",scannedNodes);state.put("tivimate_scan_labels",readableLabels);state.put("tivimate_scan_badges",qualityLabels);state.put("tivimate_scan_at",java.time.Instant.ofEpochMilli(scanWall).toString());}
            state.put("tivimate_epg_selection_status",guideSelectionStatus).put("tivimate_epg_scan_nodes",guideScanNodes).put("tivimate_epg_scan_labels",guideScanLabels);
            state.put("tivimate_vod_status",prefs.getBoolean("tivimate_vod_reader_enabled",true)?vodStatus:"disabled");
            state.put("tivimate_vod_scan_nodes",vodNodes).put("tivimate_vod_scan_labels",vodLabels).put("tivimate_vod_timing_labels",vodTimeLabels).put("tivimate_vod_title_labels",vodTitleLabels).put("tivimate_vod_single_times",vodSingleTimes).put("tivimate_vod_slash_labels",vodSlashLabels).put("tivimate_vod_aligned_matches",vodAlignedMatches);
            // Do not carry fallback pause history across native or competing media sessions.
            if(state.optInt("session_count",0)>0){vodInferenceInvalidatedAt=SystemClock.elapsedRealtime();vodInferenceBreak="session_interrupted";}
            if(TivimatePlaybackPolicy.competingSession(state.optInt("session_count",0),state.optString("app"))){
                state.put("tivimate_reader_status","other_media_session");return;
            }
            VodObservation v=vod;
            if(prefs.getBoolean("tivimate_vod_reader_enabled",true)&&v!=null&&tiviForeground&&foregroundChecked>0&&SystemClock.elapsedRealtime()-foregroundChecked<=12000L&&SystemClock.elapsedRealtime()-v.elapsed<(vodVisible?10000L:vodAgeLimit(v,prefs))){
                boolean estimate=state.optInt("session_count",0)==0&&!vodVisible&&v.advancing&&prefs.getBoolean("tivimate_vod_hidden_estimate",true);
                state.put("tivimate_reader_status",vodVisible?"vod_observed":estimate?"vod_progress_estimated":"last_vod_observed").put("tivimate_mode","vod").put("tivimate_vod_observed_at",java.time.Instant.ofEpochMilli(v.wall).toString());
                state.put("tivimate_vod_motion_evidence",v.advancing?"advancing_at_last_observation":v.stationary?"stationary_at_last_observation":"not_confirmed");
                state.put("tivimate_vod_estimate_limit_minutes",vodEstimateMinutes(prefs));
                state.put("tivimate_vod_estimate_until_end",vodEstimateMinutes(prefs)==0);
                if(state.optInt("session_count",0)==0||"TiviMate".equals(state.optString("app"))){
                    boolean hasSession=state.optInt("session_count",0)>0;
                    java.util.Iterator<String> keys=v.fields.keys();
                    while(keys.hasNext()){
                        String k=keys.next();
                        // Android media-session transport values take precedence even when unknown.
                        if(hasSession&&("duration_ms".equals(k)||"position_ms".equals(k)||"remaining_ms".equals(k)||"progress_pct".equals(k)))continue;
                        state.put(k,v.fields.get(k));
                    }
                    boolean noSession=state.optInt("session_count",0)==0;
                    if(noSession){
                        boolean inferredPause=vodVisible&&v.elapsed>vodInferenceInvalidatedAt&&v.pauseEvidence.inferred();
                        String playback=TivimatePlaybackPolicy.vodState(vodVisible,v.advancing,v.stationary,v.fields.optString("tivimate_vod_transport_action","none"),v.fields.optLong("position_ms",-1),v.fields.optLong("duration_ms",-1),v.buffering||!v.complete,inferredPause);
                        String evidence=TivimatePlaybackPolicy.vodEvidence(vodVisible,estimate,playback,v.buffering,!v.complete,inferredPause);
                        state.put("state",playback).put("tivimate_playback_evidence",evidence)
                            .put("tivimate_playback_confidence",TivimatePlaybackPolicy.vodConfidence(evidence));
                        if(vodVisible){
                            boolean current=v.elapsed>vodInferenceInvalidatedAt;
                            state.put("tivimate_vod_stationary_ms",current?v.pauseEvidence.stationaryMillis():0)
                                .put("tivimate_vod_stationary_samples",current?v.pauseEvidence.stationarySamples:0)
                                .put("tivimate_vod_buffering_evidence",v.buffering?"visible_indicator":v.complete?"not_observed":"scan_incomplete")
                                .put("tivimate_vod_pause_armed",current&&v.pauseEvidence.armed)
                                .put("tivimate_vod_sample_interval_ms",v.pauseEvidence.intervalMs)
                                .put("tivimate_vod_pause_reason",current?v.pauseEvidence.reason:"session_interrupted")
                                .put("tivimate_vod_pause_last_reset",current?v.pauseEvidence.lastReset:"session_interrupted");
                        }
                    }else state.put("tivimate_playback_evidence","android_media_session").put("tivimate_playback_confidence","native_session");
                    state.put("app","TiviMate").put("package",v.pkg).put("metadata_status",vodVisible?"vod_controls_observed":"vod_last_observation").put("tivimate_vod_progress_status",!noSession?"android_media_session":vodVisible?"observed_seconds":estimate?"estimated_hidden_controls":"last_observed_not_live");
                    state.put("tivimate_vod_observed_position_ms",v.fields.optLong("position_ms",-1));
                    if(estimate){
                        long duration=v.fields.optLong("duration_ms",0),observed=v.fields.optLong("position_ms",0);
                        long delta=(Math.max(0,SystemClock.elapsedRealtime()-v.elapsed)/1000L)*1000L;
                        long position=Math.min(duration,observed+delta);
                        state.put("position_ms",position).put("remaining_ms",duration-position).put("progress_pct",Math.round(1000.0*position/duration)/10.0);
                    }
                }
                return;
            }
            if(guideVisible||seen==null){state.put("tivimate_reader_status",scanStatus);return;}
            if(SystemClock.elapsedRealtime()-seen.elapsed>MAX_AGE){last=null;state.put("tivimate_reader_status","observation_expired");return;}
            long now=SystemClock.elapsedRealtime();
            boolean fresh=LiveTvPolicy.foregroundFresh(tiviForeground,foregroundChecked,now);
            boolean visible=LiveTvPolicy.visibleLive(tiviForeground,foregroundChecked,now,infoBarVisible,seen.channel!=null&&!seen.channel.isEmpty()&&allowedPackage(foregroundPackage));
            boolean extended=prefs.getBoolean("tivimate_hidden_bar_estimate",false)&&fresh;
            boolean hidden=TivimatePlaybackPolicy.hiddenLive(fresh,hiddenLiveLayout,liveVisiblePackage,foregroundPackage,liveVisibleAt,now,extended?MAX_AGE:TivimatePlaybackPolicy.LIVE_DEFAULT_MAX_AGE);
            long seenAge=Math.max(0,now-seen.elapsed),seenRemaining=seen.programme.optLong("tivimate_programme_remaining_ms",-1);
            if(!visible&&(!hidden||(seenRemaining>=0&&seenAge>=seenRemaining))){state.put("tivimate_reader_status","hidden_programme_unverified_or_ended");return;}
            state.put("tivimate_programme_observation_source",seen.source);
            state.put("tivimate_foreground_status",fresh?"tivimate_foreground":"not_verified");
            state.put("tivimate_info_bar_status",fresh?(infoBarVisible?"visible":"hidden_or_unrecognised"):"not_verified");
            state.put("tivimate_reader_status",visible?"channel_observed":hidden?"last_channel_estimated":"last_channel_observed");
            if(visible||hidden)state.put("tivimate_mode","live_tv");
            state.put("tivimate_live_evidence",visible?"visible_live_channel":hidden?("epg_selection".equals(seen.source)?"epg_selection_candidate":"hidden_player_candidate"):"last_observed_only");
            state.put("tivimate_last_channel",seen.channel);
            // No media-session playback evidence: report the observed app/channel, not "playing".
            // Hidden layout may retain channel identity as a candidate, not confirmed playback.
            if(LiveTvPolicy.promote(visible,state.optInt("session_count",0),state.optString("app"),state.optString("state"))){
                state.put("app","TiviMate").put("package",foregroundPackage).put("state","unknown")
                    .put("content_type","live_tv").put("title",seen.channel).put("metadata_status","live_channel_observed");
                state.put("channel_name",seen.channel).put("tivimate_playback_evidence","visible_channel_not_playback");
            }else if(LiveTvPolicy.promote(hidden,state.optInt("session_count",0),state.optString("app"),state.optString("state"))){
                state.put("app","TiviMate").put("package",foregroundPackage).put("state","unknown")
                    .put("content_type","live_tv").put("title",seen.channel).put("channel_name",seen.channel)
                    .put("metadata_status","live_channel_last_observation").put("tivimate_playback_evidence","hidden_channel_not_playback");
            }
            String observedCountry=TivimateGuide.splitCountry(seen.channel)[0];
            if(!observedCountry.isEmpty())state.put("tivimate_channel_country",observedCountry);
            state.put("tivimate_observed_at",java.time.Instant.ofEpochMilli(seen.wall).toString());
            java.util.Iterator<String> keys=seen.programme.keys();
            while(keys.hasNext()){String key=keys.next();state.put(key,seen.programme.get(key));}
            if(visible||hidden){
                TivimateGuide.enrich(state,c,prefs,seen.channel,seen.wall,seen.programme);
                ChannelLogos.append(state,c,prefs,seen.channel);
                if(!"epg_selection".equals(seen.source)||"verified_xmltv".equals(state.optString("tivimate_programme_clock_source")))TivimateClock.append(state,seen.programme,seen.wall,seen.zone,prefs);
            }else{
                // Preserve the historical channel/programme, but stop active estimates.
                state.remove("tivimate_programme_remaining_ms");
                state.remove("tivimate_programme_position_ms");
                state.remove("tivimate_programme_progress_pct");
                state.put("tivimate_programme_progress_status","last_observed_not_live");
                return;
            }
            // Only estimate from an explicitly observed remaining-minute value. Monotonic time
            // avoids device clock/time-zone jumps. Do not assume the channel is still playing.
            long age=Math.max(0,SystemClock.elapsedRealtime()-seen.elapsed);
            long duration=seen.programme.optLong("tivimate_programme_duration_ms",-1);
            long observedRemaining=seen.programme.optLong("tivimate_programme_remaining_ms",-1);
            if(duration>0&&observedRemaining>=0&&observedRemaining<=duration){
                state.put("tivimate_programme_observed_remaining_ms",observedRemaining);
                if(age>=observedRemaining||age>(extended?MAX_AGE:MAX_ESTIMATE_AGE)){
                    state.remove("tivimate_programme_remaining_ms");
                    state.remove("tivimate_programme_position_ms");
                    state.remove("tivimate_programme_progress_pct");
                    state.put("tivimate_programme_progress_status",age>=observedRemaining?"estimated_end_reached":"observation_stale");
                }else{
                    // Quantize to 10 seconds; source itself is only minute-resolution.
                    long delta=(age/10000L)*10000L;
                    long remaining=Math.max(0,observedRemaining-delta);
                    state.put("tivimate_programme_remaining_ms",remaining);
                    state.put("tivimate_programme_position_ms",duration-remaining);
                    state.put("tivimate_programme_progress_pct",Math.round((duration-remaining)*1000.0/duration)/10.0);
                    state.put("tivimate_programme_progress_status",delta==0?"observed_minutes":extended&&!infoBarVisible?"estimated_hidden_info_bar":"estimated_from_last_observation");
                }
            }else state.put("tivimate_programme_progress_status","unavailable");

        }catch(Exception ignored){}
    }
    @Override public void onInterrupt(){clearObservation();clearGuideCandidate();cancelScan();}
    @Override public boolean onUnbind(android.content.Intent intent){handler.removeCallbacks(foregroundPoll);connected=false;clearObservation();clearGuideCandidate();cancelScan();if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(preferenceChanged);MediaListener.refreshCapture();return super.onUnbind(intent);}
    @Override public void onDestroy(){
        handler.removeCallbacks(foregroundPoll);connected=false;clearObservation();clearGuideCandidate();cancelScan();
        if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(preferenceChanged);
        MediaListener.refreshCapture();
        super.onDestroy();
    }
}
