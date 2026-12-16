package uk.co.avocardo;

import android.accessibilityservice.AccessibilityService;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import org.json.JSONObject;

/** Optional, local, foreground-only Plex episode overlay reader. */
public final class PlexReader extends AccessibilityService {
    static final String KEY="plex_reader_enabled";
    private static final String PACKAGE="com.plexapp.android";
    private final Handler handler=new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private boolean connected;
    private boolean idleFallback,urgentPoll;
    private long lastPoll=-1;
    private static volatile boolean readerBound;
    private static volatile long scanAttempts;
    static boolean readerConnected(){return readerBound;}
    static long scanAttempts(){return scanAttempts;}
    private static volatile Observation latest;
    private static volatile String status="not_connected";
    // Counts only: no raw accessibility labels, node IDs, or private screen content exported.
    private static volatile int scanNodes,scanLabels,scanEpisodeLabels,scanElapsedLabels,scanRemainingLabels;
    // Immutable aggregate snapshot, never stores node text, IDs or coordinates.
    private static final String[] SCAN_KEYS={"eligible","wrong_package","protected","visible","invisible","text","description","both","empty","outside","too_long","filtered","blank","accepted","clickable","scrollable","range","resource_id","focused","selected","checkable","seekbar","surface","webview"};
    private static volatile int[] scanDetail=new int[SCAN_KEYS.length];
    private static volatile int[] windowDetail=new int[4];
    // Only inspect alternative application windows while the active root is Plex.
    // Never retain window names, IDs, labels, or other applications' contents.
    private void inspectPlexWindows(AccessibilityNodeInfo active){
        int[] stats=new int[4];
        java.util.List<android.view.accessibility.AccessibilityWindowInfo> windows=null;
        try{
            windows=getWindows();
            if(windows==null)return;
            int examined=0;
            for(android.view.accessibility.AccessibilityWindowInfo w:windows){
                if(w==null||examined++>=8)break;
                if(w.getType()!=android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION||w.getId()==active.getWindowId())continue;
                AccessibilityNodeInfo alternate=w.getRoot();
                if(alternate==null)continue;
                try{
                    if(!PACKAGE.contentEquals(alternate.getPackageName()==null?"":alternate.getPackageName()))continue;
                    stats[0]++;
                    Rect bounds=new Rect();alternate.getBoundsInScreen(bounds);
                    ArrayList<Label> labels=new ArrayList<>();
                    int[] count={0},detail=new int[SCAN_KEYS.length];
                    collect(alternate,bounds,labels,count,detail,0);
                    stats[1]+=count[0];stats[2]+=labels.size();
                    for(Label label:labels)if(PlexOverlayPolicy.episode(label.text)!=null)stats[3]++;
                }finally{alternate.recycle();}
            }
        }catch(Exception ignored){}finally{
            if(windows!=null)for(android.view.accessibility.AccessibilityWindowInfo w:windows)if(w!=null)w.recycle();
            windowDetail=stats;
        }
    }
    private static void resetScan(){scanNodes=scanLabels=scanEpisodeLabels=scanElapsedLabels=scanRemainingLabels=0;scanDetail=new int[SCAN_KEYS.length];windowDetail=new int[4];}
    private static final class Observation {
        final String title,series; final int season,episode;
        final long position,duration,at; final boolean playing;
        Observation(String t,PlexOverlayPolicy.Episode e,long p,long d,Observation old){
            title=t;series=e.series;season=e.season;episode=e.episode;position=p;duration=d;at=SystemClock.elapsedRealtime();
            playing=old!=null&&title.equals(old.title)&&series.equals(old.series)&&season==old.season&&episode==old.episode&&Math.abs(duration-old.duration)<=2000&&PlexOverlayPolicy.advancing(old.position,p,at-old.at);
        }
    }
    private static boolean enabled(SharedPreferences p){
        return p!=null&&p.getBoolean("monitor",true)&&p.getBoolean("monitor_plex",true)&&ProviderConsent.enabled(p,KEY,false);
    }
    static boolean requiresActiveCapture(SharedPreferences p){return enabled(p)&&latest!=null&&latest.playing;}
    private boolean pollingAllowed(){return connected&&enabled(prefs);}
    private void stopPoll(){handler.removeCallbacks(poll);idleFallback=false;urgentPoll=false;}
    private void restartPoll(){stopPoll();if(pollingAllowed())handler.post(poll);else clear("disabled");}
    private final Runnable poll=new Runnable(){public void run(){
        idleFallback=false;urgentPoll=false;
        if(!pollingAllowed())return;
        boolean wasForeground=confirmedForegroundAt>0;
        lastPoll=SystemClock.elapsedRealtime();scanAttempts++;
        sample();
        boolean foreground=confirmedForegroundAt>0;
        if(wasForeground!=foreground)MediaListener.refreshCapture();
        if(pollingAllowed()){
            idleFallback=!foreground;
            handler.postDelayed(this,MonitoringPolicy.plexPollDelay(foreground));
        }
    }};
    private final SharedPreferences.OnSharedPreferenceChangeListener preferenceListener=(p,k)->{
        if(k==null||KEY.equals(k)||ProviderConsent.revisionKey(KEY).equals(k)||"monitor".equals(k)||"monitor_plex".equals(k)){
            confirmedForegroundAt=0;lastPlexEvent=0;lastPlexEventType=0;
            clear("settings_changed");
            restartPoll();
        }
    };
    private static final class Label {
        final String text; final Rect bounds;
        Label(String t,Rect b){text=t;bounds=b;}
    }
    @Override protected void onServiceConnected(){
        super.onServiceConnected();confirmedForegroundAt=0;foregroundObservedAt=0;lastPlexEvent=0;lastPlexEventType=0;
        if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(preferenceListener);
        prefs=SecureSettings.open(this);latest=null;status="awaiting_controls";connected=true;readerBound=true;
        prefs.registerOnSharedPreferenceChangeListener(preferenceListener);
        restartPoll();
    }
    private static volatile long lastPlexEvent;
    private static volatile long foregroundObservedAt;
    private static volatile long confirmedForegroundAt;
    static boolean recentForeground(SharedPreferences p,long now){
        long seen=confirmedForegroundAt;
        return enabled(p)&&seen>0&&now>=seen&&now-seen<=3500;
    }
    private static volatile int lastPlexEventType;
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(event==null||!pollingAllowed()||!PACKAGE.contentEquals(event.getPackageName()==null?"":event.getPackageName()))return;
        lastPlexEvent=SystemClock.elapsedRealtime();
        lastPlexEventType=event.getEventType();
        if(MonitoringPolicy.expediteReader(pollingAllowed(),idleFallback,urgentPoll)){
            urgentPoll=true;
            handler.removeCallbacks(poll);
            // Coalesce event bursts; retain the normal two-second scan cadence in Plex.
            handler.postDelayed(poll,Math.max(150L,750L-(lastPlexEvent-lastPoll)));
        }
    }
    @Override public void onInterrupt(){confirmedForegroundAt=0;clear("interrupted");}
    private void disconnectReader(){connected=false;readerBound=false;confirmedForegroundAt=0;stopPoll();if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(preferenceListener);clear("not_connected");}
    @Override public boolean onUnbind(android.content.Intent intent){disconnectReader();return super.onUnbind(intent);}
    @Override public void onDestroy(){disconnectReader();handler.removeCallbacksAndMessages(null);super.onDestroy();}
    private static void collect(AccessibilityNodeInfo n,Rect screen,ArrayList<Label> labels,int[] count,int[] detail,int depth){
        if(n==null||depth>20||count[0]++>=200||labels.size()>=60)return;
        if(!PACKAGE.contentEquals(n.getPackageName()==null?"":n.getPackageName())){detail[1]++;return;}
        if(n.isPassword()||n.isEditable()){detail[2]++;return;}
        detail[0]++;
        if(n.isClickable())detail[14]++;
        if(n.isScrollable())detail[15]++;
        if(n.getRangeInfo()!=null)detail[16]++;
        if(n.getViewIdResourceName()!=null&&!n.getViewIdResourceName().isEmpty())detail[17]++;
        if(n.isFocused()||n.isAccessibilityFocused())detail[18]++;
        if(n.isSelected())detail[19]++;
        if(n.isCheckable())detail[20]++;
        CharSequence role=n.getClassName();
        if("android.widget.SeekBar".contentEquals(role==null?"":role))detail[21]++;
        if("android.view.SurfaceView".contentEquals(role==null?"":role))detail[22]++;
        if("android.webkit.WebView".contentEquals(role==null?"":role))detail[23]++;
        CharSequence rawText=n.getText(),rawDescription=n.getContentDescription();
        boolean hasText=rawText!=null&&rawText.length()>0,hasDescription=rawDescription!=null&&rawDescription.length()>0;
        if(hasText)detail[5]++;
        if(hasDescription)detail[6]++;
        if(hasText&&hasDescription)detail[7]++;
        if(!hasText&&!hasDescription)detail[8]++;
        if(n.isVisibleToUser()){
            detail[3]++;
            Rect b=new Rect();n.getBoundsInScreen(b);
            CharSequence t=hasText?rawText:rawDescription;
            if(t!=null&&t.length()>0){
                if(t.length()>240)detail[10]++;
                else if(!Rect.intersects(b,screen))detail[9]++;
                else {
                    String v=t.toString().trim();
                    if(v.isEmpty())detail[12]++;
                    else if(PlexOverlayPolicy.sensitive(v))detail[11]++;
                    else {labels.add(new Label(v,b));detail[13]++;}
                }
            }
        }else detail[4]++;
        for(int i=0;i<n.getChildCount()&&count[0]<200&&labels.size()<60;i++){
            AccessibilityNodeInfo child=n.getChild(i);
            if(child!=null)try{collect(child,screen,labels,count,detail,depth+1);}finally{child.recycle();}
        }
    }
    private void clear(String reason){if(!"episode_unavailable".equals(reason))foregroundObservedAt=0;boolean changed=latest!=null||!reason.equals(status);latest=null;status=reason;if(changed)MediaListener.refreshCapture();}
    private void sample(){
        resetScan();confirmedForegroundAt=0;
        if(!enabled(prefs)){clear("disabled");return;}
        AccessibilityNodeInfo root=null;
        try{
            root=getRootInActiveWindow();
            if(root==null||!PACKAGE.contentEquals(root.getPackageName()==null?"":root.getPackageName())){clear("not_foreground");return;}
            confirmedForegroundAt=SystemClock.elapsedRealtime();
            Rect screen=new Rect();root.getBoundsInScreen(screen);
            if(screen.width()<240||screen.height()<180){clear("invalid_viewport");return;}
            ArrayList<Label> labels=new ArrayList<>();int[] count={0};int[] detail=new int[SCAN_KEYS.length];collect(root,screen,labels,count,detail,0);scanDetail=detail;
            scanNodes=count[0];scanLabels=labels.size();
            for(Label label:labels){if(PlexOverlayPolicy.episode(label.text)!=null)scanEpisodeLabels++;if(PlexOverlayPolicy.millis(label.text,false)>=0)scanElapsedLabels++;if(PlexOverlayPolicy.millis(label.text,true)>=0)scanRemainingLabels++;}
            if(count[0]>=200||labels.size()>=60){clear("scan_limit");return;}
            Label sub=null;PlexOverlayPolicy.Episode episode=null;
            for(Label l:labels)if(l.bounds.centerY()<screen.top+screen.height()/3){
                PlexOverlayPolicy.Episode e=PlexOverlayPolicy.episode(l.text);
                if(e!=null){if(sub!=null){if(sub.text.equals(l.text)&&sub.bounds.equals(l.bounds))continue;clear("ambiguous_episode");return;}sub=l;episode=e;}
            }
            if(sub==null){inspectPlexWindows(root);foregroundObservedAt=SystemClock.elapsedRealtime();clear("episode_unavailable");return;}
            Label title=null;long pos=-1,remaining=-1;
            for(Label l:labels){
                if(l.bounds.bottom<=sub.bounds.top&&Math.abs(l.bounds.left-sub.bounds.left)<screen.width()/15
                    &&l.bounds.top>=screen.top&&sub.bounds.top-l.bounds.bottom<screen.height()/8
                    &&(title==null||l.bounds.bottom>title.bounds.bottom))title=l;
                if(l.bounds.centerY()>screen.top+screen.height()*3/4){
                    long v=PlexOverlayPolicy.millis(l.text,false),r=PlexOverlayPolicy.millis(l.text,true);
                    if(v>=0&&l.bounds.centerX()<screen.left+screen.width()/3){if(pos>=0&&pos!=v){clear("ambiguous_position");return;}pos=v;}
                    if(r>=0&&l.bounds.centerX()>screen.left+screen.width()*2/3){if(remaining>=0&&remaining!=r){clear("ambiguous_remaining");return;}remaining=r;}
                }
            }
            if(title==null||pos<0||remaining<0||pos+remaining<=0||Math.abs(pos+remaining-episode.minutes*60000L)>90000){clear("controls_unverified");return;}
            boolean previouslyPlaying=latest!=null&&latest.playing;
            Observation next=new Observation(title.text,episode,pos,pos+remaining,latest);
            latest=next;status=next.playing?"progress_observed":"awaiting_progress";
            if(next.playing!=previouslyPlaying)MediaListener.refreshCapture();
        }catch(Exception e){clear("scan_error");}finally{if(root!=null)root.recycle();}
    }
    static void append(JSONObject state,SharedPreferences prefs){
        try{
            boolean on=enabled(prefs);
            state.put("plex_reader_status",on?status:"disabled");
            state.put("plex_scan_nodes",on?scanNodes:0).put("plex_scan_labels",on?scanLabels:0).put("plex_scan_episode_labels",on?scanEpisodeLabels:0).put("plex_scan_elapsed_labels",on?scanElapsedLabels:0).put("plex_scan_remaining_labels",on?scanRemainingLabels:0);
            int[] detail=scanDetail;
            JSONObject scan=new JSONObject();
            for(int i=0;i<SCAN_KEYS.length;i++)scan.put(SCAN_KEYS[i],on?detail[i]:0);
            state.put("plex_scan_detail",scan);
            int[] wd=windowDetail;
            state.put("plex_alternate_windows",on?wd[0]:0).put("plex_alternate_nodes",on?wd[1]:0).put("plex_alternate_labels",on?wd[2]:0).put("plex_alternate_episode_labels",on?wd[3]:0);
            long eventAt=lastPlexEvent;
            state.put("plex_event_age_ms",on&&eventAt>0?Math.max(0,SystemClock.elapsedRealtime()-eventAt):-1);
            state.put("plex_event_type",on?lastPlexEventType:0);
            long fg=foregroundObservedAt;
            state.put("plex_foreground_age_ms",on&&fg>0&&"episode_unavailable".equals(status)?Math.max(0,SystemClock.elapsedRealtime()-fg):-1);
            Observation o=latest;
            if(!enabled(prefs)||o==null||!o.playing||SystemClock.elapsedRealtime()-o.at>3000
                ||state.optInt("session_count",0)!=0||!"idle".equals(state.optString("state")))return;
            state.put("session_count",1).put("playback_evidence","local_overlay_progress").put("app","Plex").put("package",PACKAGE).put("state","playing").put("title",o.title)
                .put("series_name",o.series).put("episode_title",o.title).put("season_number",o.season)
                .put("episode_number",o.episode).put("content_type","episode").put("position_ms",o.position)
                .put("duration_ms",o.duration).put("remaining_ms",o.duration-o.position).put("speed",1)
                .put("progress_pct",Math.round(1000.0*o.position/o.duration)/10.0)
                .put("metadata_source","Plex local controls").put("plex_reader_status","progress_observed");
        }catch(Exception ignored){}
    }
}
