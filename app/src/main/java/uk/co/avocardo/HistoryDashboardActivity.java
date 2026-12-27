package uk.co.avocardo;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ArrayBlockingQueue;
import org.json.JSONObject;

/** Main History dashboard using the shared HA renderer. Only bounded read-only reports
 * cross the native bridge. No credentials, external navigation or network requests. */
public final class HistoryDashboardActivity extends Activity {
    static final int RESULT_HISTORY_SETTINGS=Activity.RESULT_FIRST_USER+42;
    private static final String SCOPE_PREF="history_dashboard_household";
    private static final int EXPORT_HISTORY=91;
    private HistoryExportTransfer.Payload pendingExport;
    private boolean exportBusy;
    private WebView web;
    private LinearLayout root;
    private final int historyBodyId=View.generateViewId();
    private final java.util.ArrayList<View> toolbarActions=new java.util.ArrayList<>();
    private TextView scopeLabel;
    private boolean household;
    private volatile int generation;
    private volatile boolean active;
    private ThreadPoolExecutor executor,displayExecutor,artworkExecutor;
    private final Map<String,Set<String>> allowedReports=new LinkedHashMap<>();
    private volatile long artworkToken=-1;
    private final Set<String> artworkInFlight=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final HistoryThumbnailCache thumbnails=HistoryThumbnailCache.shared;
    private static final String ORIGIN="https://avocardo.invalid/history/";
    private static final Set<String> PERIODS=new java.util.HashSet<>(java.util.Arrays.asList("today","yesterday","week","month","year","all","custom"));
    private static final Set<String> KEYS=new java.util.HashSet<>(java.util.Arrays.asList("period","start","end","provider","device","type","genre"));

