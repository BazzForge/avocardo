package uk.co.avocardo;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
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

/** Private preview of the shared HA History renderer. Only bounded read-only reports
 * cross the native bridge. No credentials, external navigation or network requests. */
public final class HistoryDashboardActivity extends Activity {
    private WebView web;
    private LinearLayout root;
    private TextView scopeLabel;
    private boolean household;
    private volatile int generation;
    private volatile boolean active;
    private ThreadPoolExecutor executor;
    private static final String ORIGIN="https://avocardo.invalid/history/";
    private static final Set<String> PERIODS=new java.util.HashSet<>(java.util.Arrays.asList("today","yesterday","week","month","year","all","custom"));
    private static final Set<String> KEYS=new java.util.HashSet<>(java.util.Arrays.asList("period","start","end","provider","device","type","genre"));

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        ScreenshotPolicy.apply(this,getWindow(),false);
        household=getIntent().getBooleanExtra("household",true);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xff17201b);setContentView(root);
        LinearLayout bar=new LinearLayout(this);
        Button back=new Button(this);back.setText("Back");back.setAllCaps(false);bar.addView(back);back.setOnClickListener(v->finish());
        scopeLabel=new TextView(this);scopeLabel.setTextColor(Color.WHITE);scopeLabel.setGravity(android.view.Gravity.CENTER_VERTICAL);
        bar.addView(scopeLabel,new LinearLayout.LayoutParams(0,-1,1));
        Button switchScope=new Button(this);switchScope.setAllCaps(false);switchScope.setText("Change source");
        bar.addView(switchScope);switchScope.setOnClickListener(v->new android.app.AlertDialog.Builder(this).setTitle("History source")
            .setSingleChoiceItems(new String[]{"This device only","Household · all devices"},household?1:0,(d,n)->{
                d.dismiss();if(household!=(n==1)){household=n==1;openPage();}
            }).setNegativeButton("Cancel",null).show());
        root.addView(bar,new LinearLayout.LayoutParams(-1,-2));
    }
    @Override protected void onResume(){super.onResume();active=true;openPage();}
    @Override protected void onPause(){active=false;closePage();super.onPause();}
    @Override protected void onDestroy(){active=false;closePage();super.onDestroy();}
    private void closePage(){
        generation++;
        if(executor!=null){executor.shutdownNow();executor=null;}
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
        scopeLabel.setText(household?"Household history":"This device · Offline");
        executor=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(8));
        executor.allowCoreThreadTimeOut(true);
        final int owner=generation;
        final boolean shared=household;
        final ThreadPoolExecutor jobs=executor;
        web=new WebView(this);
        web.setBackgroundColor(0xff17201b);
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
        web.addJavascriptInterface(new Object(){
            @JavascriptInterface public void request(String message){
                if(!active||owner!=generation||message==null||message.length()>4096)return;
                String id="";
                try{
                    JSONObject body=new JSONObject(message);id=body.getString("id");
                    if(!id.matches("[0-9]{1,12}")||body.length()!=2)throw new IllegalArgumentException("Invalid request");
                    final String requestId=id;
                    Map<String,String> query=validateQuery(body.getJSONObject("query"));
                    jobs.execute(()->{
                        try{
                            if(!active||owner!=generation)return;
                            JSONObject data;
                            if(shared)data=HistoryCache.fetch(HistoryDashboardActivity.this,query);
                            else{
                                Map<String,String> filters=new LinkedHashMap<>(query);
                                String period=filters.remove("period"),first=filters.remove("start"),last=filters.remove("end");
                                ZoneId zone=ZoneId.systemDefault();
                                data=LocalHistory.open(HistoryDashboardActivity.this).read(new HistoryReport(period,first,last,filters,LocalDate.now(zone),zone));
                            }
                            if(Thread.currentThread().isInterrupted()||!active||owner!=generation)return;
                            String result=data.toString();
                            if(result.length()>2000000)throw new IllegalArgumentException("History response too large");
                            reply(owner,requestId,true,result);
                        }catch(Exception failure){reply(owner,requestId,false,"");}
                    });
                }catch(Exception failure){if(id.matches("[0-9]{1,12}"))reply(owner,id,false,"");}
            }
        },"BuddyHistory");
        root.addView(web,new LinearLayout.LayoutParams(-1,0,1));
        web.setFocusable(true);web.setFocusableInTouchMode(true);
        try{
            String html=asset("index.html").replace("/* SHARED_CARD */",asset("history-card.js")).replace("/* ANDROID_ADAPTER */",asset("adapter.js"));
            web.loadDataWithBaseURL(ORIGIN,html,"text/html","UTF-8",null);
        }catch(Exception e){
            closePage();scopeLabel.setText("Dashboard unavailable · use the existing History page");
        }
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
