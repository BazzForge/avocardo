package uk.co.avocardo;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.view.View;
import android.view.Gravity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.content.res.ColorStateList;
import android.widget.HorizontalScrollView;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.json.JSONArray;
import org.json.JSONObject;

final class HistoryPage {
    private static final String[] PERIOD_LABELS={"Today","Yesterday","Week","Month","Year","All retained","Custom"};
    private static final int RECENT_LIMIT=10;
    private static final int[] QUICK_PERIODS={0,2,3,5};
    private static final String[] QUICK_LABELS={"Daily","Weekly","Monthly","All time"};
    private final Button[] quickButtons=new Button[QUICK_PERIODS.length];
    private final TextView versionLine;
    private static final String[] FILTER_LABELS={"Provider","Device","Content type","Genre"};
    private final Activity activity;
    private final LinearLayout results;
    private final TextView status;
    private final LinearLayout controls;
    private final Button filterToggle;
    private volatile boolean visible;
    private int scopeSelection=1,periodSelection=3;
    private static final int[] COLORS={0xffa4d86b,0xff63b9a0,0xff83a9e3,0xffce9cd9,0xffe3b477,0xffdd8d94,0xff9ea4df};
    private final Spinner scope,period;
    private final EditText from,to;
    private final Button[] filterButtons=new Button[4];
    private final String[][] options={{},{},{},{}};
    private final Map<String,String> filters=new LinkedHashMap<>();
    private final Map<String,String> recentFilters=new LinkedHashMap<>();
    private final java.util.concurrent.ThreadPoolExecutor worker=createWorker();
    private static java.util.concurrent.ThreadPoolExecutor createWorker(){
        java.util.concurrent.ThreadPoolExecutor executor=new java.util.concurrent.ThreadPoolExecutor(1,1,30,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.LinkedBlockingQueue<>());
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }
    private Future<?> pending;
    private volatile int generation;
    private final java.util.concurrent.ThreadPoolExecutor artworkWorker=createWorker();
    private Future<?> pendingArtwork;
    private static final class TitleRow{
        final String id; final TextView text;
        TitleRow(String id,TextView text){this.id=id;this.text=text;}
    }
    private static final class ArtworkRow{
        final String url;
        final android.widget.ImageView image;
        ArtworkRow(String url,android.widget.ImageView image){this.url=url;this.image=image;}
    }
    private static android.graphics.Bitmap localHistoryThumbnail(JSONObject row){
        if(row==null||row.isNull("title")||!"SmartTube".equals(row.optString("provider")))return null;
        JSONObject details=row.optJSONObject("details");
        if(details==null||!"Local SmartTube artwork".equals(details.optString("source")))return null;
        String data=details.optString("thumbnail_jpeg","");
        if(data.length()<4||data.length()>10924||!data.startsWith("/9j/")||!data.matches("[A-Za-z0-9+/]+={0,2}"))return null;
        try{
            byte[] bytes=android.util.Base64.decode(data,android.util.Base64.NO_WRAP);
            if(bytes.length<4||bytes.length>8192)return null;
            android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();
            options.inJustDecodeBounds=true;
            android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
            if(!"image/jpeg".equals(options.outMimeType)||options.outWidth<1||options.outWidth>192||options.outHeight<1||options.outHeight>153||options.outWidth<1.25*options.outHeight)return null;
            return android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length);
        }catch(Exception ignored){return null;}
    }
    private void showLocalHistoryThumbnail(LinearLayout parent,android.graphics.Bitmap bitmap,int maxDp){
        android.widget.ImageView image=new android.widget.ImageView(activity);
        image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription("Recorded SmartTube thumbnail");
        int[] fit=MetadataEnricher.fittedSize(bitmap.getWidth(),bitmap.getHeight(),dp(maxDp));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(fit[0],fit[1]);
        lp.setMargins(0,0,dp(10),0);
        parent.addView(image,lp);image.setImageBitmap(bitmap);
    }
    private boolean posterAllowed(String url){
        SecureSettings prefs=SecureSettings.open(activity);
        if(!prefs.ready())return false;
        if(SmartTubeDisplay.validThumbnail(url))return ProviderConsent.enabled(prefs,"smarttube_id_thumbnail",false);
        if(url.startsWith("https://image.tmdb.org/"))return ProviderConsent.enabled(prefs,"metadata_enabled",false);
        if(url.startsWith("https://static.tvmaze.com/"))return MetadataEnricher.mazeEnabled(prefs);
        return false;
    }
    private boolean artworkAllowed(){
        SecureSettings prefs=SecureSettings.open(activity);
        return visible&&!activity.isDestroyed()&&prefs.ready()&&(ProviderConsent.enabled(prefs,"metadata_enabled",false)||MetadataEnricher.mazeEnabled(prefs)||ProviderConsent.enabled(prefs,"smarttube_id_thumbnail",false));
    }
    private void loadArtwork(java.util.List<ArtworkRow> rows,java.util.List<TitleRow> titles,int request){
        if(rows.isEmpty()&&titles.isEmpty())return;
        pendingArtwork=artworkWorker.submit(()->{
            if(!titles.isEmpty())try{
                String route=HistoryCache.route(activity);
                java.util.ArrayList<String> ids=new java.util.ArrayList<>();for(TitleRow row:titles)ids.add(row.id);
                JSONObject names=SmartTubeDisplay.resolve(ids);
                if(!route.equals(HistoryCache.route(activity)))return;
                activity.runOnUiThread(()->{
                    if(request!=generation||!visible||activity.isDestroyed())return;
                    try{if(!route.equals(HistoryCache.route(activity)))return;}catch(Exception e){return;}
                    for(TitleRow row:titles){String name=names.optString(row.id,"");if(!name.isEmpty()&&row.text.isAttachedToWindow())row.text.setText(name);}
                });
            }catch(Exception ignored){}
            java.util.Map<String,android.graphics.Bitmap> loaded=new java.util.HashMap<>();
            for(ArtworkRow row:rows){
                if(Thread.currentThread().isInterrupted()||request!=generation||!artworkAllowed())return;
                if(!posterAllowed(row.url))continue;
                if(!loaded.containsKey(row.url))loaded.put(row.url,MetadataEnricher.historyPoster(row.url));
                android.graphics.Bitmap bitmap=loaded.get(row.url);
                if(bitmap==null)continue;
                activity.runOnUiThread(()->{
                    if(request!=generation||!artworkAllowed()||!posterAllowed(row.url)||row.image.getParent()==null)return;
                    int max=dp(104);
                    int[] fit=MetadataEnricher.fittedSize(bitmap.getWidth(),bitmap.getHeight(),max);
                    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(fit[0],fit[1]);
                    lp.setMargins(0,0,dp(10),0);
                    row.image.setLayoutParams(lp);row.image.setImageBitmap(bitmap);row.image.setVisibility(View.VISIBLE);
                });
            }
        });
    }

    HistoryPage(Activity activity,LinearLayout parent){
        this.activity=activity;
        LinearLayout header=new LinearLayout(activity);header.setGravity(Gravity.CENTER_VERTICAL);parent.addView(header);
        TextView mark=new TextView(activity);mark.setText("🥑");mark.setTextSize(34);mark.setGravity(Gravity.CENTER);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams markParams=new LinearLayout.LayoutParams(dp(52),dp(52));markParams.setMargins(0,0,dp(8),0);header.addView(mark,markParams);
        LinearLayout brandCopy=new LinearLayout(activity);brandCopy.setOrientation(LinearLayout.VERTICAL);brandCopy.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        header.addView(brandCopy,new LinearLayout.LayoutParams(0,-2,1));
        TextView brand=new TextView(activity);brand.setText("AvoCARDo");brand.setTextSize(23);brand.setGravity(Gravity.START);brand.setTypeface(Typeface.DEFAULT,Typeface.BOLD);brand.setTextColor(Appearance.foreground(activity));brandCopy.addView(brand);
        versionLine=new TextView(activity);versionLine.setText(InstalledVersion.display());versionLine.setTextSize(11);versionLine.setGravity(Gravity.START);versionLine.setTextColor(Appearance.muted(activity));versionLine.setSingleLine(true);
        versionLine.setAutoSizeTextTypeUniformWithConfiguration(9,11,1,android.util.TypedValue.COMPLEX_UNIT_SP);brandCopy.addView(versionLine,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout quickRow=new LinearLayout(activity);quickRow.setGravity(Gravity.CENTER_VERTICAL);parent.addView(quickRow,new LinearLayout.LayoutParams(-1,-2));
        for(int i=0;i<QUICK_PERIODS.length;i++){
            final int selected=QUICK_PERIODS[i];
            Button b=quickButton(QUICK_LABELS[i]);quickButtons[i]=b;
            quickRow.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));
            b.setOnClickListener(v->selectQuickPeriod(selected));
        }
        filterToggle=quickButton("Filters ▾");quickRow.addView(filterToggle,new LinearLayout.LayoutParams(0,dp(48),1.1f));
        paintQuickPeriods();
        button(parent,"Open History dashboard",()->{
            android.content.Intent intent=new android.content.Intent(activity,HistoryDashboardActivity.class);
            intent.putExtra("household",scopeSelection==1);activity.startActivity(intent);
        });
        controls=panel(parent);controls.setVisibility(View.GONE);
        filterToggle.setOnClickListener(v->{boolean open=controls.getVisibility()!=View.VISIBLE;controls.setVisibility(open?View.VISIBLE:View.GONE);filterToggle.setText(open?"Filters ▴":"Filters ▾");});
        Switch auto=new Switch(activity);auto.setText("Keep household history available offline");auto.setChecked(SecureSettings.open(activity).getBoolean(HistoryCache.AUTO,true));controls.addView(auto);
        Switch ackOnly=new Switch(activity);ackOnly.setText("Download on demand and after offline sync");
        ackOnly.setChecked(SecureSettings.open(activity).getBoolean(HistoryCache.ACK_ONLY,false));ackOnly.setEnabled(auto.isChecked());controls.addView(ackOnly);
        auto.setOnCheckedChangeListener((v,on)->{if(!SecureSettings.open(activity).edit().putBoolean(HistoryCache.AUTO,on).commit())auto.setChecked(!on);ackOnly.setEnabled(auto.isChecked());});
        ackOnly.setOnCheckedChangeListener((v,on)->{if(!SecureSettings.open(activity).edit().putBoolean(HistoryCache.ACK_ONLY,on).commit())ackOnly.setChecked(!on);});
        text(controls,"Skip periodic and reconnect History downloads. Opening History, manual sync and a new offline viewing acknowledgement still refresh it.",false);
        TextView syncStatus=text(controls,"Daily, weekly, monthly and all-time summaries can be viewed offline after downloading.",false);
        button(controls,"Sync history now",()->{
            syncStatus.setText("Downloading your history…");
            artworkWorker.execute(()->{
                String message;
                try{
                    int count=HistoryCache.syncAll(activity,false);
                    message=HistorySnapshotPolicy.batchMessage(count);
                }catch(Exception failure){message="Couldn’t sync history. Check your Home Assistant connection and try again.";}
                final String result=message;
                activity.runOnUiThread(()->{if(!activity.isDestroyed())syncStatus.setText(result);});
            });
        });
        button(controls,"Clear downloaded history",()->new AlertDialog.Builder(activity).setTitle("Remove downloaded history from this device?")
            .setMessage("This removes the downloaded copy from this device. Your Home Assistant history and playback waiting to upload are safe. Automatic downloads may restore the copy.")
            .setNegativeButton("Cancel",null).setPositiveButton("Clear",(d,w)->{HistoryCache.clear(activity);clearReport("Downloaded history cleared.");}).show());
        Switch record=new Switch(activity);
        record.setText(R.string.history_record_on_device);
        record.setChecked(LocalHistory.open(activity).enabled());
        controls.addView(record);
        text(controls,"Local history starts when enabled. It is available offline and is never uploaded by this page.",false);
        scope=spinner(controls,"History source",new String[]{"This device only","Household · all devices"});
        scope.setSelection(1);
        period=spinner(controls,"Date range",PERIOD_LABELS);
        period.setSelection(3);
        LinearLayout dates=new LinearLayout(activity);
        dates.setOrientation(LinearLayout.VERTICAL);
        controls.addView(dates);
        from=field(dates,"Start date (YYYY-MM-DD)",LocalDate.now().toString(),false);
        to=field(dates,"End date (YYYY-MM-DD)",LocalDate.now().toString(),false);
        dates.setVisibility(View.GONE);
        period.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(android.widget.AdapterView<?> adapter,View view,int position,long id){
                dates.setVisibility(position==6?View.VISIBLE:View.GONE);
                if(position!=periodSelection){periodSelection=position;paintQuickPeriods();if(visible)clearReport("Select Refresh history to apply the date range.");}
            }
            public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        for(int i=0;i<filterButtons.length;i++){
            int index=i;
            filterButtons[i]=button(controls,FILTER_LABELS[i]+": All",()->chooseFilter(index));
        }
        button(controls,"Refresh history",this::refresh);
        status=text(parent,"",false);status.setVisibility(View.GONE);
        status.setTextSize(12);status.setTextColor(Appearance.muted(activity));
        button(controls,"Clear device history",()->new AlertDialog.Builder(activity)
            .setTitle("Clear history on this device?")
            .setMessage("This clears recorded local activity. Household history and pending uploads are unaffected.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Clear",(dialog,which)->{
                clearReport("Clearing local history…");
                final int request=generation;
                LocalHistory.open(activity).clear(ok->activity.runOnUiThread(()->{
                    if(request==generation&&!activity.isDestroyed())
                        setStatus(ok?"Device history cleared.":"Device history could not be cleared. Try again.");
                }));
            }).show());
        record.setOnCheckedChangeListener((view,enabled)->{
            LocalHistory history=LocalHistory.open(activity);
            if(enabled==history.enabled())return;
            if(!history.saveEnabled(enabled)){
                record.setChecked(history.enabled());
                setStatus(activity.getString(R.string.history_record_preference_error));
            }
        });
        results=new LinearLayout(activity);
        results.setOrientation(LinearLayout.VERTICAL);
        parent.addView(results);
        scope.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onItemSelected(android.widget.AdapterView<?> adapter,View view,int position,long id){
                if(position==scopeSelection)return;
                scopeSelection=position;
                resetFilters();
                if(visible)clearReport(position==0?"This device · Available offline. Select Refresh history."
                    :"Household · Connect on demand. Select Refresh history.");
            }
            public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
    }

    private Button quickButton(String title){
        Button b=new Button(activity);b.setAllCaps(false);b.setText(title);b.setTextSize(12);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(2),0,dp(2),0);b.setSingleLine(true);
        b.setAutoSizeTextTypeUniformWithConfiguration(9,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        return b;
    }
    private void paintQuickPeriods(){
        for(int i=0;i<quickButtons.length;i++){
            Button b=quickButtons[i];if(b==null)continue;
            boolean selected=QUICK_PERIODS[i]==periodSelection;
            b.setSelected(selected);
            b.setBackgroundTintList(ColorStateList.valueOf(selected?Appearance.accent(activity):Appearance.surface(activity)));
            b.setTextColor(selected?0xff142212:Appearance.foreground(activity));
        }
    }
    private void selectQuickPeriod(int selected){
        periodSelection=selected;period.setSelection(selected);paintQuickPeriods();
        if(visible)refresh();
    }
    private void setStatus(CharSequence message){
        status.setText(message);status.setVisibility(message==null||message.length()==0?View.GONE:View.VISIBLE);
    }
    private int dp(float n){return Math.round(n*activity.getResources().getDisplayMetrics().density);}
    private GradientDrawable rounded(int color){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(SoftUi.corner(activity));d.setStroke(dp(1),Appearance.border(activity));return d;
    }
    private LinearLayout panel(LinearLayout parent){
        LinearLayout view=new LinearLayout(activity);view.setOrientation(LinearLayout.VERTICAL);view.setPadding(dp(13),dp(10),dp(13),dp(10));view.setBackground(rounded(Appearance.surface(activity)));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(7),0,dp(7));parent.addView(view,lp);return view;
    }
    private JSONObject deviceNames;
    private String label(String key,String value){
        if("device".equals(key)){
            String friendly=deviceNames==null?"":deviceNames.optString(value,"").trim();
            if(!friendly.isEmpty())return friendly.replaceFirst("(?i)\\s+avocardo\\s+(?:bridge\\s+)?state$","");
            if(!value.startsWith("sensor."))return value;
            String name=value.substring(7).replaceFirst("_(?:avocardo_(?:bridge_)?|media_bridge_)state$","").replaceFirst("_state$","");
            StringBuilder out=new StringBuilder();
            for(String part:name.split("_"))if(!part.isEmpty()){
                if(out.length()>0)out.append(' ');
                out.append(part.substring(0,1).toUpperCase(Locale.ROOT)).append(part.substring(1));
            }
            return out.length()>0?out.toString():"Device";
        }
        if(!"type".equals(key))return value;
        switch(value){case "film":return "Films";case "episode":return "TV shows";case "video":return "Online videos";case "music":return "Music";case "podcast":return "Podcasts";case "audiobook":return "Audiobooks";case "live_tv":return "Live TV";default:return value;}
    }
    private boolean known(String name){return name!=null&&!name.trim().isEmpty()&&!"unknown".equalsIgnoreCase(name.trim())&&!"unclassified".equalsIgnoreCase(name.trim());}
    private TextView text(LinearLayout parent,String value,boolean heading){
        TextView view=new TextView(activity);
        view.setText(value);
        view.setTextSize(heading?16:13);
        if(heading)view.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        view.setTextColor(heading?Appearance.accent(activity):Appearance.foreground(activity));
        view.setPadding(0,6,0,6);
        parent.addView(view);
        return view;
    }
    private Button button(LinearLayout parent,String title,Runnable action){
        Button button=new Button(activity);
        button.setAllCaps(false);
        button.setText(title);
        button.setOnClickListener(view->action.run());
        parent.addView(button);
        return button;
    }
    private Spinner spinner(LinearLayout parent,String label,String[] values){
        text(parent,label,false);
        Spinner spinner=new Spinner(activity);
        spinner.setContentDescription(label);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,values);
        spinner.setAdapter(adapter);
        parent.addView(spinner);
        return spinner;
    }
    private EditText field(LinearLayout parent,String label,String value,boolean secret){
        text(parent,label,false);
        EditText field=new EditText(activity);
        field.setSingleLine();
        field.setSaveEnabled(false);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setImeOptions(field.getImeOptions()|android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        if(secret)field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        field.setText(value);
        parent.addView(field);
        return field;
    }
    private void resetFilters(){
        filters.clear();
        for(int i=0;i<filterButtons.length;i++){
            options[i]=new String[0];
            filterButtons[i].setText(activity.getString(R.string.history_filter_value,FILTER_LABELS[i],
                activity.getString(R.string.history_filter_all)));
        }
    }
    private void chooseFilter(int index){
        ArrayList<String> entries=new ArrayList<>();
        entries.add(activity.getString(R.string.history_filter_all));
        java.util.Collections.addAll(entries,options[index]);
        String key=HistoryReport.DIMENSIONS[index];
        ArrayList<String> shown=new ArrayList<>();for(String value:entries)shown.add(label(key,value));
        new AlertDialog.Builder(activity).setTitle(FILTER_LABELS[index])
            .setItems(shown.toArray(new String[0]),(dialog,which)->{
                if(which==0)filters.remove(key);else filters.put(key,entries.get(which));
                filterButtons[index].setText(activity.getString(R.string.history_filter_value,FILTER_LABELS[index],shown.get(which)));
                clearReport("Select Refresh history to apply the filters.");
            }).setNegativeButton("Cancel",null).show();
    }

    private void refresh(){
        if(!visible)return;
        cancel();
        int request=generation;
        boolean shared=scope.getSelectedItemPosition()==1;
        String range=HistoryReport.PERIODS[period.getSelectedItemPosition()];
        String first=from.getText().toString().trim(),last=to.getText().toString().trim();
        Map<String,String> chosen=new LinkedHashMap<>(filters);
        results.removeAllViews();
        setStatus(shared?"Getting history from Home Assistant…":"Opening history on this device…");
        pending=worker.submit(()->{
            JSONObject data=null;
            String error=null;
            try{
                if(shared){
                    Map<String,String> query=new LinkedHashMap<>(chosen);
                    query.put("period",range);
                    if("custom".equals(range)){query.put("start",first);query.put("end",last);}
                    data=HistoryCache.fetch(activity,query);
                }else{
                    ZoneId zone=ZoneId.systemDefault();
                    data=LocalHistory.open(activity).read(new HistoryReport(range,first,last,chosen,LocalDate.now(zone),zone));
                }
            }catch(Exception failure){
                if(failure instanceof InterruptedException||Thread.currentThread().isInterrupted()){Thread.currentThread().interrupt();return;}
                error=shared?"No downloaded history for this selection. Connect to Home Assistant to load it, or choose an available downloaded period. This device’s own history also works offline."
                    :"Couldn’t open history on this device. Check the dates and try again.";
            }
            JSONObject report=data;
            String message=error;
            activity.runOnUiThread(()->{
                if(request!=generation||activity.isDestroyed())return;
                if(report!=null){render(report,shared);controls.setVisibility(View.GONE);filterToggle.setText("Filters ▾");}else setStatus(message);
            });
        });
    }

    private void render(JSONObject report,boolean shared){
        deviceNames=report.optJSONObject("device_names");
        long stamp=report.optLong("cached_ms",report.optLong("downloaded_ms",0));
        boolean downloaded=shared&&stamp>0&&!report.optBoolean("cache_unavailable");
        if(!downloaded)stamp=report.optLong("updated_ms",System.currentTimeMillis());
        String date=stamp>0?DateTimeFormatter.ofPattern("dd MMM uuuu HH:mm",Locale.UK).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(stamp)):"";
        versionLine.setText(InstalledVersion.display()+(date.isEmpty()?"":" - "+(downloaded?"Downloaded ":"Updated ")+date));
        java.util.List<String> notices=new ArrayList<>();
        double pending=report.optDouble("pending_seconds",0);
        if(shared){
            if(report.has("cached_ms"))notices.add("Downloaded history");
            if(report.optBoolean("cached_previous_period"))notices.add("Previous period shown — check the dates");
            if(pending>0)notices.add(duration(pending)+" waiting to sync");
            if(report.optBoolean("pending_unavailable"))notices.add("Some playback waiting to upload isn’t included");
            if(report.optBoolean("snapshot_may_be_stale"))notices.add("Waiting for updated Home Assistant totals");
            if(report.optBoolean("cache_unavailable"))notices.add("Couldn’t save a copy for offline viewing");
        }
        setStatus(android.text.TextUtils.join(" · ",notices));
        LinearLayout hero=panel(results);
        if(!Appearance.high(activity)&&!Appearance.light(activity))hero.setBackground(rounded(0xff244a35));
        text(hero,"TOTAL PLAYBACK",true).setTextSize(12);
        TextView amount=text(hero,duration(report.optDouble("seconds",0)),true);amount.setTextSize(36);
        text(hero,report.optString("from")+" – "+report.optString("to"),false).setTextColor(Appearance.muted(activity));
        JSONObject daily=report.optJSONObject("daily"),breakdowns=report.optJSONObject("breakdowns"),facets=report.optJSONObject("options");
        if(breakdowns!=null)for(String key:new String[]{"provider","device","type","genre"}){
            JSONObject values=breakdowns.optJSONObject(key);ArrayList<String> sorted=labels(values,false,"genre".equals(key));
            if(!sorted.isEmpty())text(hero,(key.equals("provider")?"Top app":key.equals("device")?"Top device":key.equals("type")?"Top content":"Top genre")+"  ·  "+label(key,sorted.get(0)),false);
        }
        section("Viewing over time",daily,"daily",true);
        addViewingHabits(report);
        addViewingHeatmap(report,shared);
        for(int k=0;k<filterButtons.length;k++){
            String key=HistoryReport.DIMENSIONS[k];JSONArray values=facets==null?null:facets.optJSONArray(key);
            ArrayList<String> choices=new ArrayList<>();
            if(values!=null)for(int n=0;n<Math.min(values.length(),100);n++)if(!key.equals("genre")||known(values.optString(n)))choices.add(values.optString(n));
            options[k]=choices.toArray(new String[0]);
        }
        for(String[] entry:new String[][]{{"provider","Apps used"},{"device","Devices used"},{"type","Content types"},{"film_genres","Film genres"},{"tv_genres","TV show genres"},{"genre","All genres"}})
            section(entry[1],breakdowns==null?null:breakdowns.optJSONObject(entry[0]),entry[0],false);
        LinearLayout log=panel(results);
        LinearLayout heading=new LinearLayout(activity);heading.setGravity(Gravity.CENTER_VERTICAL);log.addView(heading);
        TextView name=text(heading,"Recent activity",true);name.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        Button toggle=quickButton("Filters ▾");heading.addView(toggle,new LinearLayout.LayoutParams(-2,dp(44)));
        LinearLayout panel=new LinearLayout(activity);panel.setOrientation(LinearLayout.VERTICAL);panel.setVisibility(View.GONE);log.addView(panel);
        LinearLayout feed=new LinearLayout(activity);feed.setOrientation(LinearLayout.VERTICAL);log.addView(feed);
        JSONArray recent=report.optJSONArray("recent");
        Runnable draw=()->{if(pendingArtwork!=null)pendingArtwork.cancel(true);feed.removeAllViews();renderRecent(feed,report,shared);toggle.setText(recentFilters.isEmpty()?"Filters ▾":"Filters • ▾");};
        toggle.setOnClickListener(v->panel.setVisibility(panel.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
        for(String key:new String[]{"provider","device"}){
            java.util.TreeSet<String> available=new java.util.TreeSet<>();if(recent!=null)for(int n=0;n<recent.length();n++){JSONObject item=recent.optJSONObject(n);if(item!=null&&!item.optString(key).isEmpty())available.add(item.optString(key));}
            if(!available.contains(recentFilters.getOrDefault(key,"")))recentFilters.remove(key);
            String label=key.equals("provider")?"Source":"Device";
            Button choice=quickButton(label+": "+(recentFilters.containsKey(key)?label(key,recentFilters.get(key)):"All"));panel.addView(choice);
            choice.setOnClickListener(v->{ArrayList<String> values=new ArrayList<>();values.add("");values.addAll(available);String[] shown=new String[values.size()];for(int n=0;n<shown.length;n++)shown[n]=n==0?"All":label(key,values.get(n));new AlertDialog.Builder(activity).setTitle(label).setItems(shown,(d,n)->{if(n==0)recentFilters.remove(key);else recentFilters.put(key,values.get(n));choice.setText(label+": "+shown[n]);draw.run();}).show();});
        }
        draw.run();
    }
    private void renderRecent(LinearLayout log,JSONObject report,boolean shared){
        JSONArray recent=report.optJSONArray("recent");
        if(recent==null||recent.length()==0){text(log,"No activity in this range",false);return;}
        // Cached/offline history never causes provider requests. Respect the existing
        // external metadata switch and fetch only the bounded visible report's artwork.
        java.util.List<ArtworkRow> artwork=new ArrayList<>();
        java.util.List<TitleRow> titles=new ArrayList<>();
        boolean fresh=!report.has("cached_ms");
        boolean allowArtwork=fresh&&artworkAllowed();
        int shown=0;
        for(int k=0;k<recent.length()&&shown<RECENT_LIMIT;k++){
            JSONObject row=recent.optJSONObject(k);if(row==null)continue;
            boolean match=true;for(Map.Entry<String,String> filter:recentFilters.entrySet())if(!filter.getValue().equals(row.optString(filter.getKey())))match=false;
            if(!match)continue;shown++;
            String title=row.isNull("title")?"":row.optString("title");
            String videoId=SmartTubeDisplay.historyId(row);
            if(title.isEmpty())title=label("type",row.optString("type","Media activity"));
            long seen=(long)row.optDouble("last_seen",0);
            String time=seen>0&&seen<=Instant.now().getEpochSecond()+86400
                ?DateTimeFormatter.ofPattern("dd MMM HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(seen)):"Time unavailable";
            LinearLayout event=new LinearLayout(activity);event.setOrientation(LinearLayout.HORIZONTAL);event.setGravity(Gravity.CENTER_VERTICAL);event.setPadding(dp(7),dp(7),dp(7),dp(7));event.setBackground(rounded(Appearance.surface(activity)));event.setFocusable(true);event.setClickable(true);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(4),0,dp(4));log.addView(event,lp);
            JSONObject retained=row.optJSONObject("details");
            String poster=retained==null?"":retained.optString("poster_url","");
            android.graphics.Bitmap local=localHistoryThumbnail(row);
            if(!videoId.isEmpty()&&posterAllowed(SmartTubeDisplay.thumbnail(videoId)))poster=SmartTubeDisplay.thumbnail(videoId);
            final android.widget.ImageView externalImage=new android.widget.ImageView(activity);
            if(local!=null)showLocalHistoryThumbnail(event,local,104);
            else if(allowArtwork&&!row.isNull("title")&&(SmartTubeDisplay.validThumbnail(poster)||(shared&&MetadataEnricher.validHistoryPoster(poster)))&&posterAllowed(poster)){
                android.widget.ImageView image=externalImage;
                image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                image.setVisibility(View.GONE);event.addView(image,new LinearLayout.LayoutParams(0,0));
                artwork.add(new ArtworkRow(poster,image));
            }
            LinearLayout copy=new LinearLayout(activity);copy.setOrientation(LinearLayout.VERTICAL);
            event.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
            TextView titleText=text(copy,title,true);
            if(fresh&&!videoId.isEmpty()&&SmartTubeDisplay.needsTitle(title))titles.add(new TitleRow(videoId,titleText));
            text(copy,row.optString("provider")+" · "+label("device",row.optString("device"))+" · "+time+" · "+duration(row.optDouble("seconds",0))+(row.optBoolean("pending")?" · Unsynced":"")+"  ›",false).setTextColor(Appearance.muted(activity));
            event.setOnClickListener(v->{JSONObject details=row.optJSONObject("details");StringBuilder message=new StringBuilder(row.optString("provider")+" · "+time+" · "+duration(row.optDouble("seconds",0)));
                if(details!=null){
                    if(!details.optString("release_date","").isEmpty())message.append("\nReleased: ").append(details.optString("release_date"));
                    if(details.optDouble("rating",0)>0)message.append(" · Rating ").append(details.optDouble("rating")).append("/10");
                    String synopsis=details.optString("synopsis","");
                    message.append("\n\n").append(synopsis.isEmpty()?"Synopsis was not retained for this activity.":synopsis);
                    JSONArray genres=details.optJSONArray("genres");
                    if(genres!=null&&genres.length()>0){message.append("\n\nGenres: ");for(int n=0;n<genres.length();n++){if(n>0)message.append(", ");message.append(genres.optString(n));}}
                    if(!details.optString("director","").isEmpty())message.append("\n\nDirector: ").append(details.optString("director"));
                    if(!details.optString("cast","").isEmpty())message.append("\n\nCast: ").append(details.optString("cast"));
                    String source=details.optString("source","");
                    if("TMDB".equals(source))message.append("\n\nThis product uses the TMDB API but is not endorsed or certified by TMDB.");
                    else if("TVmaze".equals(source))message.append("\n\nMetadata: TVmaze · CC BY-SA");
                    else if(!source.isEmpty())message.append("\n\nMetadata: ").append(source);
                }else message.append("\n\nSynopsis was not retained for this activity.");
                if(!videoId.isEmpty()&&!titleText.getText().toString().equals(row.optString("title")))message.append("\n\nTitle: YouTube Data API (live lookup)");
                android.graphics.Bitmap displayed=local;
                if(displayed==null&&externalImage.getDrawable() instanceof android.graphics.drawable.BitmapDrawable)displayed=((android.graphics.drawable.BitmapDrawable)externalImage.getDrawable()).getBitmap();
                AlertDialog.Builder dialog=new AlertDialog.Builder(activity).setTitle(titleText.getText()).setPositiveButton("Close",null);
                if(displayed!=null){
                    LinearLayout body=new LinearLayout(activity);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(16),dp(8),dp(16),dp(8));
                    showLocalHistoryThumbnail(body,displayed,192);
                    if(local==null&&!videoId.isEmpty())message.append("\n\nThumbnail: YouTube (live display)");text(body,message.toString(),false);
                    android.widget.ScrollView scroll=new android.widget.ScrollView(activity);scroll.addView(body);dialog.setView(scroll);
                }else dialog.setMessage(message.toString());
                dialog.show();});
        }
        if(shown==0)text(log,"No matching activity",false);
        loadArtwork(artwork,titles,generation);
    }
    private ArrayList<String> labels(JSONObject values,boolean chronological,boolean genres){
        ArrayList<String> labels=new ArrayList<>();
        if(values!=null)for(Iterator<String> it=values.keys();it.hasNext()&&labels.size()<730;){
            String key=it.next();if((!genres||known(key))&&(chronological||values.optDouble(key,0)>0))labels.add(key);
        }
        if(chronological)java.util.Collections.sort(labels);else labels.sort((a,b)->Double.compare(values.optDouble(b),values.optDouble(a)));
        return labels;
    }
    private void section(String heading,JSONObject values,String key,boolean chronological){
        LinearLayout card=panel(results);text(card,heading,true);
        boolean genres=key.contains("genre");
        ArrayList<String> names=labels(values,chronological,genres);
        if(names.isEmpty()){text(card,genres?"No genres recorded yet":"No activity in this range",false);return;}
        if(chronological){addDailyChart(card,values,names);return;}
        double max=1,sum=0;for(String name:names){max=Math.max(max,values.optDouble(name,0));sum+=values.optDouble(name,0);}
        if(!genres&&sum>0)addDonut(card,values,names,sum);
        for(int n=0;n<Math.min(names.size(),100);n++){
            String name=names.get(n);double value=values.optDouble(name,0);text(card,label(key,name)+"  ·  "+duration(value),false);
            ProgressBar bar=new ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal);bar.setProgressTintList(ColorStateList.valueOf(COLORS[n%COLORS.length]));bar.setMax(1000);bar.setProgress((int)Math.round(1000*value/max));bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);card.addView(bar,new LinearLayout.LayoutParams(-1,dp(8)));
        }
        if(genres)text(card,"Only known genres are shown. A title can have more than one genre.",false).setTextColor(Appearance.muted(activity));
    }
    private void addDonut(LinearLayout card,JSONObject values,ArrayList<String> labels,double sum){
        View chart=new View(activity){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas){
                float size=Math.min(getWidth(),getHeight())-dp(14),cx=getWidth()/2f,cy=getHeight()/2f,r=size/2;
                RectF rect=new RectF(cx-r,cy-r,cx+r,cy+r);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(17));
                float start=-90;for(int i=0;i<labels.size();i++){float sweep=(float)(360*values.optDouble(labels.get(i),0)/sum);paint.setColor(COLORS[i%COLORS.length]);canvas.drawArc(rect,start,sweep,false,paint);start+=sweep;}
                paint.setStyle(Paint.Style.FILL);paint.setColor(Appearance.foreground(activity));paint.setTextSize(dp(24));paint.setTextAlign(Paint.Align.CENTER);canvas.drawText(String.valueOf(labels.size()),cx,cy+dp(7),paint);
            }
        };
        chart.setContentDescription("Playback distribution, "+labels.size()+" categories");card.addView(chart,new LinearLayout.LayoutParams(-1,dp(126)));
    }
    private void addDailyChart(LinearLayout card,JSONObject values,ArrayList<String> labels){
        int stride=Math.max(1,(labels.size()+30)/31);
        ArrayList<String> dates=new ArrayList<>();ArrayList<Double> points=new ArrayList<>();double peak=0;
        for(int i=0;i<labels.size();i+=stride){double seconds=0;int end=Math.min(labels.size(),i+stride);for(int j=i;j<end;j++)seconds+=Math.max(0,values.optDouble(labels.get(j),0));dates.add(LocalDate.parse(labels.get(i)).format(DateTimeFormatter.ofPattern("dd MMM")));points.add(seconds/3600);peak=Math.max(peak,seconds/3600);}
        double raw=Math.max(peak/4,.025),m=Math.pow(10,Math.floor(Math.log10(raw))),tick=10*m;
        for(double n:new double[]{1,2,2.5,5,10})if(n*m>=raw){tick=n*m;break;}
        final double scale=tick*4;
        HorizontalScrollView scroll=new HorizontalScrollView(activity);scroll.setFillViewport(true);card.addView(scroll);
        View chart=new View(activity){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas){
                float left=dp(43),top=dp(12),bottom=getHeight()-dp(29),width=getWidth()-left-dp(8);
                paint.setTextSize(dp(10));paint.setTextAlign(Paint.Align.RIGHT);
                for(int j=0;j<=4;j++){float y=bottom-(bottom-top)*j/4f;paint.setColor(Appearance.border(activity));canvas.drawLine(left,y,getWidth(),y,paint);paint.setColor(Appearance.muted(activity));canvas.drawText(new java.text.DecimalFormat("0.###").format(scale*j/4)+"h",left-dp(4),y+dp(3),paint);}
                float step=width/points.size();paint.setTextAlign(Paint.Align.CENTER);
                for(int j=0;j<points.size();j++){float cx=left+(j+.5f)*step,height=(float)((bottom-top)*points.get(j)/scale);paint.setColor(Appearance.accent(activity));canvas.drawRoundRect(cx-step*.32f,bottom-height,cx+step*.32f,bottom,dp(3),dp(3),paint);paint.setColor(Appearance.muted(activity));canvas.drawText(dates.get(j),cx,bottom+dp(17),paint);}
            }
        };
        chart.setContentDescription("Viewing over time in hours, "+points.size()+" bars, peak "+duration(peak*3600));chart.setMinimumWidth(dp(43+Math.max(5,points.size())*52));scroll.addView(chart,new android.widget.FrameLayout.LayoutParams(-1,dp(180)));
        if(stride>1)text(card,"Hours per "+stride+"-day group; date marks group start",false);
    }

    static double[] viewingMinutes(JSONObject report){
        JSONObject data=report.optJSONObject("video_hours");
        if(data==null)return null;
        JSONArray seconds=data.optJSONArray("seconds");
        int days=data.optInt("days",0);
        double unknown=data.optDouble("unknown_seconds",-1);
        if(seconds==null||seconds.length()!=24||days<1||days>730||!Double.isFinite(unknown)||unknown<0)return null;
        double[] minutes=new double[24];
        for(int i=0;i<24;i++){
            double value=seconds.optDouble(i,-1);
            if(!Double.isFinite(value)||value<0)return null;
            minutes[i]=value/60/days;
        }
        return minutes;
    }
    static int peakHour(double[] minutes){
        int peak=-1;
        for(int i=0;i<minutes.length;i++)if(minutes[i]>0&&(peak<0||minutes[i]>minutes[peak]))peak=i;
        return peak;
    }
    private static String clockHour(int hour){return String.format(Locale.ROOT,"%02d:00",hour%24);}
    private void addViewingHabits(JSONObject report){
        LinearLayout card=panel(results);text(card,"Viewing habits",true);
        double[] minutes=viewingMinutes(report);
        if(minutes==null){text(card,"Hourly viewing history isn’t available yet. Update the Home Assistant History integration.",false);return;}
        JSONObject data=report.optJSONObject("video_hours");
        double unknown=data.optDouble("unknown_seconds");
        int days=data.optInt("days");
        int peak=peakHour(minutes);
        boolean partial=unknown>0.001;
        text(card,"Video only · Average recorded minutes per day · "+days+" calendar days · "+report.optString("zone"),false).setTextColor(Appearance.muted(activity));
        if(partial)text(card,"Partial coverage · "+duration(unknown)+" of video playback has no retained clock hour. Averages are minimum recorded values.",false).setTextColor(Appearance.muted(activity));
        if(peak<0){text(card,partial?"No hourly records available for this range yet.":"No recorded video playback in this range.",false);return;}
        String peakLabel=(partial?"Busiest recorded hour":"Most popular viewing hour")+" · "+clockHour(peak)+" – "+clockHour(peak+1);
        text(card,peakLabel,true);
        double raw=Math.max(minutes[peak]/4,.025),m=Math.pow(10,Math.floor(Math.log10(raw))),tick=10*m;
        for(double n:new double[]{1,2,2.5,5,10})if(n*m>=raw){tick=n*m;break;}
        final double scale=tick*4;
        final java.text.DecimalFormat format=new java.text.DecimalFormat("0.##");
        View chart=new View(activity){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas){
                float left=dp(42),top=dp(12),bottom=getHeight()-dp(24),width=getWidth()-left-dp(6);
                if(width<=0||bottom<=top)return;
                paint.setTextSize(dp(10));paint.setTextAlign(Paint.Align.RIGHT);
                for(int j=0;j<=4;j++){
                    float y=bottom-(bottom-top)*j/4f;paint.setColor(Appearance.border(activity));canvas.drawLine(left,y,getWidth(),y,paint);
                    paint.setColor(Appearance.muted(activity));canvas.drawText(format.format(scale*j/4),left-dp(4),y+dp(3),paint);
                }
                float step=width/24;paint.setTextAlign(Paint.Align.CENTER);
                for(int h=0;h<24;h++){
                    float cx=left+(h+.5f)*step,height=(float)((bottom-top)*minutes[h]/scale);
                    if(height>0){
                        paint.setColor(h==peak?Appearance.accent(activity):COLORS[1]);
                        canvas.drawRoundRect(cx-step*.36f,bottom-height,cx+step*.36f,bottom,dp(2),dp(2),paint);
                    }
                    if(h%4==0){paint.setColor(Appearance.muted(activity));canvas.drawText(String.format(Locale.ROOT,"%02d",h),cx,bottom+dp(15),paint);}
                }
            }
        };
        StringBuilder accessible=new StringBuilder("Average recorded video minutes per day. ").append(peakLabel);
        for(int h=0;h<24;h++)accessible.append("; ").append(clockHour(h)).append(": ").append(format.format(minutes[h])).append(" min");
        chart.setContentDescription(accessible.toString());
        chart.setFocusable(true);chart.setOnClickListener(v->{
            StringBuilder details=new StringBuilder();
            for(int h=0;h<24;h++)details.append(clockHour(h)).append(" – ").append(clockHour(h+1)).append("   ").append(format.format(minutes[h])).append(" min\n");
            new AlertDialog.Builder(activity).setTitle("Average video minutes per day").setMessage(details.toString()).setPositiveButton("Close",null).show();
        });
        card.addView(chart,new LinearLayout.LayoutParams(-1,dp(175)));
        text(card,"Select chart for hourly values · Includes films, TV shows, online video and live TV",false).setTextColor(Appearance.muted(activity));
    }

    // The device-local report supplies exact clock buckets; never infer a heatmap from marginals.
    static double[][] viewingHeatmap(JSONObject report){
        JSONArray rows=report.optJSONArray("video_week_hours");
        if(rows==null){JSONObject insights=report.optJSONObject("insights");if(insights!=null)rows=insights.optJSONArray("heatmap");}
        if(rows==null||rows.length()!=7)return null;
        double[][] cells=new double[7][24];
        for(int d=0;d<7;d++){
            JSONArray row=rows.optJSONArray(d);
            if(row==null||row.length()!=24)return null;
            for(int h=0;h<24;h++){
                double v=row.optDouble(h,-1);
                if(!Double.isFinite(v)||v<0)return null;
                cells[d][h]=v;
            }
        }
        return cells;
    }
    private void addViewingHeatmap(JSONObject report,boolean shared){
        LinearLayout card=panel(results);text(card,"Viewing heatmap",true);
        final double[][] cells=viewingHeatmap(report);
        if(cells==null){
            text(card,shared?"Weekday/hour data is not available in this household report yet.":"No weekday/hour data available.",false).setTextColor(Appearance.muted(activity));
            return;
        }
        JSONObject hours=report.optJSONObject("video_hours");
        double unknown=hours==null?Double.NaN:hours.optDouble("unknown_seconds",Double.NaN);
        if(!Double.isFinite(unknown)||unknown<0)text(card,"Clock-hour coverage is not reported. Cells show recorded values only.",false).setTextColor(Appearance.muted(activity));
        else if(unknown>0.001)text(card,"Partial coverage · "+duration(unknown)+" has no retained clock hour.",false).setTextColor(Appearance.muted(activity));
        final String[] days={"Mon","Tue","Wed","Thu","Fri","Sat","Sun"};
        double peak=0;
        for(double[] row:cells)for(double value:row)peak=Math.max(peak,value);
        if(peak==0){text(card,"No video playback with recorded weekday/hour data in this range.",false);return;}
        final double maximum=peak;
        text(card,"Video only · Recorded time by local weekday and hour · "+report.optString("zone"),false).setTextColor(Appearance.muted(activity));
        View chart=new View(activity){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas c){
                float left=dp(35),top=dp(22),w=(getWidth()-left-dp(5))/24f,h=(getHeight()-top-dp(5))/7f;
                if(w<=0||h<=0)return;
                paint.setTextSize(dp(10));paint.setTextAlign(Paint.Align.CENTER);
                for(int hour=0;hour<24;hour+=4){
                    paint.setColor(Appearance.muted(activity));c.drawText(String.format(Locale.ROOT,"%02d",hour),left+(hour+.5f)*w,dp(14),paint);
                }
                for(int d=0;d<7;d++){
                    float y=top+d*h;
                    paint.setTextAlign(Paint.Align.RIGHT);paint.setColor(Appearance.muted(activity));c.drawText(days[d],left-dp(4),y+h*.66f,paint);
                    for(int hour=0;hour<24;hour++){
                        float x=left+hour*w;
                        paint.setColor(Appearance.border(activity));paint.setAlpha(115);c.drawRoundRect(x,y,x+w-dp(1),y+h-dp(2),dp(1),dp(1),paint);
                        if(cells[d][hour]>0){
                            paint.setColor(Appearance.accent(activity));paint.setAlpha(70+(int)(185*cells[d][hour]/maximum));
                            c.drawRoundRect(x,y,x+w-dp(1),y+h-dp(2),dp(1),dp(1),paint);
                        }
                        paint.setAlpha(255);
                    }
                }
            }
        };
        chart.setContentDescription("Viewing heatmap. Select to read recorded times for each weekday and hour.");
        chart.setFocusable(true);
        chart.setOnClickListener(v->new AlertDialog.Builder(activity).setTitle("Choose a weekday").setItems(days,(dialog,d)->{
            StringBuilder message=new StringBuilder();
            for(int h=0;h<24;h++)message.append(clockHour(h)).append(" – ").append(clockHour(h+1)).append("   ").append(duration(cells[d][h])).append("\n");
            new AlertDialog.Builder(activity).setTitle(days[d]+" · Recorded viewing").setMessage(message.toString()).setPositiveButton("Close",null).show();
        }).setNegativeButton("Cancel",null).show());
        card.addView(chart,new LinearLayout.LayoutParams(-1,dp(190)));
        text(card,"Darker cells indicate more recorded viewing. Select the chart for exact times.",false).setTextColor(Appearance.muted(activity));
    }

    private static String duration(double seconds){
        double n=Double.isFinite(seconds)?Math.max(0,seconds):0;
        if(n<60)return Math.round(n)+" sec";
        if(n<3600)return new java.text.DecimalFormat("0.#").format(n/60)+" min";
        long minutes=Math.round(n/60);return String.format(Locale.getDefault(),"%d h %02d min",minutes/60,minutes%60);
    }

    private void cancel(){
        generation++;
        if(pending!=null){pending.cancel(true);if(pending instanceof Runnable)worker.remove((Runnable)pending);}
        pending=null;
        if(pendingArtwork!=null){pendingArtwork.cancel(true);if(pendingArtwork instanceof Runnable)artworkWorker.remove((Runnable)pendingArtwork);}
        pendingArtwork=null;
    }
    private void clearReport(String message){
        cancel();
        if(results!=null)results.removeAllViews();
        if(status!=null)setStatus(message);
    }
    void show(){
        if(visible)return;
        visible=true;scopeSelection=1;periodSelection=3;scope.setSelection(1);period.setSelection(3);paintQuickPeriods();resetFilters();controls.setVisibility(View.GONE);filterToggle.setText("Filters ▾");
        versionLine.setText(InstalledVersion.display());
        refresh();
    }
    void hide(){visible=false;clearReport("");versionLine.setText(InstalledVersion.display());}
    void close(){visible=false;cancel();worker.shutdownNow();artworkWorker.shutdownNow();deviceNames=null;results.removeAllViews();}
}