    @Override protected void attachBaseContext(android.content.Context base){super.attachBaseContext(Appearance.context(base));}
    @Override public void onCreate(Bundle saved){
        setTheme(Appearance.theme(this));super.onCreate(saved);
        ScreenshotPolicy.apply(this,getWindow(),false);
        household=getIntent().hasExtra("household")?getIntent().getBooleanExtra("household",true):getPreferences(MODE_PRIVATE).getBoolean(SCOPE_PREF,SetupFlow.defaultHousehold(SecureSettings.open(this).getBoolean("mqtt_enabled",false)));
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Appearance.background(this));setContentView(root);
        // Android 15+ enforces edge-to-edge for target 35. Keep both the native
        // toolbar and WebView inside the actual safe drawing area.
        if(android.os.Build.VERSION.SDK_INT>=35){
            root.setOnApplyWindowInsetsListener((view,insets)->{
                android.graphics.Insets safe=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout()|android.view.WindowInsets.Type.ime());
                view.setPadding(safe.left,safe.top,safe.right,safe.bottom);
                return android.view.WindowInsets.CONSUMED;
            });
            root.requestApplyInsets();
        }
        LinearLayout bar=new LinearLayout(this);bar.setGravity(android.view.Gravity.CENTER_VERTICAL);bar.setPadding(dp(8),dp(6),dp(8),dp(6));
        Button back=toolbarButton("‹","Back");bar.addView(back,new LinearLayout.LayoutParams(dp(44),dp(44)));back.setOnClickListener(v->finish());
        scopeLabel=new TextView(this);scopeLabel.setTextColor(Appearance.foreground(this));scopeLabel.setTextSize(13);scopeLabel.setGravity(android.view.Gravity.CENTER);scopeLabel.setMaxLines(2);scopeLabel.setPadding(dp(5),0,dp(5),0);
        bar.addView(scopeLabel,new LinearLayout.LayoutParams(0,-1,1));
        Button switchScope=toolbarButton("Source ▾","Choose history source");bar.addView(switchScope,new LinearLayout.LayoutParams(dp(86),dp(44)));
        switchScope.setOnClickListener(v->new android.app.AlertDialog.Builder(this).setTitle("History source")
            .setSingleChoiceItems(new String[]{"This device only","All household devices"},household?1:0,(d,n)->{
                d.dismiss();if(household!=(n==1)){household=n==1;getPreferences(MODE_PRIVATE).edit().putBoolean(SCOPE_PREF,household).apply();openPage();}
            }).setNeutralButton("History settings",(d,w)->{setResult(RESULT_HISTORY_SETTINGS);finish();}).setNegativeButton("Cancel",null).show());
        android.widget.ImageButton export=toolbarIcon(R.drawable.history_export,"Export history");
        LinearLayout.LayoutParams exportSize=new LinearLayout.LayoutParams(dp(44),dp(44));exportSize.leftMargin=dp(5);bar.addView(export,exportSize);
        export.setOnClickListener(v->{if(web!=null&&!exportBusy&&pendingExport==null)web.evaluateJavascript("window.buddyOpenHistoryExport()",null);});
        android.widget.ImageButton refresh=toolbarIcon(R.drawable.history_refresh,"Refresh history");
        LinearLayout.LayoutParams extra=new LinearLayout.LayoutParams(dp(44),dp(44));extra.leftMargin=dp(5);bar.addView(refresh,extra);
        refresh.setOnClickListener(v->{if(web==null)openPage();else web.evaluateJavascript("window.buddyRefreshHistory()",null);});
        root.addView(bar,new LinearLayout.LayoutParams(-1,-2));
        if(TivimateReader.isTv(this)){
            java.util.Collections.addAll(toolbarActions,back,switchScope,export,refresh);
            for(View action:toolbarActions){action.setId(View.generateViewId());action.setFocusable(true);}
            for(int i=0;i<toolbarActions.size();i++){
                View action=toolbarActions.get(i);
                action.setNextFocusLeftId(toolbarActions.get(Math.max(0,i-1)).getId());
                action.setNextFocusRightId(toolbarActions.get(Math.min(toolbarActions.size()-1,i+1)).getId());
                action.setNextFocusDownId(historyBodyId);
            }
            back.requestFocus();
        }
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private Button toolbarButton(String text,String description){
        Button button=new Button(this);button.setText(text);button.setContentDescription(description);button.setAllCaps(false);button.setTextSize(13);button.setTextColor(Appearance.foreground(this));button.setPadding(dp(4),0,dp(4),0);button.setMinWidth(0);button.setMinimumWidth(0);button.setMinHeight(0);button.setMinimumHeight(0);
        button.setBackgroundTintList(null);button.setBackground(toolbarBackground());return button;
    }
    private android.widget.ImageButton toolbarIcon(int resource,String description){
        android.widget.ImageButton button=new android.widget.ImageButton(this);
        button.setImageResource(resource);button.setScaleType(android.widget.ImageView.ScaleType.CENTER);
        button.setPadding(0,0,0,0);button.setContentDescription(description);button.setTooltipText(description);
        button.setImageTintList(android.content.res.ColorStateList.valueOf(Appearance.accent(this)));button.setFocusable(true);button.setBackgroundTintList(null);button.setBackground(toolbarBackground());return button;
    }
    private android.graphics.drawable.Drawable toolbarBackground(){
        return SoftUi.background(this,SoftUi.Kind.OUTLINE);
    }
    private void exportMessage(String message){android.widget.Toast.makeText(this,message,android.widget.Toast.LENGTH_LONG).show();}
    private void saveExport(HistoryExportTransfer.Payload payload){
        if(pendingExport!=null||exportBusy||!active||isFinishing()){exportMessage("An export is already in progress.");return;}
        pendingExport=payload;
        android.content.Intent intent=new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType(payload.mime())
            .putExtra(android.content.Intent.EXTRA_TITLE,payload.name);
        try{startActivityForResult(intent,EXPORT_HISTORY);}
        catch(RuntimeException unavailable){pendingExport=null;exportMessage("No file-saving app is available. Export from a phone or Home Assistant instead.");}
    }
    @Override protected void onActivityResult(int request,int result,android.content.Intent data){
        super.onActivityResult(request,result,data);
        if(request!=EXPORT_HISTORY)return;
        final HistoryExportTransfer.Payload payload=pendingExport;pendingExport=null;
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        if(payload==null){exportMessage("Android recreated the screen. Please export again.");return;}
        final android.net.Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())){exportMessage("Choose a supported file location.");return;}
        exportBusy=true;
        new Thread(()->{
            boolean success=false;
            try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"w")){
                if(out==null)throw new java.io.IOException("Output unavailable");
                out.write(payload.bytes);out.flush();success=true;
            }catch(Exception failure){success=false;}
            final boolean saved=success;
            runOnUiThread(()->{exportBusy=false;if(!isFinishing()&&!isDestroyed())exportMessage(saved?"History exported":"Export failed. The destination may contain an incomplete file.");});
        },"history-export").start();
    }
    @Override protected void onResume(){super.onResume();active=true;openPage();}
    @Override protected void onPause(){active=false;closePage();super.onPause();}
    @Override protected void onDestroy(){active=false;closePage();super.onDestroy();}
    private void closePage(){
        generation++;
        artworkToken=-1;thumbnails.clear();artworkInFlight.clear();
        synchronized(allowedReports){allowedReports.clear();}
        if(artworkExecutor!=null){artworkExecutor.shutdownNow();artworkExecutor=null;}
        if(executor!=null){executor.shutdownNow();executor=null;}
        if(displayExecutor!=null){displayExecutor.shutdownNow();displayExecutor=null;}
        if(web!=null){web.removeJavascriptInterface("BuddyHistory");web.stopLoading();
            ((ViewGroup)web.getParent()).removeView(web);web.destroy();web=null;}
    }
    private String asset(String filename)throws Exception{
        try(InputStream in=getAssets().open("history-dashboard/"+filename);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];for(int n;(n=in.read(buf))!=-1;){if(out.size()+n>256000)throw new IllegalArgumentException("Asset too large");out.write(buf,0,n);}
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
    private void openPage(){
        closePage();if(!active)return;
        scopeLabel.setText(household?"Household history":"This device only · works offline");
        executor=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(8));
        executor.allowCoreThreadTimeOut(true);
        final int owner=generation;
        final boolean shared=household;
        final ThreadPoolExecutor jobs=executor;
        displayExecutor=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(2),new ThreadPoolExecutor.DiscardOldestPolicy());
        final ThreadPoolExecutor displayJobs=displayExecutor;
        artworkExecutor=new ThreadPoolExecutor(3,3,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(10),new ThreadPoolExecutor.AbortPolicy());
        artworkExecutor.allowCoreThreadTimeOut(true);
        final ThreadPoolExecutor artworkJobs=artworkExecutor;
        web=new WebView(this);
        web.setId(historyBodyId);
        if(!toolbarActions.isEmpty())web.setNextFocusUpId(toolbarActions.get(0).getId());
        VisibleScrollbars.apply(web,Appearance.accent(this),Appearance.border(this));
        // WebView's native inset does not reliably reserve CSS layout space.
        // Use one explicit document gutter instead, with the native thumb in that lane.
        web.setScrollBarStyle(android.view.View.SCROLLBARS_INSIDE_OVERLAY);
        web.setVerticalScrollbarPosition(android.view.View.SCROLLBAR_POSITION_RIGHT);
        web.setBackgroundColor(Appearance.background(this));
        WebSettings settings=web.getSettings();
        settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setBlockNetworkLoads(true);settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);settings.setSupportMultipleWindows(false);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);settings.setGeolocationEnabled(false);
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest req){return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest req){
                return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
            }
        });
        final HistoryExportTransfer transfer=new HistoryExportTransfer();
        web.addJavascriptInterface(new Object(){
            @JavascriptInterface public boolean beginExport(String format,String filename,int size){
                return active&&owner==generation&&transfer.begin(format,filename,size);
            }
            @JavascriptInterface public boolean exportChunk(String encoded){
                return active&&owner==generation&&transfer.append(encoded);
            }
            @JavascriptInterface public boolean finishExport(){
                if(!active||owner!=generation)return false;
                HistoryExportTransfer.Payload payload=transfer.finish();
                if(payload==null)return false;
                runOnUiThread(()->{if(active&&owner==generation)saveExport(payload);});
                return true;
            }
            @JavascriptInterface public void cancelExport(){transfer.clear();}
            @JavascriptInterface public boolean connectionAvailable(){
                return active&&owner==generation&&(!shared||FriendlyStatus.connected(true,MediaListener.mqttStatus));
            }
            @JavascriptInterface public void request(String message){
                if(!active||owner!=generation||message==null||message.length()>4096)return;
                String id="";
                try{
                    JSONObject body=new JSONObject(message);id=body.getString("id");
                    final boolean comparison=body.optBoolean("offline_comparison",false);
                    if(!id.matches("[0-9]{1,12}")||body.length()!=(comparison?3:2)||comparison&&(!shared||!Boolean.TRUE.equals(body.opt("offline_comparison"))))throw new IllegalArgumentException("Invalid request");
                    final String requestId=id;
                    Map<String,String> query=validateQuery(body.getJSONObject("query"));
                    jobs.execute(()->{
                        try{
                            if(!active||owner!=generation)return;
                            JSONObject data;
                            if(comparison)data=HistoryCache.offlineComparison(HistoryDashboardActivity.this,query);
                            else if(shared)data=HistoryCache.fetch(HistoryDashboardActivity.this,query);
                            else{
                                Map<String,String> filters=new LinkedHashMap<>(query);
                                String period=filters.remove("period"),first=filters.remove("start"),last=filters.remove("end");
                                ZoneId zone=ZoneId.systemDefault();
                                data=LocalHistory.open(HistoryDashboardActivity.this).read(new HistoryReport(period,first,last,filters,LocalDate.now(zone),zone));
                            }
                            if(Thread.currentThread().isInterrupted()||!active||owner!=generation)return;
                            String result=data.toString();
                            if(result.length()>2000000)throw new IllegalArgumentException("History response too large");
                            synchronized(allowedReports){
                                if(!active||owner!=generation)return;
                                allowedReports.put(requestId,reportIds(data));
                                while(allowedReports.size()>8)allowedReports.remove(allowedReports.keySet().iterator().next());
                            }
                            reply(owner,requestId,true,result);
                            if(!data.has("cached_ms")&&needsDisplayMetadata(data))displayJobs.execute(()->enrichTitles(owner,requestId,data));
                        }catch(Exception failure){reply(owner,requestId,false,"");}
                    });
                }catch(Exception failure){if(id.matches("[0-9]{1,12}"))reply(owner,id,false,"");}
            }
            @JavascriptInterface public String visible(String report,String rawIds){
                if(!active||owner!=generation||rawIds==null||rawIds.length()>4096)return "{}";
                try{
                    Set<String> allowed;
                    synchronized(allowedReports){allowed=allowedReports.get(report);}
                    if(allowed==null)return "{}";
                    org.json.JSONArray input=new org.json.JSONArray(rawIds);
                    if(input.length()>HistoryThumbnailCache.MAX_ITEMS)return "{}";
                    java.util.LinkedHashSet<String> ids=new java.util.LinkedHashSet<>();
                    for(int n=0;n<input.length();n++){
                        String id=input.getString(n);
                        if(!allowed.contains(id)||!HistoryThumbnailCache.validKey(id))return "{}";
                        ids.add(id);
                    }
                    SecureSettings prefs=SecureSettings.open(HistoryDashboardActivity.this);
                    ids.removeIf(id->!artworkConsent(prefs,id));
                    String binding=artworkBinding(shared);
                    if(!active||owner!=generation||artworkJobs.isShutdown())return "{}";
                    long token=thumbnails.select(binding,ids);
                    if(token!=artworkToken){artworkJobs.getQueue().clear();artworkInFlight.clear();artworkToken=token;}
                    JSONObject cached=new JSONObject();
                    for(String id:ids){
                        String jpeg=thumbnails.get(token,id);
                        if(!jpeg.isEmpty())cached.put(id,jpeg);
                        else {
                            String job=token+":"+id;
                            ArtworkQueue.submit(artworkJobs,artworkInFlight,job,()->loadArtwork(owner,token,shared,binding,id));
                        }
                    }
                    return new JSONObject().put("token",String.valueOf(token)).put("images",cached).toString();
                }catch(Exception ignored){return "{}";}
            }
        },"BuddyHistory");
        root.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        web.setFocusable(true);web.setFocusableInTouchMode(true);
        try{
            String html=asset("index.html").replace("/* ANDROID_SCROLLBAR_GUTTER */6px",VisibleScrollbars.widthDp(this)+"px").replace("/* SHARED_CARD */",asset("history-card.js").replace("/* BUDDY_CORNER */18px",(SoftUi.corner(this)/getResources().getDisplayMetrics().density)+"px")).replace("/* ANDROID_ADAPTER */",asset("adapter.js").replace("/* BUDDY_TV_NAVIGATION */",TivimateReader.isTv(this)?"window.buddyTvNavigation=true;":""));
            web.loadDataWithBaseURL(ORIGIN,html,"text/html","UTF-8",null);
        }catch(Exception e){
            closePage();scopeLabel.setText("Dashboard unavailable");new android.app.AlertDialog.Builder(this).setTitle("History dashboard unavailable").setMessage("Open History settings to view your recorded activity.").setPositiveButton("Open settings",(d,w)->{setResult(RESULT_HISTORY_SETTINGS);finish();}).setNegativeButton("Back",(d,w)->finish()).show();
        }
    }
    private static Set<String> reportIds(JSONObject data){
        Set<String> ids=new java.util.LinkedHashSet<>();
        if(data.has("cached_ms"))return ids;
        org.json.JSONArray recent=data.optJSONArray("recent");
        if(recent!=null)for(int n=0;n<recent.length()&&n<100;n++){
            JSONObject row=recent.optJSONObject(n);
            String id=SmartTubeDisplay.historyId(row);
            if(!id.isEmpty())ids.add(id);
            String poster=posterKey(row);if(!poster.isEmpty())ids.add(poster);
        }
        return ids;
    }
    private static String posterKey(JSONObject row){
        if(row==null||row.isNull("title")||!java.util.Arrays.asList("film","episode").contains(row.optString("type")))return "";
        JSONObject details=row.optJSONObject("details");if(details==null)return "";
        String source=details.optString("source"),url=details.optString("poster_url");
        if(!MetadataEnricher.validHistoryPoster(url))return "";
        return ("TMDB".equals(source)&&url.startsWith("https://image.tmdb.org/")||"TVmaze".equals(source)&&url.startsWith("https://static.tvmaze.com/"))?url:"";
    }
    private static boolean artworkConsent(SecureSettings prefs,String id){
        if(SmartTubeDisplay.validId(id))return ProviderConsent.enabled(prefs,"smarttube_id_thumbnail",false);
        if(!MetadataEnricher.validHistoryPoster(id))return false;
        return id.startsWith("https://image.tmdb.org/")?ProviderConsent.enabled(prefs,"metadata_enabled",false):ProviderConsent.enabled(prefs,"tvmaze_enabled",true);
    }
    private static boolean needsDisplayMetadata(JSONObject data){
        org.json.JSONArray recent=data.optJSONArray("recent");
        if(recent!=null)for(int n=0;n<recent.length()&&n<10;n++){
            JSONObject row=recent.optJSONObject(n);
            if(needsDisplayMetadata(row,SmartTubeDisplay.historyId(row)))return true;
        }
        return false;
    }
    private static boolean needsDisplayMetadata(JSONObject row,String id){
        if(id.isEmpty())return false;
        JSONObject details=row.optJSONObject("details");
        return SmartTubeDisplay.needsTitle(row.optString("display_title",row.optString("title")))
                ||details==null||details.optString("synopsis","").trim().isEmpty();
    }
    private String artworkBinding(boolean shared)throws Exception{
        SecureSettings prefs=SecureSettings.open(this);
        return shared?"household:"+HistoryCache.route(this):"local:"+MqttBridge.deviceId(prefs);
    }
    private void enrichTitles(int owner,String requestId,JSONObject data){
        try{
            org.json.JSONArray recent=data.optJSONArray("recent");
            if(recent==null)return;
            String binding=HistoryCache.route(this);
            Set<String> ids=new java.util.LinkedHashSet<>();
            for(int n=0;n<recent.length()&&n<10;n++){
                JSONObject row=recent.optJSONObject(n);
                String id=SmartTubeDisplay.historyId(row);
                if(needsDisplayMetadata(row,id))ids.add(id);
            }
            if(ids.isEmpty()||!active||owner!=generation)return;
            JSONObject metadata=SmartTubeDisplay.resolveHistory(ids);
            if(!Thread.currentThread().isInterrupted()&&binding.equals(HistoryCache.route(this)))displayReply(owner,requestId,metadata.getJSONObject("titles"),metadata.getJSONObject("descriptions"));
        }catch(Exception ignored){}
    }
    private boolean artworkAllowed(int owner,long token,boolean shared,String binding,String id)throws Exception{
        return active&&owner==generation&&token==artworkToken&&!Thread.currentThread().isInterrupted()&&thumbnails.accepts(token,id)
                &&artworkConsent(SecureSettings.open(this),id)&&binding.equals(artworkBinding(shared));
    }
    private void loadArtwork(int owner,long token,boolean shared,String binding,String id){
        try{
            if(!artworkAllowed(owner,token,shared,binding,id))return;
            android.graphics.Bitmap bitmap=MetadataEnricher.historyPoster(SmartTubeDisplay.validId(id)?SmartTubeDisplay.thumbnail(id):id);
            if(bitmap==null)return;
            try{
                int[] fit=MetadataEnricher.fittedSize(bitmap.getWidth(),bitmap.getHeight(),192);
                android.graphics.Bitmap small=android.graphics.Bitmap.createScaledBitmap(bitmap,fit[0],fit[1],true);
                try(ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    if(small.compress(android.graphics.Bitmap.CompressFormat.JPEG,60,out)&&out.size()<=32768&&artworkAllowed(owner,token,shared,binding,id)){
                        String encoded=android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);
                        if(thumbnails.put(token,id,encoded))runOnUiThread(()->{
                            try{
                                if(web==null||isFinishing()||!artworkAllowed(owner,token,shared,binding,id))return;
                                web.evaluateJavascript("window.buddyHistoryArtwork("+JSONObject.quote(String.valueOf(token))+","+JSONObject.quote(new JSONObject().put(id,encoded).toString())+")",null);
                            }catch(Exception ignored){}
                        });
                    }
                }finally{if(small!=bitmap)small.recycle();}
            }finally{bitmap.recycle();}
        }catch(Exception ignored){}
    }
    private void displayReply(int owner,String id,JSONObject names,JSONObject descriptions){
        runOnUiThread(()->{
            if(!active||owner!=generation||web==null||isFinishing())return;
            web.evaluateJavascript("window.buddyHistoryDisplay("+JSONObject.quote(id)+","+JSONObject.quote(names.toString())+","+JSONObject.quote(descriptions.toString())+")",null);
        });
    }
    static Map<String,String> validateQuery(JSONObject json)throws Exception{
        if(json.length()<1||json.length()>KEYS.size())throw new IllegalArgumentException("Invalid query");
        Map<String,String> query=new LinkedHashMap<>();
        for(java.util.Iterator<String> it=json.keys();it.hasNext();){
            String key=it.next();Object raw=json.get(key);
            if(!KEYS.contains(key)||!(raw instanceof String))throw new IllegalArgumentException("Invalid field");
            String value=(String)raw;
            if(value.length()>255||value.chars().anyMatch(c->c<32))throw new IllegalArgumentException("Invalid value");
            query.put(key,value);
        }
        String period=query.get("period");
        if(period==null||!PERIODS.contains(period))throw new IllegalArgumentException("Invalid period");
        if("custom".equals(period)){
            LocalDate start=LocalDate.parse(query.getOrDefault("start","")),end=LocalDate.parse(query.getOrDefault("end",""));
            if(start.isAfter(end)||start.plusDays(729).isBefore(end)||end.isAfter(LocalDate.now().plusDays(1)))throw new IllegalArgumentException("Invalid dates");
        }else if(query.containsKey("start")||query.containsKey("end"))throw new IllegalArgumentException("Unexpected dates");
        return query;
    }
    private void reply(int owner,String id,boolean ok,String data){
        runOnUiThread(()->{
            if(!active||owner!=generation||web==null||isFinishing())return;
            web.evaluateJavascript("window.buddyHistoryReply("+JSONObject.quote(id)+","+ok+","+JSONObject.quote(data)+")",null);
        });
    }
}
