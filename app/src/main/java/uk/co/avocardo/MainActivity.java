package uk.co.avocardo;

import android.app.Activity;
import android.content.*;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;
import org.json.JSONArray;

public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private int revealedSecretFields;
    private static final int NETWORK_WIFI_PERMISSION=82,NETWORK_BACKGROUND_PERMISSION=83;
    private EditText homeWifiField;
    private TextView networkRuleInfo;
    private void credentialSaveFailed(){new android.app.AlertDialog.Builder(this).setTitle("Couldn’t save your settings").setMessage("Your settings haven’t been saved. Reopen AvoCARDo and try again. Keep MQTT switched off until saving works.").setPositiveButton("OK",null).show();}
    /** Keep private settings out of view-state, autofill and optional IME learning. */
    private static void protectPrivateField(EditText field){
        field.setSaveEnabled(false);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setImeOptions(field.getImeOptions()|android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
    }
    private boolean tvLayout;
    private ScrollView pageScroll;
    private LinearLayout pageRoot;
    private TextView pageHeading,sourceHealth,connectionHealth,connectionTechnical,offlineHealth;
    private Button menuButton,welcomeRefresh;
    private FrameLayout navigationBody;
    private LinearLayout drawerOverlay,drawerPanel,drawerRows;
    private boolean drawerOpen,tvDrawerRightHeld;
    private final java.util.Map<String,View> tvPageFocus=new java.util.HashMap<>();
    private final java.util.LinkedHashMap<String,Button> drawerItems=new java.util.LinkedHashMap<>();
    private static final String[] DRAWER_ORDER={"Welcome","History","Monitoring","Media sources","Offline recording","MQTT connection","Backup and restore","Diagnostics & updates","About and licences","Appearance & accessibility","Privacy"};
    private static final String[] DRAWER_ICONS={"⌂","▥","◉","▤","⇄","↔","▣","≡","ⓘ","Aa","◇"};
    private android.graphics.drawable.GradientDrawable menuShape(int fill,int edge){
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();
        d.setColor(fill);d.setCornerRadius(SoftUi.corner(this));
        if(edge!=0)d.setStroke(dp(2),edge);
        return d;
    }
    private void styleDrawerRow(Button b,boolean selected){
        int base=Appearance.background(this),surface=Appearance.surface(this);
        int selectedFill=SoftUi.soft(this);
        if(Appearance.high(this))selectedFill=surface;
        int fill=selected?selectedFill:base;
        android.graphics.drawable.StateListDrawable bg=new android.graphics.drawable.StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_focused},menuShape(surface,GREEN));
        bg.addState(new int[]{android.R.attr.state_pressed},menuShape(surface,GREEN));
        bg.addState(new int[]{},menuShape(fill,selected?GREEN:0));
        b.setBackgroundTintList(null);b.setBackground(bg);
        b.setTextColor(selected?GREEN:WHITE);
        b.setSelected(selected);
    }
    private void drawerGroup(String name){
        TextView group=label(name,12,MUTED);group.setTypeface(null,android.graphics.Typeface.BOLD);
        group.setPadding(dp(12),dp(12),dp(12),dp(6));drawerRows.addView(group);
        group.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);if(Build.VERSION.SDK_INT>=28)group.setAccessibilityHeading(true);
    }
    private void buildDrawer(){
        drawerOverlay=new LinearLayout(this);drawerOverlay.setOrientation(LinearLayout.HORIZONTAL);
        drawerOverlay.setBackgroundColor(0x99000000);drawerOverlay.setVisibility(View.GONE);
        drawerPanel=new LinearLayout(this);drawerPanel.setOrientation(LinearLayout.VERTICAL);
        drawerPanel.setBackgroundColor(Appearance.background(this));drawerPanel.setPadding(dp(12),dp(10),dp(12),dp(12));
        drawerPanel.setClickable(true);drawerPanel.setElevation(dp(8));
        int available=getResources().getDisplayMetrics().widthPixels;
        int panelWidth=Math.min(dp(tvLayout?420:360),Math.round(available*(tvLayout?.60f:.88f)));
        drawerOverlay.addView(drawerPanel,new LinearLayout.LayoutParams(panelWidth,-1));
        View dismissArea=new View(this);dismissArea.setContentDescription("Close navigation menu");
        dismissArea.setOnClickListener(v->closeDrawer());dismissArea.setFocusable(false);
        dismissArea.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        drawerOverlay.addView(dismissArea,new LinearLayout.LayoutParams(0,-1,1));
        TextView heading=label("Navigation",18,GREEN);heading.setTypeface(null,android.graphics.Typeface.BOLD);drawerPanel.addView(heading);
        View rule=new View(this);rule.setBackgroundColor(Appearance.border(this));drawerPanel.addView(rule,new LinearLayout.LayoutParams(-1,dp(1)));
        ScrollView scroll=VisibleScrollbars.create(this);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(true);
        drawerPanel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        drawerRows=new LinearLayout(this);drawerRows.setOrientation(LinearLayout.VERTICAL);scroll.addView(drawerRows);
        for(int i=0;i<DRAWER_ORDER.length;i++){
            final String name=DRAWER_ORDER[i];
            if(!pages.containsKey(name)&&!"History".equals(name))throw new IllegalStateException("Missing navigation page");
            if(i==0)drawerGroup("Everyday");
            if(i==2)drawerGroup("Device & monitoring");
            if(i==7)drawerGroup("Help & information");
            if(i==9)drawerGroup("App preferences");
            Button item=new Button(this);item.setId(View.generateViewId());item.setAllCaps(false);
            item.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);item.setPadding(dp(12),dp(8),dp(10),dp(8));
            item.setTextSize(tvLayout?18:16);item.setText(DRAWER_ICONS[i]+"   "+name);
            item.setContentDescription(name);item.setMinimumHeight(dp(48));item.setFocusable(true);
            LinearLayout.LayoutParams row=new LinearLayout.LayoutParams(-1,-2);row.bottomMargin=dp(4);
            drawerRows.addView(item,row);drawerItems.put(name,item);
            item.setOnClickListener(v->{closeDrawer(false,false);showPage(name);if(tvLayout&&!"History".equals(name))restoreTvPageFocus(true);});
            styleDrawerRow(item,name.equals(currentPage));
        }
        View supportDivider=new View(this);supportDivider.setBackgroundColor(Appearance.border(this));
        LinearLayout.LayoutParams supportLine=new LinearLayout.LayoutParams(-1,dp(1));supportLine.topMargin=dp(10);supportLine.bottomMargin=dp(8);drawerRows.addView(supportDivider,supportLine);
        Button support=new Button(this);support.setId(View.generateViewId());support.setAllCaps(false);
        support.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);support.setPadding(dp(12),dp(8),dp(10),dp(8));support.setTextSize(tvLayout?18:16);
        support.setText(R.string.main_support_avocardo);support.setContentDescription("Support AvoCARDo, opens GitHub Sponsors in browser");support.setMinimumHeight(dp(48));support.setFocusable(true);
        drawerRows.addView(support,actionSpacing());styleDrawerRow(support,false);support.setTextColor(GREEN);
        support.setOnClickListener(v->{closeDrawer();try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://github.com/sponsors/BazzForge")));}catch(android.content.ActivityNotFoundException e){Toast.makeText(this,"Open github.com/sponsors/BazzForge in your browser",Toast.LENGTH_LONG).show();}});
        Button previous=menuButton;
        for(Button item:drawerItems.values()){
            previous.setNextFocusDownId(item.getId());item.setNextFocusUpId(previous.getId());
            previous=item;
        }
        previous.setNextFocusDownId(support.getId());support.setNextFocusUpId(previous.getId());support.setNextFocusDownId(support.getId());
        navigationBody.addView(drawerOverlay,new FrameLayout.LayoutParams(-1,-1));
    }
    private void closeDrawer(){closeDrawer(true,false);}
    private void closeDrawer(boolean restoreFocus,boolean fallback){
        if(!drawerOpen)return;
        drawerOpen=false;drawerOverlay.setVisibility(View.GONE);
        pageScroll.setVisibility(View.VISIBLE);pageScroll.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        if(tvLayout){welcomeRefresh.setFocusable(true);welcomeRefresh.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);}
        menuButton.setText("☰");menuButton.setContentDescription("Open navigation menu");menuButton.setNextFocusDownId(View.NO_ID);
        menuButton.requestFocus();
        if(tvLayout&&restoreFocus)restoreTvPageFocus(fallback);
        if(uiResumed)restartUiRefresh();
    }
    private View nowPlayingCard;
    private static final String STATE_PAGE="navigation_page";
    private final java.util.LinkedHashMap<String,LinearLayout> pages=new java.util.LinkedHashMap<>();
    private String currentPage="Welcome";

    private void finishPage(String name){
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int start=pages.size();
        while(pageRoot.getChildCount()>start){
            View child=pageRoot.getChildAt(start);
            pageRoot.removeViewAt(start);
            page.addView(child);
        }
        pageRoot.addView(page);
        pages.put(name,page);
    }

    private HistoryPage historyPage;
    private LinearLayout tmdbLogoHost;
    private boolean tmdbLogoLoaded;
    private void prepareLazyPage(String name,LinearLayout selected){
        if("History settings".equals(name)&&historyPage==null){
            historyPage=new HistoryPage(this,visibleSection(selected,null));
            normalizeActionSpacing(selected);styleTvControls(selected);
        }
        if("About and licences".equals(name)&&tmdbLogoHost!=null&&!tmdbLogoLoaded){
            tmdbLogoLoaded=true;addTmdbLogo(tmdbLogoHost);
        }
    }
    private void releaseTmdbLogo(){
        if(tmdbLogoHost!=null&&tmdbLogoLoaded){
            if(tmdbLogo!=null){tmdbLogoHost.removeView(tmdbLogo);tmdbLogo.destroy();tmdbLogo=null;}
            tmdbLogoHost.removeAllViews();tmdbLogoLoaded=false;
        }
    }
    private void releasePlayerArtwork(){
        if(image==null)return;
        if(priorArt!=null||image.getDrawable()!=null){++artworkGeneration;priorArt=null;image.setImageDrawable(null);image.setVisibility(View.GONE);}
    }

    private void showPage(String name){
        if("History".equals(name)){
            if(!pages.containsKey(currentPage)||"History settings".equals(currentPage))showNativePage("Welcome");
            Intent dashboard=new Intent(this,HistoryDashboardActivity.class);
            startActivityForResult(dashboard,HISTORY_DASHBOARD);
            return;
        }
        showNativePage(name);
    }

    private void showNativePage(String name){
        LinearLayout selected=pages.get(name);
        if(selected==null)return;
        dismissFieldKeyboard();
        prepareLazyPage(name,selected);
        if(!"About and licences".equals(name))releaseTmdbLogo();
        if(!"Welcome".equals(name))releasePlayerArtwork();
        if(historyPage!=null&&!"History settings".equals(name))historyPage.hide();
        String previous=currentPage;currentPage=name;
        if(!previous.equals(name)){Button old=drawerItems.get(previous),next=drawerItems.get(name);if(old!=null)styleDrawerRow(old,false);if(next!=null)styleDrawerRow(next,true);}
        for(LinearLayout page:pages.values())page.setVisibility(page==selected?View.VISIBLE:View.GONE);
        updateNowPlayingVisibility();
        pageHeading.setText(name.equals("Welcome")?"AvoCARDo":name);
        if(welcomeRefresh!=null)welcomeRefresh.setVisibility("Welcome".equals(name)?View.VISIBLE:View.GONE);
        menuButton.requestFocus();
        pageScroll.scrollTo(0,0);
        if(uiResumed){restartUiRefresh();if(historyPage!=null&&"History settings".equals(name))historyPage.show();if("Welcome".equals(name)||"Diagnostics & updates".equals(name))checkGitHubUpdate(false);}
    }

    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);
        state.putString(STATE_PAGE,currentPage);
    }
    private void dismissFieldKeyboard(){
        View focused=getCurrentFocus();
        if(focused instanceof EditText){
            android.view.inputmethod.InputMethodManager input=getSystemService(android.view.inputmethod.InputMethodManager.class);
            if(input!=null)input.hideSoftInputFromWindow(focused.getWindowToken(),0);
            focused.clearFocus();
        }
    }

    private void showMenu(){
        if(drawerOpen){closeDrawer();return;}
        dismissFieldKeyboard();
        drawerOpen=true;handler.removeCallbacks(update);syncTechnicalDiagnostics();
        if(tvLayout){welcomeRefresh.setFocusable(false);welcomeRefresh.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
        // Hide the current page from focus and accessibility while the drawer is open.
        pageScroll.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        pageScroll.setVisibility(View.INVISIBLE);
        // Selection styling is updated when navigating, not on every drawer open.
        drawerOverlay.setVisibility(View.VISIBLE);
        menuButton.setText("×");menuButton.setContentDescription("Close navigation menu");
        Button selected=drawerItems.get(currentPage);
        Button first=drawerItems.get(DRAWER_ORDER[0]);menuButton.setNextFocusDownId(first.getId());
        Button target=selected!=null?selected:first;
        target.requestFocus();
        if(tvLayout)revealTvFocus(target);
    }
    private static boolean inside(View child,View parent){
        if(child==null||parent==null)return false;
        for(View v=child;v!=null;){
            if(v==parent)return true;
            android.view.ViewParent next=v.getParent();
            v=next instanceof View?(View)next:null;
        }
        return false;
    }
    private boolean restoreTvPageFocus(boolean fallback){
        if(drawerOpen)return false;
        View remembered=tvPageFocus.get(currentPage);
        if(remembered!=null&&inside(remembered,pages.get(currentPage))&&remembered.isShown()
            &&remembered.isEnabled()&&remembered.isFocusable()&&remembered.requestFocus()){
            revealTvFocus(remembered);return true;
        }
        tvPageFocus.remove(currentPage);
        return fallback&&focusPageStart();
    }
    /** TV only: enter the visible page instead of letting geometry select a distant action. */
    private View firstTvAction(View view){
        if(view==null||view.getVisibility()!=View.VISIBLE||!view.isEnabled())return null;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){View action=firstTvAction(group.getChildAt(i));if(action!=null)return action;}
        }
        if(view.isFocusable()&&(view instanceof Button||view instanceof EditText||view instanceof Spinner||view instanceof android.widget.SeekBar||view instanceof android.widget.ImageButton))return view;
        return null;
    }
    private void revealTvFocus(View target){
        target.post(()->{if(target.hasFocus()&&target.isShown())target.requestRectangleOnScreen(new android.graphics.Rect(0,0,target.getWidth(),target.getHeight()),false);});
    }
    private boolean focusPageStart(){
        if(drawerOpen)return false;
        View first=firstTvAction(pages.get(currentPage));
        if(first==null||!first.requestFocus())return false;
        revealTvFocus(first);return true;
    }
    @Override public boolean dispatchKeyEvent(KeyEvent event){
        if(tvLayout&&event.getKeyCode()==KeyEvent.KEYCODE_DPAD_RIGHT&&tvDrawerRightHeld){
            if(event.getAction()==KeyEvent.ACTION_UP){tvDrawerRightHeld=false;return true;}
            if(event.getRepeatCount()>0)return true;
            tvDrawerRightHeld=false;
        }
        if(tvLayout&&menuButton!=null&&event.getAction()==KeyEvent.ACTION_DOWN){
            int key=event.getKeyCode();View focused=getCurrentFocus();
            if(drawerOpen){
                // Keep horizontal movement inside the single-column drawer. Right returns to the page.
                if(key==KeyEvent.KEYCODE_DPAD_RIGHT){if(event.getRepeatCount()==0){tvDrawerRightHeld=true;closeDrawer(true,true);}return true;}
                if(key==KeyEvent.KEYCODE_DPAD_LEFT)return true;
            }else if(key==KeyEvent.KEYCODE_DPAD_DOWN&&(focused==menuButton||focused==welcomeRefresh)){
                if(restoreTvPageFocus(true))return true;
            }else if(key==KeyEvent.KEYCODE_DPAD_UP&&focused!=null&&focused==firstTvAction(pages.get(currentPage))&&!(focused instanceof EditText)){
                if(menuButton.requestFocus())return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }
    @Override public void onBackPressed(){
        if(drawerOpen){closeDrawer();return;}
        if(!"Welcome".equals(currentPage)){showPage("Welcome");if(tvLayout)restoreTvPageFocus(false);return;}
        super.onBackPressed();
    }
    private void updateNowPlayingVisibility(){
        if(nowPlayingCard==null)return;
        MediaListener.Snapshot snapshot=MediaListener.latest;
        JSONObject state=snapshot.state;
        boolean playing="Welcome".equals(currentPage)&&prefs.getBoolean("monitor",true)
            &&"playing".equals(state.optString("state"))&&!state.optString("app").isEmpty()
            &&MonitoringPolicy.freshCapture(state.has("captured_at_ms"),snapshot.capturedElapsed,android.os.SystemClock.elapsedRealtime());
        nowPlayingCard.setVisibility(playing?View.VISIBLE:View.GONE);
        if(!playing)releasePlayerArtwork();
    }
    private void updateDashboard(){
        updateNowPlayingVisibility();
        if(sourceHealth==null)return;
        String[] names={"Plex","Spotify","SmartTube","TiviMate","YouTube","Grayjay","AntennaPod","Smart AudioBook Player"};
        String[] keys={"monitor_plex","monitor_spotify","monitor_smarttube","monitor_tivimate","youtube","monitor_grayjay","monitor_antennapod","monitor_audiobook"};
        int enabledCount=0;
        java.util.ArrayList<String> selected=new java.util.ArrayList<>();
        for(int i=0;i<keys.length;i++)if(MediaListener.appEnabled("youtube".equals(keys[i])?"YouTube (test)":names[i],prefs)){enabledCount++;selected.add(names[i]);}
        JSONObject live=MediaListener.latest.state;
        setTextIfChanged(sourceHealth,getString(R.string.source_overview,enabledCount,keys.length,
            selected.isEmpty()?getString(R.string.no_sources_enabled):android.text.TextUtils.join(" · ",selected),
            live.optInt("session_count",0)));
        JSONObject d=MqttBridge.diagnostics();
        long published=d.optLong("last_successful_state_publish_ms",0);
        boolean mqttOn=prefs.getBoolean("mqtt_enabled",false);
        String status=MediaListener.mqttStatus;
        String transport="";
        if(mqttOn){
            try{transport="\n"+MqttTransportPolicy.description(prefs.getString("broker",""));}
            catch(RuntimeException unavailable){transport="\nConnection security unavailable";}
        }
        setTextIfChanged(connectionHealth,FriendlyStatus.connection(mqttOn,status,published,System.currentTimeMillis())+transport);
        connectionHealth.setTextColor(FriendlyStatus.connected(mqttOn,status)?GREEN:WHITE);
        setTextIfChanged(connectionTechnical,getString(R.string.connection_overview,
            getString(mqttOn?R.string.mqtt_on:R.string.mqtt_off),status,d.optInt("connections_this_process",0),
            published>0?getString(R.string.mqtt_last_publish,Math.max(0,(System.currentTimeMillis()-published)/1000)):getString(R.string.mqtt_no_publish)));
        setTextIfChanged(offlineHealth,OfflineSync.dashboard());
    }
    private Spinner appearanceChoice(LinearLayout parent,String[] values,int selection){
        Spinner spinner=new Spinner(this);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);spinner.setAdapter(adapter);spinner.setSelection(selection);spinner.setMinimumHeight(dp(48));parent.addView(spinner);return spinner;
    }
    private LinearLayout overviewCard(LinearLayout root,String title){
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(14),dp(12),dp(14),dp(12));
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(Appearance.surface(this));bg.setCornerRadius(SoftUi.corner(this));card.setBackground(bg);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(12);root.addView(card,lp);
        card.addView(label(title,18,GREEN));return card;
    }
    private TextView now, raw, playerSource, playerState, playerSubtitle, playerElapsed, playerRemaining, playerNote;
    private ImageView image;
    private android.webkit.WebView tmdbLogo;
    private TextView tmdbCredit, tvmazeCredit, youtubeCredit;
    private ProgressBar progress,epgProgress;
    private TextView epgProgressText;
    private Button epgRefreshButton;
    private TextView details;
    private Switch monitorSwitch;
    private static final int SETUP_GUIDE=78, EXPORT_SETTINGS=71, IMPORT_SETTINGS=72, VERIFY_SETTINGS=73, IMPORT_GUIDE=74, TRANSFER_SETTINGS=75, SCAN_PAIRING=76, QR_CAMERA_PERMISSION=77, HISTORY_DASHBOARD=80;
    private final java.util.concurrent.ExecutorService backupWorker=IdleWorker.serial("avocardo-ui-backupWorker");
    private boolean backupBusy=false;
    private PendingBackup pendingBackup;
    private final java.util.concurrent.ExecutorService lanWorker=IdleWorker.serial("avocardo-ui-lanWorker");
    private LanTransfer.Session lanReceiver;
    private LanTransfer.Sender lanSender;
    private android.app.Dialog lanDialog;
    private long lanGeneration=0;
    private final java.util.concurrent.ExecutorService connectionWorker=IdleWorker.serial("avocardo-ui-connectionWorker");
    private final java.util.concurrent.ExecutorService apkWorker=IdleWorker.serial("avocardo-ui-apkWorker");
    private TextView permissionHealth,offlineDetail;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean showRaw=false,fullReportPending=false;
    private final Object technicalOwner=new Object();
    private byte[] priorArt;
    private long artworkGeneration;
    private final java.util.concurrent.ExecutorService artworkWorker=IdleWorker.serial("avocardo-ui-artworkWorker");
    private final java.util.concurrent.ExecutorService videoDisplayWorker=IdleWorker.serial("avocardo-ui-videoDisplayWorker");
    private String videoDisplayId="",videoDisplayRoute="",videoDisplayTitle="";
    private long videoDisplayExpires=0;
    private boolean videoDisplayPending;
    private int GREEN,WHITE,MUTED;
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Appearance.context(base));}
    private int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+0.5f);}
    private TextView label(String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size+(tvLayout?2:0));v.setTextColor(Appearance.readable(this,color));v.setPadding(0,dp(5),0,dp(5));return v;}
    private void styleTvControls(View view){
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++)styleTvControls(group.getChildAt(i));
        }
        if(tvLayout&&view instanceof TextView&&!(view instanceof EditText)&&!(view instanceof Button)&&((TextView)view).isTextSelectable()){
            // Selectable diagnostics are useful by touch but should not become remote-navigation stops.
            ((TextView)view).setTextIsSelectable(false);view.setFocusable(false);
        }
        if(view instanceof Button||view instanceof EditText||view instanceof CompoundButton||view instanceof Spinner){
            view.setFocusable(true);
            view.setMinimumHeight(dp(48));
            if(!tvLayout)return;
            android.graphics.drawable.GradientDrawable outline=new android.graphics.drawable.GradientDrawable();
            outline.setColor(Color.TRANSPARENT);outline.setCornerRadius(SoftUi.corner(this));outline.setStroke(dp(3),GREEN);
            android.graphics.drawable.StateListDrawable focus=new android.graphics.drawable.StateListDrawable();
            focus.addState(new int[]{android.R.attr.state_focused},outline);
            focus.addState(new int[]{},new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            view.setForeground(focus);
        }
    }
    private void jumpTo(View target){
        if(target!=null)target.post(()->{target.requestFocus();target.requestRectangleOnScreen(new android.graphics.Rect(0,0,target.getWidth(),target.getHeight()),false);});
    }
    private LinearLayout.LayoutParams actionSpacing(){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(4);lp.bottomMargin=dp(4);return lp;
    }
    // Apply one vertical action rhythm, including native and legacy action buttons.
    private void normalizeActionSpacing(View view){
        if(!(view instanceof ViewGroup))return;
        ViewGroup group=(ViewGroup)view;
        for(int i=0;i<group.getChildCount();i++){
            View child=group.getChildAt(i);
            if(group instanceof LinearLayout&&((LinearLayout)group).getOrientation()==LinearLayout.VERTICAL
                &&child instanceof Button&&!(child instanceof CompoundButton)
                &&child.getLayoutParams() instanceof LinearLayout.LayoutParams){
                LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)child.getLayoutParams();
                lp.topMargin=dp(4);lp.bottomMargin=dp(4);child.setLayoutParams(lp);
            }
            normalizeActionSpacing(child);
        }
    }
    private void button(LinearLayout layout,String name,Runnable action){actionButton(layout,name,SoftUi.Kind.OUTLINE,action);}
    private Button actionButton(LinearLayout layout,String name,SoftUi.Kind kind,Runnable action){
        Button b=new Button(this);b.setText(name);SoftUi.button(b,kind);b.setOnClickListener(v->action.run());
        layout.addView(b,actionSpacing());return b;
    }
    private void pairingTiles(LinearLayout parent){
        LinearLayout row=new LinearLayout(this);
        boolean horizontal=tvLayout||(getResources().getConfiguration().screenWidthDp>=360&&Appearance.sizeChoice(this)<=1);
        row.setOrientation(horizontal?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);parent.addView(row);
        String[] labels={"Scan QR pairing","Receive settings","Send settings"};
        int[] icons={R.drawable.buddy_qr,R.drawable.buddy_receive,R.drawable.buddy_send};
        Runnable[] actions={this::scanLanQr,this::chooseLanReceiver,this::showLanSender};
        for(int i=0;i<labels.length;i++){
            Button b=new Button(this);b.setText(labels[i]);SoftUi.tile(b,i==0?SoftUi.Kind.SOFT:SoftUi.Kind.OUTLINE,icons[i]);
            final Runnable action=actions[i];b.setOnClickListener(v->action.run());
            LinearLayout.LayoutParams lp=horizontal?new LinearLayout.LayoutParams(0,-2,1):new LinearLayout.LayoutParams(-1,-2);
            if(horizontal)lp.setMarginStart(i==0?0:dp(8));else {lp.topMargin=dp(4);lp.bottomMargin=dp(4);}
            row.addView(b,lp);
        }
    }
    private void toggle(LinearLayout layout,String title,String key,boolean defaultValue){Switch sw=new Switch(this);sw.setText(title);sw.setTextColor(WHITE);sw.setPadding(0,dp(8),0,dp(8));sw.setChecked(prefs.getBoolean(key,defaultValue));if(key.equals("monitor"))monitorSwitch=sw;bindProviderSwitch(sw,title,key,defaultValue,()->{if(key.equals("monitor")&&!sw.isChecked())MonitoringService.stop(this);});layout.addView(sw);}
    private void bindProviderSwitch(Switch sw,String title,String key,boolean def,Runnable changed){
        if(!ProviderConsent.managed(key)||ProviderConsent.legacyProfile()){
            sw.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean(key,on).apply();changed.run();});
            return;
        }
        final boolean[] updating={false};
        sw.setChecked(ProviderConsent.enabled(prefs,key,def));
        java.util.function.Consumer<Boolean> sync=on->{updating[0]=true;sw.setChecked(on);updating[0]=false;};
        sw.setOnCheckedChangeListener((v,on)->{
            if(updating[0])return;
            if(!on){
                if(!ProviderConsent.revoke(prefs,key))credentialSaveFailed();
                sync.accept(ProviderConsent.enabled(prefs,key,def));changed.run();return;
            }
            sync.accept(false);
            android.app.AlertDialog consentDialog=new android.app.AlertDialog.Builder(this).setTitle("Enable "+title+"?")
                .setMessage(ProviderConsent.disclosure(key))
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Acknowledge and enable",(d,w)->{
                    if(!ProviderConsent.accept(prefs,key)){credentialSaveFailed();return;}
                    sync.accept(true);changed.run();
                }).show();
            TextView disclosure=consentDialog.findViewById(android.R.id.message);
            if(disclosure!=null){android.text.util.Linkify.addLinks(disclosure,android.text.util.Linkify.WEB_URLS);disclosure.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());}
        });
    }
    private LinearLayout appPanel(LinearLayout parent,String name,String key,boolean def,int accent){
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(10),dp(8),dp(10),dp(8));
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(Appearance.surface(this));bg.setCornerRadius(SoftUi.corner(this));bg.setStroke(dp(1),Appearance.border(this));card.setBackground(bg);
        LinearLayout.LayoutParams cardParams=new LinearLayout.LayoutParams(-1,-2);cardParams.bottomMargin=dp(12);parent.addView(card,cardParams);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);card.addView(header);
        TextView title=label(name,19,accent);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Switch sw=new Switch(this);sw.setChecked(prefs.getBoolean(key,def));sw.setContentDescription("Monitor "+name);header.addView(sw);
        Button expand=new Button(this);expand.setAllCaps(false);expand.setText("▾");expand.setContentDescription("Expand "+name+" settings");header.addView(expand,new LinearLayout.LayoutParams(dp(55),-2));
        expand.setTextColor(GREEN);expand.setBackgroundTintList(null);
        android.graphics.drawable.StateListDrawable expandBg=new android.graphics.drawable.StateListDrawable();
        expandBg.addState(new int[]{android.R.attr.state_focused},menuShape(Appearance.surface(this),GREEN));
        expandBg.addState(new int[]{android.R.attr.state_pressed},menuShape(Appearance.surface(this),GREEN));
        expandBg.addState(new int[]{},menuShape(Appearance.surface(this),0));expand.setBackground(expandBg);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setVisibility(View.GONE);card.addView(panel);
        Runnable togglePanel=()->{boolean open=panel.getVisibility()!=View.VISIBLE;panel.setVisibility(open?View.VISIBLE:View.GONE);expand.setText(open?"▴":"▾");expand.setContentDescription((open?"Collapse ":"Expand ")+name+" settings");};
        expand.setOnClickListener(v->togglePanel.run());title.setOnClickListener(v->togglePanel.run());
        bindProviderSwitch(sw,name,key,def,()->{if(!sw.isChecked()&&key.equals("monitor_tivimate"))TivimateReader.clearObservation();});
        return panel;
    }
    // Collapsible groups retain all child views and unsaved field edits while closed.
    private LinearLayout visibleSection(LinearLayout parent,String heading){
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(12),dp(12),dp(12),dp(12));
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(Appearance.surface(this));bg.setCornerRadius(SoftUi.corner(this));bg.setStroke(dp(1),Appearance.border(this));body.setBackground(bg);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(12);parent.addView(body,lp);
        if(heading!=null&&!heading.isEmpty()){
            TextView title=label(heading,18,GREEN);title.setTypeface(null,android.graphics.Typeface.BOLD);body.addView(title);
        }
        return body;
    }
    private LinearLayout settingsSection(LinearLayout parent,String name){
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(0),dp(4),dp(0),dp(4));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);parent.addView(card,lp);
        Button header=new Button(this);header.setAllCaps(false);header.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        header.setText(name+"  ▾");header.setContentDescription("Expand "+name);card.addView(header);
        header.setMinimumHeight(dp(48));header.setPadding(dp(10),dp(8),dp(10),dp(8));
        header.setBackgroundTintList(null);header.setTextColor(GREEN);
        android.graphics.drawable.StateListDrawable headerBg=new android.graphics.drawable.StateListDrawable();
        headerBg.addState(new int[]{android.R.attr.state_focused},menuShape(Appearance.surface(this),GREEN));
        headerBg.addState(new int[]{android.R.attr.state_pressed},menuShape(Appearance.surface(this),GREEN));
        headerBg.addState(new int[]{},menuShape(SoftUi.soft(this),0));header.setBackground(headerBg);header.setStateListAnimator(null);header.setElevation(0);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(8),dp(4),dp(8),dp(8));body.setVisibility(View.GONE);card.addView(body);
        body.setTag(header);
        header.setOnClickListener(v->{boolean open=body.getVisibility()!=View.VISIBLE;
            body.setVisibility(open?View.VISIBLE:View.GONE);header.setText(name+(open?"  ▴":"  ▾"));
            header.setContentDescription((open?"Collapse ":"Expand ")+name);
        });
        return body;
    }
    private interface ConnectionTask { ConnectionChecks.Result run(); }
    private void connectionButton(LinearLayout parent,String title,java.util.function.Supplier<ConnectionTask> prepare){
        Button b=new Button(this);b.setText(title);SoftUi.button(b,SoftUi.Kind.SOFT);parent.addView(b,actionSpacing());
        TextView result=label("",13,MUTED);result.setVisibility(View.GONE);parent.addView(result);
        b.setOnClickListener(v->{
            ConnectionTask task=prepare.get();b.setEnabled(false);result.setText(R.string.main_checking);result.setTextColor(MUTED);result.setVisibility(View.VISIBLE);
            connectionWorker.execute(()->{
                ConnectionChecks.Result r;
                try{r=task.run();}catch(Exception ignored){r=new ConnectionChecks.Result(false,"Connection check failed.");}
                final ConnectionChecks.Result checked=r;
                runOnUiThread(()->{if(isFinishing()||isDestroyed())return;b.setEnabled(true);result.setText((checked.ok?"✓ ":"! ")+checked.message);result.setTextColor(checked.ok?GREEN:Appearance.warning(this));});
            });
        });
    }
    private boolean enabledComponent(String setting,Class<?> cls){
        String list=Settings.Secure.getString(getContentResolver(),setting);
        if(list==null)return false;
        ComponentName wanted=new ComponentName(this,cls);
        for(String item:list.split(":"))if(wanted.equals(ComponentName.unflattenFromString(item)))return true;
        return false;
    }
    private boolean hasPriorReviewGrant(String setting,Class<?> current){
        if(enabledComponent(setting,current))return false;
        String list=Settings.Secure.getString(getContentResolver(),setting);
        if(list==null)return false;
        ComponentName previous=new ComponentName(getPackageName(),"uk.co.mediabridge."+current.getSimpleName());
        for(String item:list.split(":"))if(previous.equals(ComponentName.unflattenFromString(item)))return true;
        return false;
    }
    private void refreshHealth(){
        if(permissionHealth!=null){
            boolean access=enabledComponent("enabled_notification_listeners",MediaListener.class);
            boolean reader=enabledComponent("enabled_accessibility_services",TivimateReader.class);
            boolean tiviOpt=prefs.getBoolean("tivimate_reader_enabled",false);
            String capture=!access?"Permission needed":MediaListener.listenerReady?"Connected":"Allowed, waiting to connect";
            String tivi=!tiviOpt?"Not enabled":!reader?"Permission needed":TivimateReader.readerConnected()?"Connected":"Allowed, waiting to connect";
            boolean notifications=Build.VERSION.SDK_INT<33||checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==android.content.pm.PackageManager.PERMISSION_GRANTED;
            setTextIfChanged(permissionHealth,"Media access: "+capture+"\nTiviMate reader: "+tivi+"\nApp notifications: "+(notifications?"Allowed":"Not allowed")+"\nBackground monitoring: "+(prefs.getBoolean("monitor",true)?"Enabled":"Disabled")+"\nPersistent service: "+(MonitoringService.running()?"Running":MonitoringService.authorized(this)?"Allowed, not running":"Not started")+"\nBattery optimisation: "+(MonitoringService.batteryExempt(this)?"Exempt":"Managed by Android")+"\nBackground restricted: "+(MonitoringService.backgroundRestricted(this)?"Yes":"No"));
            permissionHealth.setTextColor(access&&MediaListener.listenerReady&&(!tiviOpt||reader&&TivimateReader.readerConnected())?GREEN:Appearance.warning(this));
        }

    }
    private void openSection(LinearLayout panel){
        if(panel.getTag() instanceof Button){Button header=(Button)panel.getTag();if(panel.getVisibility()!=View.VISIBLE)header.performClick();jumpTo(header);}
    }

    private EditText field(LinearLayout layout,String title,String key,String hint,boolean password){layout.addView(label(title,14,MUTED));EditText e=new EditText(this);e.setSingleLine();protectPrivateField(e);e.setHint(hint);e.setText(prefs.getString(key,key.equals("device_name")?Build.MODEL:""));e.setInputType(password?InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);layout.addView(e);if(password){CheckBox show=new CheckBox(this);show.setText("Show "+title);show.setTextColor(MUTED);show.setOnCheckedChangeListener((v,on)->{if(on){revealedSecretFields++;ScreenshotPolicy.apply(this,getWindow(),true);}else{revealedSecretFields=Math.max(0,revealedSecretFields-1);}int pos=Math.max(0,e.getSelectionEnd());e.setTransformationMethod(on?null:android.text.method.PasswordTransformationMethod.getInstance());e.setSelection(Math.min(pos,e.length()));if(!on&&revealedSecretFields==0)ScreenshotPolicy.apply(this,getWindow(),false);});layout.addView(show);}return e;}
    @Override public void onCreate(Bundle saved){setTheme(Appearance.theme(this));super.onCreate(saved);GREEN=Appearance.accent(this);WHITE=Appearance.foreground(this);MUTED=Appearance.muted(this);prefs=SecureSettings.open(this);if(!((SecureSettings)prefs).ready()){((SecureSettings)prefs).showRecovery(this);return;}tvLayout=TivimateReader.isTv(this);
        ScrollView scroll=VisibleScrollbars.create(this);scroll.setFillViewport(true);scroll.setBackgroundColor(Appearance.background(this));
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(tvLayout?48:20),dp(tvLayout?28:20),dp(tvLayout?48:20),dp(32));scroll.addView(root);
        pageRoot=root;pageScroll=scroll;
        if(tvLayout){scroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);root.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);}

        LinearLayout shell=new LinearLayout(this);shell.setOrientation(LinearLayout.VERTICAL);shell.setBackgroundColor(Appearance.background(this));
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(12),dp(8),dp(16),dp(8));
        menuButton=new Button(this);menuButton.setId(View.generateViewId());menuButton.setText("☰");menuButton.setTextSize(23);menuButton.setTextColor(GREEN);menuButton.setAllCaps(false);menuButton.setBackgroundTintList(null);menuButton.setBackground(menuShape(Appearance.background(this),0));menuButton.setContentDescription("Open navigation menu");menuButton.setMinHeight(dp(48));menuButton.setOnClickListener(v->showMenu());
        header.addView(menuButton,new LinearLayout.LayoutParams(dp(56),-2));
        pageHeading=label("AvoCARDo",24,GREEN);header.addView(pageHeading,new LinearLayout.LayoutParams(0,-2,1));
        welcomeRefresh=new Button(this);welcomeRefresh.setText("⟳");welcomeRefresh.setTextSize(23);welcomeRefresh.setTextColor(Appearance.accent(this));welcomeRefresh.setAllCaps(false);welcomeRefresh.setContentDescription("Refresh Welcome and check for updates");welcomeRefresh.setPadding(0,0,0,0);welcomeRefresh.setMinWidth(0);welcomeRefresh.setMinimumWidth(0);welcomeRefresh.setMinHeight(0);welcomeRefresh.setMinimumHeight(0);
        android.graphics.drawable.StateListDrawable refreshBg=new android.graphics.drawable.StateListDrawable();
        refreshBg.addState(new int[]{android.R.attr.state_focused},menuShape(Appearance.surface(this),GREEN));refreshBg.addState(new int[]{android.R.attr.state_pressed},menuShape(Appearance.surface(this),GREEN));refreshBg.addState(new int[]{},menuShape(Appearance.background(this),0));welcomeRefresh.setBackgroundTintList(null);welcomeRefresh.setBackground(refreshBg);
        header.addView(welcomeRefresh,new LinearLayout.LayoutParams(dp(44),dp(44)));
        welcomeRefresh.setOnClickListener(v->{refresh();if(!updateDisabledInProcess)checkGitHubUpdate(true);Toast.makeText(this,"Home screen refreshed",Toast.LENGTH_SHORT).show();});
        ImageView brandLogo=new ImageView(this);brandLogo.setImageResource(R.drawable.bridge_icon);brandLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        brandLogo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);brandLogo.setFocusable(false);
        android.graphics.drawable.GradientDrawable logoFrame=menuShape(0xff08271c,0);brandLogo.setBackground(logoFrame);brandLogo.setClipToOutline(true);
        LinearLayout.LayoutParams logoParams=new LinearLayout.LayoutParams(dp(tvLayout?48:40),dp(tvLayout?48:40));logoParams.leftMargin=dp(8);
        header.addView(brandLogo,logoParams);
        shell.addView(header,new LinearLayout.LayoutParams(-1,-2));
        navigationBody=new FrameLayout(this);navigationBody.addView(scroll,new FrameLayout.LayoutParams(-1,-1));
        shell.addView(navigationBody,new LinearLayout.LayoutParams(-1,0,1));setContentView(shell);
        if(Build.VERSION.SDK_INT>=35)shell.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return WindowInsets.CONSUMED;});
        root.addView(label("Welcome",25,WHITE));
        LinearLayout welcomeVersionRow=new LinearLayout(this);welcomeVersionRow.setGravity(Gravity.CENTER_VERTICAL);
        welcomeVersionRow.addView(label(InstalledVersion.display()+"  /  "+Build.MODEL,14,MUTED),new LinearLayout.LayoutParams(0,-2,1));
        welcomeVersionRow.addView(updateButton("What’s new",false,()->showReleaseNotes(null)),new LinearLayout.LayoutParams(-2,dp(44)));
        root.addView(welcomeVersionRow);
        welcomeUpdateStatus=label("",12,MUTED);welcomeUpdateStatus.setVisibility(View.GONE);root.addView(welcomeUpdateStatus);
        updateBanner=overviewCard(root,"Update available");
        updateVersions=label("",15,WHITE);updateBanner.addView(updateVersions);
        welcomeNotesButton=updateButton("What’s new in this update",false,()->showReleaseNotes(availableUpdate));updateBanner.addView(welcomeNotesButton);
        updateDownloadStatus=label("",13,MUTED);updateDownloadStatus.setVisibility(View.GONE);updateBanner.addView(updateDownloadStatus);
        updateAction=updateButton("Download & install",true,this::downloadAndInstallUpdate);updateBanner.addView(updateAction);
        updateBanner.setVisibility(View.GONE);
        LinearLayout connectionCard=overviewCard(root,"Connection");connectionHealth=label("",14,WHITE);connectionCard.addView(connectionHealth);
        Button technical=new Button(this);technical.setAllCaps(false);technical.setText("Technical details ▾");connectionCard.addView(technical);
        connectionTechnical=label("",13,MUTED);connectionTechnical.setTextIsSelectable(true);connectionTechnical.setVisibility(View.GONE);connectionCard.addView(connectionTechnical);
        technical.setOnClickListener(v->{boolean open=connectionTechnical.getVisibility()!=View.VISIBLE;connectionTechnical.setVisibility(open?View.VISIBLE:View.GONE);technical.setText(open?"Technical details ▴":"Technical details ▾");});
        LinearLayout sourcesCard=overviewCard(root,"Media sources");sourceHealth=label("",14,WHITE);sourcesCard.addView(sourceHealth);
        LinearLayout offlineCard=overviewCard(root,"Offline recording");offlineHealth=label("",14,WHITE);offlineCard.addView(offlineHealth);
        actionButton(root,prefs.getBoolean(SetupActivity.SEEN,false)?"Setup guide":"Get started · Setup guide",SoftUi.Kind.PRIMARY,()->startActivityForResult(new Intent(this,SetupActivity.class),SETUP_GUIDE));
        LinearLayout playingCard=new LinearLayout(this);playingCard.setOrientation(LinearLayout.VERTICAL);playingCard.setPadding(dp(12),dp(8),dp(12),dp(8));
        android.graphics.drawable.GradientDrawable playingBg=new android.graphics.drawable.GradientDrawable();playingBg.setColor(Appearance.surface(this));playingBg.setCornerRadius(SoftUi.corner(this));playingCard.setBackground(playingBg);root.addView(playingCard);
        LinearLayout sourceRow=new LinearLayout(this);sourceRow.setGravity(Gravity.CENTER_VERTICAL);playingCard.addView(sourceRow);
        playerSource=label("Now playing",15,GREEN);playerSource.setTypeface(null,android.graphics.Typeface.BOLD);
        sourceRow.addView(playerSource,new LinearLayout.LayoutParams(0,-2,1));
        playerState=label("",13,MUTED);sourceRow.addView(playerState,new LinearLayout.LayoutParams(-2,-2));
        LinearLayout mediaRow=new LinearLayout(this);mediaRow.setGravity(Gravity.CENTER_VERTICAL);mediaRow.setPadding(0,dp(6),0,dp(6));playingCard.addView(mediaRow);
        priorArt=null;image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setContentDescription("Current media artwork");
        int artSize=dp(tvLayout?156:88);
        LinearLayout.LayoutParams artworkParams=new LinearLayout.LayoutParams(artSize,artSize);artworkParams.rightMargin=dp(12);
        mediaRow.addView(image,artworkParams);image.setVisibility(View.GONE);
        LinearLayout mediaText=new LinearLayout(this);mediaText.setOrientation(LinearLayout.VERTICAL);mediaRow.addView(mediaText,new LinearLayout.LayoutParams(0,-2,1));
        now=label("",20,WHITE);now.setTypeface(null,android.graphics.Typeface.BOLD);now.setMaxLines(3);now.setEllipsize(android.text.TextUtils.TruncateAt.END);mediaText.addView(now);
        playerSubtitle=label("",14,MUTED);playerSubtitle.setMaxLines(4);playerSubtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);mediaText.addView(playerSubtitle);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(1000);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));playingCard.addView(progress,new LinearLayout.LayoutParams(-1,dp(6)));
        LinearLayout timingRow=new LinearLayout(this);timingRow.setGravity(Gravity.CENTER_VERTICAL);playingCard.addView(timingRow);
        playerElapsed=label("",12,MUTED);timingRow.addView(playerElapsed,new LinearLayout.LayoutParams(0,-2,1));
        playerRemaining=label("",12,MUTED);playerRemaining.setGravity(Gravity.END);timingRow.addView(playerRemaining,new LinearLayout.LayoutParams(0,-2,1));
        playerNote=label("",12,MUTED);playerNote.setVisibility(View.GONE);playingCard.addView(playerNote);
        tmdbCredit=label("Metadata / artwork: TMDB",12,MUTED);tmdbCredit.setVisibility(View.GONE);tmdbCredit.setFocusable(true);tmdbCredit.setOnClickListener(v->openProvider("https://www.themoviedb.org/"));playingCard.addView(tmdbCredit);
        tvmazeCredit=label("",12,MUTED);tvmazeCredit.setVisibility(View.GONE);tvmazeCredit.setFocusable(true);playingCard.addView(tvmazeCredit);
        youtubeCredit=label("YouTube content · local Android media session",12,MUTED);youtubeCredit.setVisibility(View.GONE);youtubeCredit.setFocusable(true);youtubeCredit.setOnClickListener(v->openProvider("https://www.youtube.com/"));playingCard.addView(youtubeCredit);
        nowPlayingCard=playingCard;root.removeView(playingCard);root.addView(playingCard,3);
        finishPage("Welcome");
        // Defer creation of the history settings view tree until first navigation.
        finishPage("History settings");
        LinearLayout privacyPanel=visibleSection(root,null);
        privacyPanel.addView(label("Allow screenshots and screen recording throughout AvoCARDo, including setup, backups and pairing. Revealed passwords, pairing codes and personal settings may be captured. Only share redacted screenshots. This choice stays on this device until changed.",13,MUTED));
        Switch screenshots=new Switch(this);screenshots.setText(R.string.main_allow_screenshots_throughout_app);screenshots.setTextColor(WHITE);
        screenshots.setChecked(ScreenshotPolicy.allowed(this));
        screenshots.setOnCheckedChangeListener((v,on)->{
            if(on==ScreenshotPolicy.allowed(this))return;
            if(!ScreenshotPolicy.save(this,on)){
                screenshots.setChecked(ScreenshotPolicy.allowed(this));
                Toast.makeText(this,"Screenshot preference could not be saved",Toast.LENGTH_LONG).show();
            }
            ScreenshotPolicy.apply(this,getWindow(),revealedSecretFields>0);
        });
        privacyPanel.addView(screenshots);
        LinearLayout security=visibleSection(root,getString(R.string.security_heading));
        for(int text:new int[]{R.string.security_capture,R.string.security_storage,R.string.security_backup,R.string.security_transport,R.string.security_retention}){
            security.addView(label(getString(text),14,WHITE));
        }
        finishPage("Privacy");
        LinearLayout appearance=overviewCard(root,"Appearance & accessibility");
        appearance.addView(label("Theme",16,WHITE));
        Spinner themeChoice=appearanceChoice(appearance,new String[]{"Avocado Soft · Dark","Avocado Soft · Light","Follow Android system"},Appearance.themeChoice(this));
        appearance.addView(label("Text size",16,WHITE));
        Spinner textChoice=appearanceChoice(appearance,new String[]{"System default","Larger (+15%)","Large (+30%)","Extra large (+50%)"},Appearance.sizeChoice(this));
        Switch contrast=new Switch(this);contrast.setText(R.string.main_high_contrast);contrast.setTextColor(WHITE);contrast.setChecked(Appearance.high(this));appearance.addView(contrast);
        appearance.addView(label("Text size respects your Android accessibility setting. Colour is accompanied by text labels. Saving refreshes the screen; save any other settings drafts first.",13,MUTED));
        button(appearance,"Apply appearance",()->{
            if(!prefs.edit().putInt("appearance_theme",themeChoice.getSelectedItemPosition()).putInt("appearance_size",textChoice.getSelectedItemPosition()).putBoolean("appearance_contrast",contrast.isChecked()).commit()){Toast.makeText(this,"Appearance could not be saved",Toast.LENGTH_LONG).show();return;}
            recreate();
        });
        finishPage("Appearance & accessibility");
        LinearLayout monitorPanel=visibleSection(root,null);
        permissionHealth=label("",13,MUTED);monitorPanel.addView(permissionHealth);
        if(hasPriorReviewGrant("enabled_notification_listeners",MediaListener.class)
            ||hasPriorReviewGrant("enabled_accessibility_services",TivimateReader.class)){
            monitorPanel.addView(label(getString(R.string.regrant_media_access),13,MUTED));
        }
        button(monitorPanel,"Check permissions again",this::refreshHealth);
        button(monitorPanel,"Allow media access",()->{try{startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}catch(Exception e){Toast.makeText(this,"Open system settings and search Notification access",Toast.LENGTH_LONG).show();}});
        toggle(monitorPanel,"Background monitoring", "monitor",true);
        button(monitorPanel,"Start persistent service",()->{if(!MediaListener.accessGranted(this)){Toast.makeText(this,"Allow media access first, then start background monitoring.",Toast.LENGTH_LONG).show();return;}if(monitorSwitch!=null)monitorSwitch.setChecked(true);prefs.edit().putBoolean("monitor",true).apply();try{if(!MediaListener.listenerReady)android.service.notification.NotificationListenerService.requestRebind(new ComponentName(this,MediaListener.class));MonitoringService.start(this);if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},42);Toast.makeText(this,"Background monitoring requested",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"Unable to start: "+e.getClass().getSimpleName(),Toast.LENGTH_LONG).show();}});
        button(monitorPanel,"Stop persistent service",()->MonitoringService.stop(this));
        monitorPanel.addView(label("Stopping the persistent service stops its automatic recovery. To stop all future playback capture, turn Background monitoring off. To stop sending data, turn MQTT off in Connection settings.",13,MUTED));
        monitorPanel.addView(label("Start the persistent service for more reliable background monitoring. It keeps a visible notification and can use more battery. Android may still pause network access during deep sleep.",13,MUTED));
        button(monitorPanel,"Open Android app and battery settings",()->{try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));}catch(Exception e){Toast.makeText(this,"Open Android Settings > Apps > AvoCARDo > Battery",Toast.LENGTH_LONG).show();}});
        finishPage("Monitoring");
        LinearLayout offline=overviewCard(root,"Offline recording");
        offline.addView(label("Record confirmed playback intervals while away from home. Requires explicit approval in compatible AvoCARDo History. When enrolled, History uses journal accounting even online, to avoid duplicates. Titles and timing are stored locally with encryption. MQTT off pauses uploads; pausing the journal stops new offline history. Existing queued records are retained.",14,MUTED));
        offlineDetail=label("",14,WHITE);offline.addView(offlineDetail);
        setTextIfChanged(offlineDetail,OfflineSync.dashboard());
        Switch journalToggle=new Switch(this);journalToggle.setText(R.string.main_record_offline_history);journalToggle.setTextColor(WHITE);journalToggle.setChecked(prefs.getBoolean("offline_journal_enabled",false));offline.addView(journalToggle);
        journalToggle.setOnCheckedChangeListener((v,on)->{
            if(on==prefs.getBoolean("offline_journal_enabled",false))return;
            if(!on){
                if(!prefs.edit().putBoolean("offline_journal_enabled",false).commit()){
                    journalToggle.setChecked(prefs.getBoolean("offline_journal_enabled",false));
                    Toast.makeText(this,"Couldn’t save your offline recording setting. Try again.",Toast.LENGTH_LONG).show();
                }
                return;
            }
            new android.app.AlertDialog.Builder(this).setTitle("Record playback while offline?")
                .setMessage("Approve this device in the matching History integration first. Enrollment changes accounting ownership. Until approved, live statistics continue normally. After enrollment, pausing the journal stops new history rather than reverting to live accounting. Pending records stay on this device.")
                .setNegativeButton("Cancel",(d,w)->journalToggle.setChecked(false))
                .setOnCancelListener(d->journalToggle.setChecked(false))
                .setPositiveButton("Enable",(d,w)->{
                    if(!prefs.edit().putBoolean("offline_journal_requested",true).putBoolean("offline_journal_enabled",true).commit()){journalToggle.setChecked(false);Toast.makeText(this,"Couldn’t save your offline recording setting. Try again.",Toast.LENGTH_LONG).show();}
                }).show();
        });
        offline.addView(label("Automatic upload uses the existing MQTT connection and recovery cycle. Local limit: 30 days, 100,000 records or 64 MiB encrypted payload. A blocked or expired head is preserved for explicit recovery. Do not uninstall while records are pending.",13,MUTED));
        finishPage("Offline recording");
        root.addView(label("MONITORED APPLICATIONS",15,GREEN));
        button(root,"Enable all supported apps",()->{
            String[] optional={"metadata_enabled","tvmaze_enabled","plex_enabled","monitor_spotify","spotify_history_enabled","monitor_antennapod","monitor_audiobook","tivimate_public_catalogue_enabled","tivimate_reader_enabled"};
            StringBuilder notice=new StringBuilder("Enable all available monitoring and optional provider features on this device? Missing credentials and Android permissions still require setup. YouTube external enrichment remains unavailable. Spotify listening history is included. Podcast and audiobook listening history must be enabled separately. MQTT connection and offline recording are not changed.\n\n");
            for(String key:optional)notice.append(ProviderConsent.disclosure(key)).append("\n\n");
            android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle("Enable all supported apps")
                .setMessage(notice.toString()).setNegativeButton("Cancel",null)
                .setPositiveButton("Acknowledge and enable all",(d,w)->{
                    android.content.SharedPreferences.Editor edit=prefs.edit();
                    for(String key:optional)edit.putBoolean(key,true).putInt(ProviderConsent.revisionKey(key),ProviderConsent.revision());
                    for(String key:new String[]{"monitor_plex","monitor_smarttube","monitor_tivimate","youtube","monitor_grayjay"})edit.putBoolean(key,true);
                    if(!edit.commit()){credentialSaveFailed();return;}
                    recreate();
                }).show();
            TextView disclosure=dialog.findViewById(android.R.id.message);
            if(disclosure!=null){android.text.util.Linkify.addLinks(disclosure,android.text.util.Linkify.WEB_URLS);disclosure.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());}
        });
        root.addView(label("Choose which apps to monitor. Open an app to change its settings. Turning it off keeps your saved settings.",13,MUTED));
        LinearLayout plexPanel=appPanel(root,"Plex","monitor_plex",true,Color.rgb(229,160,13));
        LinearLayout plexMetadata=settingsSection(plexPanel,"TMDB and TVmaze");
        plexMetadata.addView(label("External lookup sends the current Plex title, series and season to your selected provider. No playback history or Plex credentials are sent to public databases.",14,MUTED));
        toggle(plexMetadata,"Enable TMDB metadata lookup","metadata_enabled",false);
        toggle(plexMetadata,"Allow free TVmaze TV lookup (no key)","tvmaze_enabled",true);
        EditText tmdb=field(plexMetadata,"TMDB API Read Access Token (optional)","tmdb_token","Read access token or v3 API key",true);
        actionButton(plexMetadata,"Save TMDB settings",SoftUi.Kind.PRIMARY,()->{if(!prefs.edit().putString("tmdb_token",tmdb.getText().toString().trim()).commit()){credentialSaveFailed();return;}Toast.makeText(this,"Saved",Toast.LENGTH_SHORT).show();});
        connectionButton(plexMetadata,"Test TMDB connection",()->{String token=tmdb.getText().toString().trim();return ()->ProviderConsent.enabled(prefs,"metadata_enabled",false)?ConnectionChecks.tmdb(token):new ConnectionChecks.Result(false,"Enable TMDB first.");});
        connectionButton(plexMetadata,"Test TVmaze connection",()->()->ProviderConsent.enabled(prefs,"tvmaze_enabled",true)?ConnectionChecks.tvmaze():new ConnectionChecks.Result(false,"Enable TVmaze first."));
        plexMetadata.addView(label("Metadata: TMDB (not endorsed or certified by TMDB) / TVmaze (CC BY-SA). Links and source shown with results.",13,MUTED));
        LinearLayout plexReader=settingsSection(plexPanel,"Detect playback when Plex media access is unavailable");
        plexReader.addView(label("Experimental: reads visible Plex episode controls when Android does not expose a media session. Requires separate Android accessibility permission. No server credentials, screenshots or screen recording. Playback is not inferred when controls are hidden.",13,MUTED));
        if(getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)){
            plexReader.addView(label("If an episode is missing after a series theme, set Theme Music to Off in Plex settings. In Android TV settings, force stop Plex without clearing data. Reopen Plex and try the episode again.",14,MUTED));
        }
        toggle(plexReader,"Enable local Plex reader","plex_reader_enabled",false);
        if(getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK))toggle(plexReader,"Experimental local Companion fallback","plex_companion_enabled",false);
        button(plexReader,"Open Plex accessibility settings",()->{try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}catch(Exception e){Toast.makeText(this,"Open device Settings > Accessibility manually",Toast.LENGTH_LONG).show();}});
        LinearLayout plexServer=settingsSection(plexPanel,"Plex server settings");
        plexServer.addView(label("Optional Plex server enrichment: HTTPS only; requires a matching local media ID. Your token is stored in private app settings and only sent to the configured server.",14,MUTED));
        toggle(plexServer,"Enable Plex server metadata","plex_enabled",false);
        EditText plexUrl=field(plexServer,"Plex HTTPS server URL","plex_url","https://your-server:32400",false), plexToken=field(plexServer,"Plex access token","plex_token","Private token",true);
        actionButton(plexServer,"Save Plex settings",SoftUi.Kind.PRIMARY,()->{String url=plexUrl.getText().toString().trim();if(!url.isEmpty()&&!MetadataEnricher.validPlexUrl(url)){plexUrl.setError("Enter the HTTPS server address only, without a path.");return;}if(!prefs.edit().putString("plex_url",url).putString("plex_token",plexToken.getText().toString().trim()).commit()){credentialSaveFailed();return;}Toast.makeText(this,"Saved",Toast.LENGTH_SHORT).show();});
        connectionButton(plexServer,"Test Plex connection",()->{String origin=plexUrl.getText().toString().trim(),token=plexToken.getText().toString().trim();return ()->ProviderConsent.enabled(prefs,"plex_enabled",false)?ConnectionChecks.plex(origin,token):new ConnectionChecks.Result(false,"Enable Plex enrichment first.");});
        LinearLayout smartPanel=appPanel(root,"SmartTube","monitor_smarttube",true,Color.rgb(255,83,83));
        LinearLayout smartHelp=settingsSection(smartPanel,"Setup and troubleshooting");
        smartHelp.addView(label("No playback detected? In SmartTube, open Settings > Player > Dev. options and make sure Disable notifications is unticked. SmartTube needs its Android media session for AvoCARDo to read playback. Enable SmartTube monitoring here and start a video without returning to AvoCARDo.",13,MUTED));
        smartHelp.addView(label("Missing thumbnail? This release uses artwork exposed by the Android media session only. If Home Assistant reports artwork available but the card has no picture, open the card editor > Artwork and poster, enable Artwork, and choose a visible position. Landscape (16:9) suits video thumbnails.",13,MUTED));

        LinearLayout tivi=appPanel(root,"TiviMate","monitor_tivimate",true,Color.rgb(55,166,255));
        {
        LinearLayout tiviReader=settingsSection(tivi,"Channel detection and permissions");
            tiviReader.addView(label("Optional channel reader for TiviMate on your own phone or TV. Requires Android accessibility permission; only TiviMate visible information bar and guide selection labels are inspected. Last observed channel is not proof of current playback. Programme progress is a time-limited estimate from the last visible information bar; it expires after five minutes or at the estimated programme end. No screenshots, raw view text, stream addresses, account credentials or automatic remote actions. MQTT sends the observed channel and timestamp if enabled. Turn off the reader here or revoke its system permission at any time.",13,MUTED));
            toggle(tiviReader,"Enable experimental TiviMate channel reader","tivimate_reader_enabled",false);
            button(tiviReader,"Open accessibility settings",()->{try{startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));}catch(Exception e){Toast.makeText(this,"Open device Settings > Accessibility manually",Toast.LENGTH_LONG).show();}});
            button(tiviReader,"Clear last observed channel",TivimateReader::clearObservation);
        LinearLayout tiviVod=settingsSection(tivi,"VOD detection and timing");
            toggle(tiviVod,"Read VOD film and episode playback controls","tivimate_vod_reader_enabled",true);
            toggle(tiviVod,"Estimate VOD progress with controls hidden","tivimate_vod_hidden_estimate",true);
            int[] estimateMinutes={5,15,30,60,0};
            String[] estimateNames={"5 minutes","15 minutes","30 minutes","60 minutes","Until estimated end"};
            TextView estimateLimit=label("Maximum estimated playback: "+(TivimateReader.vodEstimateMinutes(prefs)==0?"Until estimated end":TivimateReader.vodEstimateMinutes(prefs)+" minutes"),14,WHITE);
            tiviVod.addView(estimateLimit);
            button(tiviVod,"Change playback estimate limit",()->{
                int current=TivimateReader.vodEstimateMinutes(prefs),selected=2;
                for(int i=0;i<estimateMinutes.length;i++)if(estimateMinutes[i]==current)selected=i;
                new android.app.AlertDialog.Builder(this).setTitle("How long should we estimate playback?")
                    .setSingleChoiceItems(estimateNames,selected,(d,which)->{
                        prefs.edit().putInt("tivimate_vod_estimate_minutes",estimateMinutes[which]).apply();
                        estimateLimit.setText("Maximum estimated playback: "+estimateNames[which]);d.dismiss();
                    }).setNegativeButton("Cancel",null).show();
            });
            toggle(tiviVod,"Match VOD films and episodes","tivimate_vod_metadata_enabled",true);
            tiviVod.addView(label("Uses the shared external metadata switch, TMDB token and TVmaze setting in Plex settings. Film title/year or series name/year/country are sent to the public metadata providers; episode markers and runtime are verified locally. No IPTV credentials are sent. Turn off this switch to disable VOD lookup.",13,MUTED));
            tiviVod.addView(label("Experimental VOD detection: display the playback controls. Title, year or episode markers and elapsed / duration must be visible and accessible. If successive visible positions advance at approximately normal speed, optional hidden-control progress is estimated for the configured limit (default 30 minutes), never beyond the estimated end, with recent foreground checks. Otherwise the last observed values may remain for up to 60 seconds. Hidden pause, seek or buffering cannot be confirmed. Estimates are labelled and corrected on the next visible reading. Film metadata matching uses the observed title, year and runtime. Episode metadata matching requires a unique series and exact season, episode number and title, with series year/country verified when supplied.",13,MUTED));
        LinearLayout tiviLive=settingsSection(tivi,"Live TV progress");
            toggle(tiviLive,"Continue estimated progress when information bar is hidden","tivimate_hidden_bar_estimate",false);
            tiviLive.addView(label("Optional: check the active TiviMate window every 5 seconds. Inspect only TiviMate labels; no interaction, screenshots or other app content. Keep the last observed programme for up to 30 minutes or its estimated end, whichever comes first. A hidden bar does not prove playback or channel identity; switching channels without a visible bar may leave the estimate stale. Clear when leaving TiviMate. Reopen the information bar to confirm the next programme.",13,MUTED));
        LinearLayout tiviGuide=settingsSection(tivi,"TV programme guides");
            tiviGuide.addView(label("Select an authorised XMLTV .xml or .xml.gz schedule, not a playlist, or configure one optional automatic EPG feed below. Exact channel name and observed title/timings must match. Up to four guides are stored privately on this device; each expires after 48 hours and is not in settings backups. Country tags are optional; worldwide guides may be untagged. Matching descriptions may be sent to your configured Home Assistant broker.",13,MUTED));
            toggle(tiviGuide,"Use imported local XMLTV guide","tivimate_guide_enabled",false);
            toggle(tiviGuide,"Display programme times in UK time (Europe/London)","tivimate_display_uk_time",false);
            tiviGuide.addView(label("When off, verified programme times use the device time zone. Original TiviMate times are retained; conversion is only shown when the guide or overlay clock is validated. UK daylight saving is automatic.",13,MUTED));
            EditText slot=field(tiviGuide,"Guide storage slot (1–4)","tivimate_import_slot_text","1",false);
            if(slot.getText().length()==0)slot.setText("1");
            EditText region=field(tiviGuide,"Guide country (optional)","tivimate_import_region","GB, US, AZ, DE, AU; blank = international",false);
            button(tiviGuide,"Import TV guide",()->{
                String rawSlot=slot.getText().toString().trim(),rawRegion=region.getText().toString().trim(),tag=TivimateGuide.country(rawRegion);
                if(!rawSlot.matches("[1-4]")){slot.setError("Choose slot 1–4");return;}
                if(!rawRegion.isEmpty()&&tag.isEmpty()){region.setError("Enter a two-letter country code, such as GB, or leave blank.");return;}
                prefs.edit().putString("tivimate_import_slot_text",rawSlot).putString("tivimate_import_region",tag).apply();
                try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),IMPORT_GUIDE);}catch(Exception e){Toast.makeText(this,"Your device couldn’t open the file picker. Try again.",Toast.LENGTH_LONG).show();}
            });
            button(tiviGuide,"Show imported guides",()->TivimateGuide.list(this,msg->runOnUiThread(()->{if(!isDestroyed())new android.app.AlertDialog.Builder(this).setTitle("Imported TV guides").setMessage(msg).setPositiveButton("OK",null).show();})));
            actionButton(tiviGuide,"Remove TV guide",SoftUi.Kind.DANGER,()->{
                String v=slot.getText().toString().trim();
                if(!v.matches("[1-4]")){slot.setError("Choose slot 1–4");return;}
                int selected=Integer.parseInt(v);
                new android.app.AlertDialog.Builder(this).setTitle("Remove guide "+selected+"?").setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,x)->TivimateGuide.clear(this,selected,msg->runOnUiThread(()->{if(!isDestroyed())Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}))).show();
            });
        LinearLayout tiviEpg=settingsSection(tivi,"Automatic EPG refresh");
            tiviEpg.addView(label("Enter your authorised XMLTV URL directly here. Saved URL is encrypted using Android Keystore. It is excluded from diagnostics and included in encrypted backups or pairing when the EPG category is selected (by default when configured). Supported HTTPS sources retain their refresh settings; HTTP permission is not transferred. Redirects are blocked. "+(EpgPolicy.privateHttpAvailable()?"This private build offers an explicitly approved HTTP exception; HTTP exposes credentials to the network.":"This build requires HTTPS for EPG downloads.")+" Automatic refresh runs while the user-started persistent monitoring service is active.",13,MUTED));
            EditText sourceUrl=new EditText(this);sourceUrl.setSingleLine(true);protectPrivateField(sourceUrl);sourceUrl.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);sourceUrl.setHint(TivimateRefresh.configured(this)?"Saved URL (leave blank to keep)":"Full XMLTV URL");tiviEpg.addView(sourceUrl);
            EditText hours=new EditText(this);hours.setSingleLine(true);hours.setInputType(InputType.TYPE_CLASS_NUMBER);hours.setText(String.valueOf(TivimateRefresh.hours(this)));tiviEpg.addView(label("Refresh interval (hours, 1–24)",14,MUTED));tiviEpg.addView(hours);
            EditText remoteSlot=new EditText(this);remoteSlot.setSingleLine(true);remoteSlot.setInputType(InputType.TYPE_CLASS_NUMBER);remoteSlot.setText(String.valueOf(TivimateRefresh.slot(this)));tiviEpg.addView(label("Automatic refresh guide slot (1–4)",14,MUTED));tiviEpg.addView(remoteSlot);
            EditText remoteRegion=new EditText(this);remoteRegion.setSingleLine(true);remoteRegion.setText(TivimateRefresh.region(this));remoteRegion.setHint("Blank = worldwide");tiviEpg.addView(label("Automatic guide country (optional)",14,MUTED));tiviEpg.addView(remoteRegion);
            Switch autoRefresh=new Switch(this);autoRefresh.setText(R.string.main_automatic_refresh_save_to_apply);autoRefresh.setTextColor(WHITE);autoRefresh.setChecked(TivimateRefresh.auto(this));tiviEpg.addView(autoRefresh);
            Switch allowHttp=new Switch(this);allowHttp.setText(R.string.main_allow_unencrypted_http_to_approved_private_provider_save_to_app);allowHttp.setTextColor(WHITE);allowHttp.setChecked(TivimateRefresh.http(this));if(EpgPolicy.privateHttpAvailable())tiviEpg.addView(allowHttp);
            actionButton(tiviEpg,"Save EPG source and refresh interval",SoftUi.Kind.PRIMARY,()->{
                String h=hours.getText().toString().trim(),sl=remoteSlot.getText().toString().trim(),raw=remoteRegion.getText().toString().trim(),tag=TivimateGuide.country(raw);
                if(!h.matches("[0-9]{1,2}")||Integer.parseInt(h)<1||Integer.parseInt(h)>24){hours.setError("Enter 1–24 hours");return;}
                if(!sl.matches("[1-4]")){remoteSlot.setError("Choose slot 1–4");return;}
                if(!raw.isEmpty()&&tag.isEmpty()){remoteRegion.setError("Use a two-letter country code or leave blank");return;}
                String url=sourceUrl.getText().toString().trim();
                Runnable save=()->{
                    String error=TivimateRefresh.save(this,url,Integer.parseInt(h),Integer.parseInt(sl),tag,autoRefresh.isChecked(),allowHttp.isChecked());
                    if(!error.isEmpty()){sourceUrl.setError(error);return;}
                    sourceUrl.getText().clear();sourceUrl.setHint("Saved URL (leave blank to keep)");
                    Toast.makeText(this,"TV guide settings saved",Toast.LENGTH_SHORT).show();
                };
                if(allowHttp.isChecked())new android.app.AlertDialog.Builder(this).setTitle("Allow unencrypted EPG requests?").setMessage("HTTP can expose your IPTV credentials to anyone able to observe the network. HTTPS is safer. This exception is restricted to the approved private provider hostname. No automatic HTTPS-to-HTTP fallback.").setNegativeButton("Cancel",null).setPositiveButton("Allow and save",(d,x)->save.run()).show();else save.run();
            });
            if(EpgPolicy.privateHttpAvailable())button(tiviEpg,"Change saved URL to HTTP",()->new android.app.AlertDialog.Builder(this).setTitle("Change saved source to HTTP?").setMessage("Only the protocol of your saved provider URL changes. Your credentials stay hidden. HTTP is unencrypted and can expose credentials on the network. Automatic refresh will be paused until you test the source.").setNegativeButton("Cancel",null).setPositiveButton("Use HTTP",(d,x)->{
                String error=TivimateRefresh.changeProtocol(this,true);
                if(error.isEmpty()){sourceUrl.getText().clear();sourceUrl.setHint("Saved URL (leave blank to keep)");allowHttp.setChecked(true);autoRefresh.setChecked(false);}
                new android.app.AlertDialog.Builder(this).setTitle("EPG source").setMessage(error.isEmpty()?"Saved source changed to HTTP. Automatic refresh is paused. Press Refresh EPG now.":error).setPositiveButton("OK",null).show();
            }).show());
            button(tiviEpg,"Change saved URL to HTTPS",()->{
                String error=TivimateRefresh.changeProtocol(this,false);
                if(error.isEmpty()){sourceUrl.getText().clear();sourceUrl.setHint("Saved URL (leave blank to keep)");allowHttp.setChecked(false);autoRefresh.setChecked(false);}
                new android.app.AlertDialog.Builder(this).setTitle("EPG source").setMessage(error.isEmpty()?"Saved source changed to HTTPS. Automatic refresh is paused. Press Refresh EPG now.":error).setPositiveButton("OK",null).show();
            });
            epgRefreshButton=new Button(this);epgRefreshButton.setAllCaps(false);epgRefreshButton.setText(R.string.main_refresh_epg_now);tiviEpg.addView(epgRefreshButton);
            epgProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);epgProgress.setMax(1000);epgProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));tiviEpg.addView(epgProgress,new LinearLayout.LayoutParams(-1,dp(12)));epgProgress.setVisibility(View.GONE);
            epgProgressText=label("",14,MUTED);tiviEpg.addView(epgProgressText);
            epgRefreshButton.setOnClickListener(v->{TivimateRefresh.request(this,true,msg->runOnUiThread(()->{if(!isDestroyed()){refreshEpgProgress();if(!msg.startsWith("EPG refresh:"))Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}}));refreshEpgProgress();});
            button(tiviEpg,"Forget saved EPG source",()->new android.app.AlertDialog.Builder(this).setTitle("Remove saved source?").setMessage("Automatic refresh stops. Previously downloaded guide remains until removed separately.").setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,x)->{if(TivimateRefresh.clear(this)){sourceUrl.getText().clear();autoRefresh.setChecked(false);allowHttp.setChecked(false);sourceUrl.setHint("Full XMLTV URL");}}).show());
        LinearLayout tiviMatch=settingsSection(tivi,"Channel matching and approved guide logo host");
            EditText alias=field(tiviMatch,"Optional observed channel name","tivimate_guide_alias","Exact name as displayed by AvoCARDo",false);
            EditText channelId=field(tiviMatch,"Optional matching XMLTV channel ID","tivimate_guide_channel_id","Exact channel id from your guide",false);
            EditText aliasSlot=field(tiviMatch,"Optional matching guide slot (1–4)","tivimate_alias_slot_text","1",false);
            if(aliasSlot.getText().length()==0)aliasSlot.setText("1");
            tiviMatch.addView(label("SEARCH SAVED EPG",15,GREEN));
            tiviMatch.addView(label("Search local channel names across fresh guide slots. Choose a matching channel to fill the mapping fields above, then save guide matching settings. This replaces the single existing manual mapping. Programme title and timing verification still apply.",13,MUTED));
            EditText search=new EditText(this);search.setSingleLine(true);search.setHint("e.g. France 24");tiviMatch.addView(search);
            button(tiviMatch,"Search local EPG",()->{
                String q=search.getText().toString().trim();
                if(q.length()<2||q.length()>120){search.setError("Enter 2–120 characters");return;}
                TivimateGuide.search(this,q,(hits,total)->runOnUiThread(()->{
                    if(isDestroyed())return;
                    if(hits.isEmpty()){new android.app.AlertDialog.Builder(this).setTitle("Saved EPG search").setMessage("No matching channel names in fresh local guides.").setPositiveButton("OK",null).show();return;}
                    String[] labels=new String[hits.size()];
                    for(int i=0;i<hits.size();i++)labels[i]=hits.get(i).label();
                    new android.app.AlertDialog.Builder(this).setTitle("EPG matches: "+total+(total>hits.size()?" (first "+hits.size()+")":"")).setItems(labels,(d,which)->{
                        TivimateGuide.SearchHit hit=hits.get(which);
                        new android.app.AlertDialog.Builder(this).setTitle("Use selected guide channel?").setMessage(hit.label()+"\n\nEnter the exact observed TiviMate channel name in the mapping field if not already filled. Save guide matching settings to apply.").setNegativeButton("Cancel",null).setPositiveButton("Fill mapping",(dd,ww)->{
                            if(alias.getText().toString().trim().isEmpty())alias.setText(q);
                            channelId.setText(hit.id);aliasSlot.setText(String.valueOf(hit.slot));
                        }).show();
                    }).setNegativeButton("Cancel",null).show();
                }));
            });
            EditText host=field(tiviMatch,"Approved public logo host (optional)","tivimate_public_logo_host","Public image hostname only, no URL",false);
            tiviMatch.addView(label("Enable logo links only for a public image host you trust. No credentials, signed URLs or private hosts. The app does not fetch images; it may share a matching plain HTTPS logo URL with Home Assistant if you enable this option. Never approve an IPTV login or stream server.",13,MUTED));
            toggle(tiviMatch,"Share public channel logo links","tivimate_logo_links_enabled",false);
            actionButton(tiviMatch,"Save guide matching settings",SoftUi.Kind.PRIMARY,()->{
                String a=alias.getText().toString().trim(),id=channelId.getText().toString().trim(),h=host.getText().toString().trim();
                if(a.length()>120||id.length()>200||a.isEmpty()!=id.isEmpty()){alias.setError("Enter both exact channel name and guide ID, or leave both blank");return;}
                if(!h.isEmpty()&&!TivimateGuide.validHost(h)){host.setError("Enter a public hostname, not a URL");return;}
                String source=aliasSlot.getText().toString().trim();
                if(!source.matches("[1-4]")){aliasSlot.setError("Choose slot 1–4");return;}
                prefs.edit().putInt("tivimate_guide_alias_slot",Integer.parseInt(source)).putString("tivimate_alias_slot_text",source).putString("tivimate_guide_alias",a).putString("tivimate_guide_channel_id",id).putString("tivimate_public_logo_host",h).apply();
                Toast.makeText(this,"Guide settings saved",Toast.LENGTH_SHORT).show();
            });
        LinearLayout tiviLogos=settingsSection(tivi,"Public channel logos");
            tiviLogos.addView(label("Optional independent public logo catalogue. Downloads channel names and logos only, not playlists or streams. Country-specific matching is preferred; a unique worldwide channel identity may match when a provider uses a different country label. Refresh the catalogue once after upgrading to enable worldwide matching. Only i.imgur.com and upload.wikimedia.org public HTTPS image links are automatically accepted. Shared logo URLs can be displayed by Home Assistant; loading them may reveal the channel to the image host. Your IPTV credentials are never sent.",13,MUTED));
            toggle(tiviLogos,"Use public channel logo catalogue","tivimate_public_catalogue_enabled",false);
            logoRefreshButton=new Button(this);logoRefreshButton.setAllCaps(false);tiviLogos.addView(logoRefreshButton);
            logoProgress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);logoProgress.setMax(1000);logoProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));tiviLogos.addView(logoProgress,new LinearLayout.LayoutParams(-1,dp(12)));
            logoProgressText=label("",14,MUTED);tiviLogos.addView(logoProgressText);
            logoRefreshButton.setOnClickListener(v->{if(!ProviderConsent.enabled(prefs,"tivimate_public_catalogue_enabled",false)){Toast.makeText(this,"Enable channel logos first.",Toast.LENGTH_SHORT).show();return;}ChannelLogos.refresh(this,msg->runOnUiThread(()->{if(!isDestroyed())refreshLogoProgress();}));refreshLogoProgress();});
            ChannelLogos.ensure(this);refreshLogoProgress();
        }

        LinearLayout spotifyPanel=appPanel(root,"Spotify","monitor_spotify",false,Color.rgb(30,215,96));
        if(!ProviderConsent.legacyProfile())toggle(spotifyPanel,"Record Spotify listening history","spotify_history_enabled",false);
        spotifyPanel.addView(label("Uses Android media sessions for track, artist, album, available artwork and playback timings. No Spotify account login or API key required. Enable monitoring to share this metadata with your configured MQTT broker.",13,MUTED));
        LinearLayout podcasts=appPanel(root,"AntennaPod","monitor_antennapod",false,Color.rgb(99,185,160));
        podcasts.addView(label("Optional podcast monitoring. Uses only Android session metadata and available artwork. Enable history separately to record listening.",13,MUTED));
        toggle(podcasts,"Record podcast listening history","antennapod_history_enabled",false);
        LinearLayout books=appPanel(root,"Smart AudioBook Player","monitor_audiobook",false,Color.rgb(207,170,114));
        books.addView(label("Optional audiobook monitoring. Shows the title, artist, album and timing exposed by the player. No external lookup.",13,MUTED));
        toggle(books,"Record audiobook listening history","audiobook_history_enabled",false);
        LinearLayout grayjayPanel=appPanel(root,"Grayjay","monitor_grayjay",false,Color.rgb(83,190,227));
        grayjayPanel.addView(label("Reads video title, creator, available artwork and timing from the local Android media session. No Grayjay account, API key or source-plugin access is needed. Enable only if you want this playback shared with your MQTT broker.",13,MUTED));
        LinearLayout ytPanel=appPanel(root,"YouTube","youtube",false,Color.rgb(255,83,83));
        LinearLayout sharedVideo=settingsSection(root,"Shared SmartTube / YouTube settings");
        sharedVideo.addView(label("Local media sessions remain available for SmartTube and YouTube. External YouTube Data API and guessed thumbnail requests remain paused. The separate SmartTube session URL artwork option is off by default.",14,WHITE));
        toggle(smartPanel,"Use public thumbnail by video ID (no API key)","smarttube_id_thumbnail",false);
        toggle(smartPanel,"Use SmartTube session thumbnail URL","smarttube_session_thumbnail",false);
        smartPanel.addView(label("Optional: fetch the matching artwork URL supplied by SmartTube when a local bitmap is missing. Live artwork only; externally fetched images are not saved in History.",13,MUTED));
        toggle(smartPanel,"Keep local SmartTube thumbnails in History","smarttube_history_artwork",false);
        smartPanel.addView(label("Optional: keep a small landscape thumbnail from the currently playing local session in Home Assistant history. Older images may be unavailable. External requests remain disabled.",13,MUTED));
        button(smartPanel,"Open shared video privacy settings",()->openSection(sharedVideo));
        button(ytPanel,"Open shared video privacy settings",()->openSection(sharedVideo));
        sharedVideo.addView(label("Titles, channel, timing, video IDs and available artwork reported by Android can be sent to your chosen MQTT broker. No Google sign-in or API request is needed. Your broker, Home Assistant Recorder and backups may retain viewing information.",13,MUTED));
        sharedVideo.addView(label("Existing external lookup preferences and API key are kept for compatibility with encrypted backups but cannot enable network requests in this candidate. Remove the saved key if no longer needed.",13,MUTED));
        actionButton(sharedVideo,"Remove saved YouTube API key and disable external lookups",SoftUi.Kind.DANGER,()->new android.app.AlertDialog.Builder(this).setTitle("Remove saved YouTube credentials?").setMessage("This removes the key and disables the two saved lookup preferences on this device. It does not revoke a Google Cloud key or erase copies in previous backups, MQTT or Home Assistant.").setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->{if(!prefs.edit().remove("youtube_api_key").putBoolean("youtube_lookup_enabled",false).putBoolean("youtube_thumbnail_enabled",false).remove("youtube_search_day").remove("youtube_search_count").commit()){credentialSaveFailed();return;}Toast.makeText(this,"Saved YouTube credentials removed",Toast.LENGTH_SHORT).show();}).show());
        button(sharedVideo,"YouTube Terms of Service",()->openProvider("https://www.youtube.com/t/terms"));
        button(sharedVideo,"Google Privacy Policy",()->openProvider("https://policies.google.com/privacy"));
        button(sharedVideo,"YouTube API developer policies",()->openProvider("https://developers.google.com/youtube/terms/developer-policies"));
        LinearLayout discovered=settingsSection(root,"Discover other media apps");
        discovered.addView(label("Play something in another app, then return here to see compatible Android media sessions. Discovery is local only and does not enable monitoring or History.",13,MUTED));
        button(discovered,"Choose other media apps",()->{
            java.util.Set<String> packages=new java.util.TreeSet<>(MediaListener.discoveredGenericPackages());
            for(String key:SecureSettings.open(this).genericMediaKeys()){
                if(key.startsWith("generic_media_")&&key.endsWith("_monitor")){
                    String name=key.substring("generic_media_".length(),key.length()-"_monitor".length());
                    if(GenericMediaPolicy.validPackage(name)&&MediaListener.app(name)==null&&GenericMediaPolicy.enabled(prefs,name))packages.add(name);
                }
            }
            if(packages.isEmpty()){
                new android.app.AlertDialog.Builder(this).setTitle("Discovered media apps").setMessage("No other compatible media apps found yet. Play something in another app, then try again.").setPositiveButton("Close",null).show();
                MediaListener.refreshCapture();return;
            }
            String[] names=packages.toArray(new String[0]);
            String[] rows=new String[names.length];
            for(int i=0;i<names.length;i++)rows[i]=GenericMediaPolicy.displayName(this,names[i])+" ("+names[i]+")"+(GenericMediaPolicy.enabled(prefs,names[i])?" — enabled":" — disabled");
            new android.app.AlertDialog.Builder(this).setTitle("Manage media apps").setItems(rows,(dialog,index)->{
                String name=names[index];
                boolean monitor=GenericMediaPolicy.enabled(prefs,name);
                boolean history=GenericMediaPolicy.historyEnabled(prefs,name);
                String[] choices={monitor?"Disable monitoring":"Enable monitoring",history?"Disable History":"Enable History","Media category"};
                new android.app.AlertDialog.Builder(this).setTitle(GenericMediaPolicy.displayName(this,name)).setItems(choices,(d,which)->{
                    if(which!=0&&!monitor){Toast.makeText(this,"Turn on monitoring for this app first.",Toast.LENGTH_SHORT).show();return;}
                    if(which==2){
                        String[] labels={"Automatic","Films","TV episodes","Videos","Live TV","Music","Podcasts","Audiobooks","Other"};
                        int selected=java.util.Arrays.asList(GenericMediaPolicy.CATEGORIES).indexOf(GenericMediaPolicy.category(prefs,name));
                        new android.app.AlertDialog.Builder(this).setTitle("Media category").setSingleChoiceItems(labels,selected,(categoryDialog,categoryIndex)->{
                            if(!GenericMediaPolicy.setCategory(prefs,name,GenericMediaPolicy.CATEGORIES[categoryIndex])){credentialSaveFailed();return;}
                            categoryDialog.dismiss();MediaListener.refreshCapture();
                        }).setNegativeButton("Cancel",null).show();return;
                    }
                    boolean enable=which==0?!monitor:!history;
                    Runnable save=()->{
                        boolean ok=which==0?GenericMediaPolicy.setMonitoring(prefs,name,enable):GenericMediaPolicy.setHistory(prefs,name,enable);
                        if(!ok){credentialSaveFailed();return;}
                        MediaListener.refreshCapture();
                        Toast.makeText(this,"Media permissions saved",Toast.LENGTH_SHORT).show();
                    };
                    if(!enable){save.run();return;}
                    new android.app.AlertDialog.Builder(this).setTitle(choices[which]+"?")
                        .setMessage(which==0?"Allow local Android session metadata and artwork from this app to be sent to your configured MQTT broker and Home Assistant. This does not enable AvoCARDo History.":"Allow recording playback activity from this app locally and synchronising it to Home Assistant. Previously recorded data is not erased by disabling permission.")
                        .setNegativeButton("Cancel",null).setPositiveButton("Allow",(a,w)->save.run()).show();
                }).setNegativeButton("Close",null).show();
            }).setNegativeButton("Close",null).show();
        });
        finishPage("Media sources");
        LinearLayout mqttPanel=visibleSection(root,null);
        toggle(mqttPanel,"Enable MQTT","mqtt_enabled",false);
        LinearLayout mqttConnection=mqttPanel;
        mqttConnection.addView(label("Use an encrypted MQTT connection (ssl://) where possible. Plain tcp:// is only for trusted private networks or encrypted tunnels. Save your settings before turning MQTT on.",13,MUTED));
        EditText name=field(mqttConnection,"Device name","device_name","Living Room TV / Android phone",false), broker=field(mqttConnection,"MQTT broker address","broker","ssl://broker.example:8883",false), user=field(mqttConnection,"MQTT username","username","Dedicated MQTT account",false), pass=field(mqttConnection,"MQTT password","password","Password",true);
        TextView transportStatus=label("",14,MUTED);mqttConnection.addView(transportStatus);
        CheckBox plainConsent=new CheckBox(this);plainConsent.setText(MqttTransportPolicy.ACKNOWLEDGEMENT);plainConsent.setTextColor(WHITE);mqttConnection.addView(plainConsent);
        Runnable showTransport=()->{
            String address=broker.getText().toString().trim();
            boolean plain=MqttTransportPolicy.isPlain(address);
            transportStatus.setText(MqttTransportPolicy.description(address)+(plain?"\n"+MqttTransportPolicy.WARNING:""));
            transportStatus.setTextColor(plain?Appearance.warning(this):MUTED);
            plainConsent.setVisibility(plain?View.VISIBLE:View.GONE);
        };
        broker.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence value,int start,int count,int after){}
            public void onTextChanged(CharSequence value,int start,int before,int count){plainConsent.setChecked(false);showTransport.run();}
            public void afterTextChanged(android.text.Editable value){}
        });
        showTransport.run();
        actionButton(mqttConnection,"Save MQTT settings",SoftUi.Kind.PRIMARY,()->{
            String address=broker.getText().toString().trim();
            if(!address.isEmpty()&&!ConnectionChecks.validBroker(address)){broker.setError("Enter the MQTT address and port, starting with ssl:// or tcp://.");return;}
            if(!MqttTransportPolicy.maySave(address,plainConsent.isChecked())){
                Toast.makeText(this,"Acknowledge the unencrypted MQTT warning before saving.",Toast.LENGTH_LONG).show();return;
            }
            if(!prefs.edit().putString("device_name",name.getText().toString()).putString("broker",address).putString("username",user.getText().toString()).putString("password",pass.getText().toString()).commit()){credentialSaveFailed();return;}
            Toast.makeText(this,"Settings saved",Toast.LENGTH_SHORT).show();
        });
        connectionButton(mqttConnection,"Test MQTT connection",()->{
            String uri=broker.getText().toString().trim(),u=user.getText().toString(),p=pass.getText().toString();
            boolean accepted=plainConsent.isChecked();
            return ()->MqttTransportPolicy.mayTest(uri,accepted)?ConnectionChecks.mqtt(this,uri,u,p):
                new ConnectionChecks.Result(false,"Check the broker address and acknowledge the unencrypted MQTT warning if shown.");
        });
        mqttConnection.addView(label("Test your connection before saving. The test does not send viewing data, discovery information or MQTT messages.",13,MUTED));
        LinearLayout restriction=settingsSection(mqttPanel,"Network restrictions");
        restriction.addView(label("Pause MQTT away from your chosen home Wi-Fi unless an allowed VPN is the app’s active network. Other media monitoring and enabled offline recording continue. This is a connection-saving preference, not a security boundary.",13,MUTED));
        Switch restrictNetwork=new Switch(this);restrictNetwork.setText("Restrict MQTT to home Wi-Fi or VPN");restrictNetwork.setTextColor(WHITE);
        restrictNetwork.setChecked(prefs.getBoolean(MqttNetworkPolicy.RESTRICT,false));restriction.addView(restrictNetwork);
        homeWifiField=field(restriction,"Home Wi-Fi name",MqttNetworkPolicy.HOME,"Exact Wi-Fi name (SSID)",false);
        button(restriction,"Use current Wi-Fi",this::chooseCurrentHomeWifi);
        Switch permitVpn=new Switch(this);permitVpn.setText("Allow active VPN");permitVpn.setTextColor(WHITE);
        permitVpn.setChecked(prefs.getBoolean(MqttNetworkPolicy.VPN,true));restriction.addView(permitVpn);
        networkRuleInfo=label("",13,MUTED);restriction.addView(networkRuleInfo);
        button(restriction,"Allow background Wi-Fi recognition",this::allowBackgroundWifiRecognition);
        actionButton(restriction,"Save network restrictions",SoftUi.Kind.PRIMARY,()->{
            String home=homeWifiField.getText().toString();
            if(!home.isEmpty()&&!MqttNetworkPolicy.validName(home)){homeWifiField.setError("Enter a valid exact Wi-Fi name (1–32 UTF-8 bytes).");return;}
            if(restrictNetwork.isChecked()&&home.isEmpty()&&!permitVpn.isChecked()){
                homeWifiField.setError("Choose a home Wi-Fi name or allow a VPN.");return;
            }
            if(!prefs.edit().putBoolean(MqttNetworkPolicy.RESTRICT,restrictNetwork.isChecked()).putString(MqttNetworkPolicy.HOME,home).putBoolean(MqttNetworkPolicy.VPN,permitVpn.isChecked()).commit()){credentialSaveFailed();return;}
            MqttBridge.networkRuleChanged();refreshNetworkRuleInfo();
            Toast.makeText(this,"Network restrictions saved",Toast.LENGTH_SHORT).show();
        });
        refreshNetworkRuleInfo();
        button(mqttPanel,"Saved devices",this::showSavedDevices);
        LinearLayout mqttAdvanced=settingsSection(mqttPanel,"Advanced: device identity");
        EditText identity=field(mqttAdvanced,"MQTT device ID (advanced)","device_id","ac_ or legacy mb_ plus 16 lowercase hex digits",false);
        identity.setText(MqttBridge.deviceId(prefs));
        button(mqttAdvanced,"Restore this device’s MQTT ID",()->confirmIdentityRestore(identity));
        finishPage("MQTT connection");
        LinearLayout backupPanel=root;
        LinearLayout intro=visibleSection(backupPanel,"Keep your setup safe");
        intro.setBackground(SoftUi.shape(this,SoftUi.soft(this),Appearance.border(this),0));
        intro.addView(label("Back up your saved settings, move them to another device or restore them from a file.",15,WHITE));
        LinearLayout files=visibleSection(backupPanel,"Backup & restore");
        actionButton(files,"Back up settings to a file",SoftUi.Kind.PRIMARY,()->chooseBackup(EXPORT_SETTINGS));
        button(files,"Restore settings from a file",()->chooseBackup(IMPORT_SETTINGS));
        button(files,"Check a backup file",()->chooseBackup(VERIFY_SETTINGS));
        LinearLayout lanPanel=visibleSection(backupPanel,"Transfer over home network");
        lanPanel.addView(label("Move settings securely between devices on the same trusted network. On the destination choose Receive; on the configured device scan its one-use QR code.",14,MUTED));
        pairingTiles(lanPanel);
        button(lanPanel,"Transfer settings using an encrypted file",()->chooseBackup(TRANSFER_SETTINGS));
        LinearLayout devices=visibleSection(backupPanel,"Saved devices");
        devices.addView(label("Remember existing names and MQTT IDs for new installations and device recovery.",14,MUTED));
        actionButton(devices,"Saved devices",SoftUi.Kind.SOFT,this::showSavedDevices);
        backupPanel.addView(label("Transfers are encrypted. Choose the intended recipient to recover an identity; the receiver must approve it. MQTT stays off after ordinary restore until reviewed. EPG connection settings can be restored together with other categories. Use only trusted files and networks.",13,MUTED));
        finishPage("Backup and restore");
        LinearLayout about=root;
        about.addView(label("AvoCARDo "+InstalledVersion.display()+" • Android and Android TV",14,WHITE));
        about.addView(label("Original software: Apache 2.0. Third-party rights remain separate.",13,MUTED));
        about.addView(label("This product uses the TMDB API but is not endorsed or certified by TMDB.",14,WHITE));
        tmdbLogoHost=new LinearLayout(this);tmdbLogoHost.setOrientation(LinearLayout.VERTICAL);about.addView(tmdbLogoHost,new LinearLayout.LayoutParams(-1,-2));
        button(about,"↗ Visit TMDB (website)",()->openProvider("https://www.themoviedb.org/"));
        about.addView(label("TVmaze data: CC BY-SA 4.0. Artwork rights remain separate.",13,MUTED));
        button(about,"↗ TVmaze API and attribution (website)",()->openProvider("https://www.tvmaze.com/api"));
        button(about,"↗ TVmaze data licence — CC BY-SA 4.0 (website)",()->openProvider("https://creativecommons.org/licenses/by-sa/4.0/"));
        button(about,"Licences and third-party credits (offline)",this::showLicences);
        button(about,"↗ GitHub Sponsors (website)",()->openProvider("https://github.com/sponsors/BazzForge"));
        button(about,"↗ Open project on GitHub (website)",()->openProvider("https://github.com/BazzForge/avocardo"));
        finishPage("About and licences");
        LinearLayout updates=visibleSection(root,"Software updates");
        updates.addView(label("Installed: "+InstalledVersion.display(),14,MUTED));
        updateStatus=label("Check for a newer version whenever you’re ready.",16,WHITE);updates.addView(updateStatus);
        aboutUpdateAction=updateButton("Download & install",true,this::downloadAndInstallUpdate);aboutUpdateAction.setVisibility(View.GONE);updates.addView(aboutUpdateAction);
        aboutDownloadStatus=label("",13,MUTED);aboutDownloadStatus.setVisibility(View.GONE);updates.addView(aboutDownloadStatus);
        // Keep the available release's actions together. Installed release
        // notes and optional update preferences stay in the disclosure below.
        LinearLayout updateLinks=new LinearLayout(this);updateLinks.setOrientation(LinearLayout.HORIZONTAL);
        aboutAvailableNotes=updateButton("What’s new",false,()->{if(availableUpdate!=null)showReleaseNotes(availableUpdate);});
        aboutAvailableNotes.setVisibility(View.GONE);
        LinearLayout.LayoutParams notesParams=new LinearLayout.LayoutParams(0,-2,1);notesParams.rightMargin=dp(4);
        updateLinks.addView(aboutAvailableNotes,notesParams);
        aboutCheckButton=updateButton("Check for updates",false,()->{updateDisabledInProcess=false;checkGitHubUpdate(true);});
        updateLinks.addView(aboutCheckButton,new LinearLayout.LayoutParams(0,-2,1));
        updates.addView(updateLinks);
        LinearLayout updateSettings=settingsSection(updates,"Update settings");
        updateSettings.addView(updateButton("Installed version release notes",false,()->showReleaseNotes(null)));
        updateSettings.addView(label("Checks on app open. Downloads and installation always require your approval.",13,MUTED));
        Switch betaUpdates=new Switch(this);
        betaUpdates.setText("Use beta update channel");
        betaUpdates.setTextColor(WHITE);
        betaUpdates.setPadding(0,dp(8),0,dp(8));
        betaUpdates.setChecked(UpdateAlerts.betaEnabled(this));
        updateSettings.addView(betaUpdates);
        updateSettings.addView(label("On: only beta releases are offered. Off: only stable releases are offered. Switching channels never uninstalls or downgrades the app; a newer version must be available.",13,MUTED));
        betaUpdates.setOnCheckedChangeListener((v,on)->{
            UpdateAlerts.setBetaEnabled(this,on);
            invalidateUpdateCheck();
            gitHubCheckInterval=GitHubUpdates.CHECK_INTERVAL_MS;
            if(updateDisabledInProcess)setUpdateMessage("Update channel changed. In-app checks are paused.");
            else checkGitHubUpdate(true);
        });
        Switch updateAlerts=new Switch(this);
        updateAlerts.setText("Notify me when an update is available");
        updateAlerts.setTextColor(WHITE);
        updateAlerts.setPadding(0,dp(8),0,dp(8));
        updateAlerts.setChecked(UpdateAlerts.enabled(this));
        updateSettings.addView(updateAlerts);
        updateAlertStatus=label("",13,MUTED);updateSettings.addView(updateAlertStatus);
        updateSettings.addView(label("Optional background checks about every 6 hours when Android allows. No Home Assistant or MQTT connection needed. Nothing is downloaded or installed automatically.",13,MUTED));
        updateAlerts.setOnCheckedChangeListener((v,on)->{
            UpdateAlerts.setEnabled(this,on);
            if(on&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},UPDATE_ALERT_PERMISSION);
            }else if(on&&!updateDisabledInProcess){
                checkGitHubUpdate(true);
            }
            refreshUpdateAlerts();
        });
        updateSettings.addView(updateButton("Android notification settings",false,()->{
            try{startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}
            catch(Exception e){startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));}
        }));
        pauseUpdatesButton=updateButton("Pause in-app checks",false,()->{
            if(updateDownloading){Toast.makeText(this,"An update is downloading",Toast.LENGTH_SHORT).show();return;}
            updateDisabledInProcess=!updateDisabledInProcess;
            if(updateDisabledInProcess){invalidateUpdateCheck();setUpdateMessage("In-app update checks are paused until you reopen the app. Background notifications have their own setting.");}
            else{setUpdateMessage("Automatic update checks are back on.");checkGitHubUpdate(true);}
            updatePauseLabel();
        });updateSettings.addView(pauseUpdatesButton);
        if(RemoteLocator.supported(this)){
            LinearLayout locator=visibleSection(root,"Shield remote locator · experimental");
            locator.addView(label("Use the NVIDIA remote locator. Enable Home Assistant control only on your trusted MQTT broker. Background launching may be restricted by Android.",13,MUTED));
            Switch locatorEnabled=new Switch(this);locatorEnabled.setText("Enable Find remote in Home Assistant");locatorEnabled.setTextColor(WHITE);locatorEnabled.setChecked(prefs.getBoolean(RemoteLocator.PREF,false));locator.addView(locatorEnabled);
            locatorEnabled.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean(RemoteLocator.PREF,on).apply());
            button(locator,"Test Find remote on this Shield",()->Toast.makeText(this,RemoteLocator.launch(this),Toast.LENGTH_LONG).show());
        }
        LinearLayout diagPanel=visibleSection(root,"Diagnostics");
        button(diagPanel,"Performance snapshot",()->{
            try{
                final String report=PerformanceSnapshot.capture(this);
                TextView preview=label(report,13,WHITE);
                preview.setTextIsSelectable(true);
                ScrollView performanceScroll=VisibleScrollbars.create(this);
                performanceScroll.setPadding(dp(20),dp(8),dp(20),dp(8));
                performanceScroll.addView(preview);
                LinearLayout panel=new LinearLayout(this);
                panel.setOrientation(LinearLayout.VERTICAL);
                panel.addView(performanceScroll,new LinearLayout.LayoutParams(-1,dp(tvLayout?200:320)));
                new android.app.AlertDialog.Builder(this).setTitle("Performance snapshot")
                    .setView(panel).setNegativeButton("Close",null)
                    .setPositiveButton("Copy report",(d,w)->{
                        android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                        if(clipboard==null){Toast.makeText(this,"Clipboard unavailable",Toast.LENGTH_SHORT).show();return;}
                        ClipData clip=ClipData.newPlainText("AvoCARDo performance snapshot",report);
                        if(Build.VERSION.SDK_INT>=33){
                            PersistableBundle extras=new PersistableBundle();
                            extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);
                            clip.getDescription().setExtras(extras);
                        }
                        clipboard.setPrimaryClip(clip);
                        Toast.makeText(this,"Performance report copied",Toast.LENGTH_SHORT).show();
                    }).show();
            }catch(RuntimeException unavailable){
                Toast.makeText(this,"Performance snapshot unavailable",Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout technicalPanel=settingsSection(diagPanel,"Technical readings");
        details=label("",14,MUTED);details.setTextIsSelectable(true);technicalPanel.addView(details);
        button(diagPanel,"Clear recent troubleshooting logs",()->{MediaListener.clearDiagnosticHistory();Toast.makeText(this,"Troubleshooting logs cleared. Live information is unchanged.",Toast.LENGTH_SHORT).show();});
        button(diagPanel,"Show or hide technical media data",()->{showRaw=!showRaw;syncTechnicalDiagnostics();refresh();});raw=label("",12,MUTED);raw.setTextIsSelectable(true);raw.setVisibility(View.GONE);diagPanel.addView(raw);
        diagPanel.addView(label("The standard report contains app version, Android version and technical health checks only. It excludes media titles, viewing history, server addresses, device identifiers and credentials.",13,MUTED));
        button(diagPanel,"Share safe diagnostic report",()->previewDiagnostics(false,false));
        button(diagPanel,"Copy safe diagnostic report",()->previewDiagnostics(false,true));
        LinearLayout privateDiagnostics=settingsSection(diagPanel,"Advanced · private diagnostic data");
        privateDiagnostics.addView(label("Full reports can include sensitive information from media apps, including titles, URLs and recent activity. Use only for private troubleshooting. Do not post them publicly.",13,MUTED));
        button(privateDiagnostics,"Review full diagnostic report",()->previewDiagnostics(true,false));
        root.addView(label("Selected media sessions and optional TiviMate observations are captured. No screen recording or notification messages are read. TiviMate estimates are not confirmed playback.",13,MUTED));
        finishPage("Diagnostics & updates");
        // Keep editable settings and unsaved fields. History settings and the About logo load on demand.
        normalizeActionSpacing(root);
        buildDrawer();
        styleTvControls(shell);
        if(tvLayout)shell.getViewTreeObserver().addOnGlobalFocusChangeListener((old,next)->{
            if(!drawerOpen&&next!=null&&inside(next,pages.get(currentPage))&&next.isFocusable()&&next.isEnabled()){
                tvPageFocus.put(currentPage,next);revealTvFocus(next);
            }
        });
        String destination=UpdateAlerts.OPEN_UPDATES.equals(getIntent().getAction())?"Diagnostics & updates":saved==null?"Welcome":saved.getString(STATE_PAGE,"Welcome");
        if("Diagnostics".equals(destination))destination="Diagnostics & updates"; // Restore pre-upgrade saved navigation.
        showNativePage(pages.containsKey(destination)?destination:"Welcome");
        updateDashboard();
    }
    private String safeDiagnostics() throws Exception{
        boolean mqtt=prefs.getBoolean("mqtt_enabled",false);
        return SafeDiagnostics.report(BuildConfig.VERSION_NAME,Build.VERSION.SDK_INT,tvLayout,
            enabledComponent("enabled_notification_listeners",MediaListener.class),
            MediaListener.listenerReady,prefs.getBoolean("monitor",true),
            MonitoringService.running(),MonitoringService.authorized(this),
            MonitoringService.batteryExempt(this),MonitoringService.backgroundRestricted(this),
            mqtt,MediaListener.mqttStatus,LocalHistory.open(this).enabled(),
            UpdateAlerts.enabled(this),UpdateAlerts.canPost(this),MqttBridge.diagnostics(),
            MediaListener.latest.state);
    }
    private void previewDiagnostics(boolean full,boolean copy){
        if(full){
            // A full private report requests exactly one fresh detailed sample.
            // Repeated taps cannot queue multiple captures or dialogs.
            if(fullReportPending)return;
            fullReportPending=true;
            try{
                if(MediaListener.requestTechnicalReport(technicalOwner,report->{
                    fullReportPending=false;
                    if(!technicalPageVisible())return;
                    if(report==null){Toast.makeText(this,"Couldn’t prepare the report. Try again.",Toast.LENGTH_LONG).show();return;}
                    showDiagnosticReport(true,copy,report);
                })){
                    if(fullReportPending)Toast.makeText(this,"Preparing private diagnostic report…",Toast.LENGTH_SHORT).show();
                    return;
                }
            }catch(RuntimeException ignored){}
            fullReportPending=false;
            Toast.makeText(this,"Couldn’t prepare the report. Try again.",Toast.LENGTH_LONG).show();return;
        }
        final String report;
        try{report=safeDiagnostics();}
        catch(Exception failure){
            Toast.makeText(this,"Couldn’t prepare the report. Try again.",Toast.LENGTH_LONG).show();return;
        }
        showDiagnosticReport(false,copy,report);
    }
    private void showDiagnosticReport(boolean full,boolean copy,String report){
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(20),dp(8),dp(20),dp(8));
        panel.addView(label(full?"Private report: review every field. It may contain personal titles, URLs and activity. Never share it publicly.":"Review the technical information below. Your media titles, history, addresses and credentials are not included.",14,MUTED));
        TextView preview=label(report,13,WHITE);preview.setTextIsSelectable(true);
        ScrollView scroll=VisibleScrollbars.create(this);scroll.addView(preview);
        panel.addView(scroll,new LinearLayout.LayoutParams(-1,dp(tvLayout?200:280)));
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
            .setTitle(full?"Private diagnostic report":"Safe diagnostic report")
            .setView(panel).setNegativeButton("Cancel",null)
            .setPositiveButton(copy?"Copy report":"Share report",(d,w)->{
                if(copy){
                    ClipData clip=ClipData.newPlainText("AvoCARDo diagnostics",report);
                    if(Build.VERSION.SDK_INT>=33){
                        PersistableBundle extras=new PersistableBundle();
                        extras.putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true);
                        clip.getDescription().setExtras(extras);
                    }
                    ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(clip);
                    Toast.makeText(this,"Report copied",Toast.LENGTH_SHORT).show();
                }else{
                    Intent send=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,report);
                    startActivity(Intent.createChooser(send,"Share diagnostics"));
                }
            }).create();
        if(full)ScreenshotPolicy.apply(this,dialog.getWindow(),true);
        dialog.show();
    }
    private void confirmIdentityRestore(EditText identity){
        String id=identity.getText().toString().trim();
        if(!MqttBridge.validDeviceId(id)){
            identity.setError("Enter a valid device ID.");
            return;
        }
        if(!DeviceDirectory.canChangeIdentity(this,prefs)){
            Toast.makeText(this,"Turn off MQTT and offline recording; reconcile any enrolled or pending offline history first.",Toast.LENGTH_LONG).show();
            return;
        }
        new android.app.AlertDialog.Builder(this)
            .setTitle("Restore this device identity?")
            .setMessage("Only restore an ID from this same device after reinstall. Never reuse an ID from another active installation.")
            .setNegativeButton("Cancel",null)
            .setPositiveButton("Restore",(dialog,which)->{
                synchronized(prefs){
                    if(!DeviceDirectory.canChangeIdentity(this,prefs)){
                        Toast.makeText(this,"Turn off MQTT and offline recording; reconcile any enrolled or pending offline history first.",Toast.LENGTH_LONG).show();
                        return;
                    }
                    if(!prefs.edit().putString("device_id",id).commit()){
                        credentialSaveFailed();
                        return;
                    }
                }
                identity.setText(id);
                Toast.makeText(this,"Device identity restored",Toast.LENGTH_LONG).show();
            }).show();
    }
    private LinearLayout updateBanner;
    private TextView updateVersions,updateStatus,updateDownloadStatus,welcomeUpdateStatus,aboutDownloadStatus;
    private Button updateAction,aboutUpdateAction,welcomeNotesButton,aboutAvailableNotes,aboutCheckButton,pauseUpdatesButton;
    private Button updateButton(String text,boolean primary,Runnable action){
        Button b=new Button(this);b.setText(text);b.setTextSize(14);SoftUi.button(b,primary?SoftUi.Kind.PRIMARY:SoftUi.Kind.OUTLINE);b.setOnClickListener(v->action.run());
        b.setLayoutParams(actionSpacing());return b;
    }
    private void updatePauseLabel(){if(pauseUpdatesButton!=null)pauseUpdatesButton.setText(updateDisabledInProcess?"Resume in-app checks":"Pause in-app checks");}
    private void setUpdateMessage(String message){
        if(updateStatus!=null)updateStatus.setText(message);
        if(welcomeUpdateStatus!=null){welcomeUpdateStatus.setText(message);welcomeUpdateStatus.setVisibility(View.VISIBLE);}
        updatePauseLabel();
    }
    private void setDownloadMessage(String message){
        for(TextView view:new TextView[]{updateDownloadStatus,aboutDownloadStatus})if(view!=null){view.setText(message);view.setVisibility(message.isEmpty()?View.GONE:View.VISIBLE);}
    }
    private void setInstallEnabled(boolean enabled){if(updateAction!=null)updateAction.setEnabled(enabled);if(aboutUpdateAction!=null)aboutUpdateAction.setEnabled(enabled);}
    private void showReleaseNotes(GitHubUpdates.Candidate candidate){
        String version=candidate==null?BuildConfig.VERSION_NAME:candidate.version;
        String notes=candidate==null?GitHubUpdates.installedNotes(this,version):candidate.notes;
        if(notes==null||notes.trim().isEmpty())notes="Release notes aren’t available for this version yet.";
        TextView text=label(notes,14,WHITE);text.setPadding(dp(22),dp(12),dp(22),dp(18));text.setTextIsSelectable(true);
        ScrollView scroll=VisibleScrollbars.create(this);scroll.addView(text);
        new android.app.AlertDialog.Builder(this).setTitle("What’s new · "+(candidate==null?InstalledVersion.display():candidate.displayVersion())).setView(scroll).setPositiveButton("Close",null).show();
    }
    private static final int UPDATE_ALERT_PERMISSION=81;
    private TextView updateAlertStatus;
    private void refreshUpdateAlerts(){
        if(updateAlertStatus==null)return;
        boolean scheduled=UpdateAlerts.ensureScheduled(this);
        updateAlertStatus.setText(!UpdateAlerts.enabled(this)?"Update notifications are off.":!UpdateAlerts.canPost(this)?"Android notifications are blocked. Allow them in notification settings.":scheduled?"Update notifications are on.":"Android couldn’t schedule background checks. Open AvoCARDo to check manually.");
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);
        if(pageRoot!=null&&UpdateAlerts.OPEN_UPDATES.equals(intent.getAction())){closeDrawer();showNativePage("Diagnostics & updates");updateDisabledInProcess=false;checkGitHubUpdate(true);}
    }
    private boolean updateDownloading;
    private java.util.concurrent.Future<?> updateDownloadRequest;
    private GitHubUpdates.Candidate availableUpdate;
    private long lastGitHubCheck=-1, gitHubCheckInterval=GitHubUpdates.CHECK_INTERVAL_MS;
    private boolean updateChecking,updateDisabledInProcess;
    private int updateGeneration;
    private java.util.concurrent.Future<?> updateRequest;
    private void renderUpdateCandidate(GitHubUpdates.Candidate candidate){
        availableUpdate=candidate;
        if(updateBanner==null)return;
        updateBanner.setVisibility(candidate==null?View.GONE:View.VISIBLE);
        updateVersions.setText(candidate==null?"":"Current: "+InstalledVersion.display()+"\nAvailable: "+candidate.displayVersion());
        boolean available=candidate!=null;
        welcomeNotesButton.setVisibility(available?View.VISIBLE:View.GONE);
        if(aboutAvailableNotes!=null){aboutAvailableNotes.setVisibility(available?View.VISIBLE:View.GONE);aboutAvailableNotes.setContentDescription(available?"What’s new in "+candidate.displayVersion():"What’s new");}
        if(aboutCheckButton!=null)aboutCheckButton.setText(available?"Check again":"Check for updates");
        if(aboutUpdateAction!=null)aboutUpdateAction.setVisibility(available?View.VISIBLE:View.GONE);
        setInstallEnabled(available&&!updateDownloading&&!updateChecking);
        if(!updateDownloading)setDownloadMessage("");
    }
    private void invalidateUpdateCheck(){
        updateGeneration++;updateChecking=false;lastGitHubCheck=-1;updateDownloading=false;
        if(updateDownloadRequest!=null){updateDownloadRequest.cancel(true);updateDownloadRequest=null;}
        if(updateRequest!=null){updateRequest.cancel(true);updateRequest=null;}
        renderUpdateCandidate(null);
    }
    private void checkGitHubUpdate(boolean manual){
        if(updateStatus==null||updateChecking||updateDownloading||isDestroyed())return;
        if(updateDisabledInProcess)return;
        long now=android.os.SystemClock.elapsedRealtime();
        if(!GitHubUpdates.due(now,lastGitHubCheck,gitHubCheckInterval)
            &&(!manual||gitHubCheckInterval==GitHubUpdates.RATE_LIMIT_INTERVAL_MS)){
            if(manual)setUpdateMessage("GitHub is limiting update checks. Please try again later.");
            return;
        }
        updateChecking=true;lastGitHubCheck=now;
        setUpdateMessage("Checking for updates…");setInstallEnabled(false);
        final int generation=updateGeneration;
        final boolean includeBeta=UpdateAlerts.betaEnabled(this);
        java.lang.ref.WeakReference<MainActivity> owner=new java.lang.ref.WeakReference<>(this);
        updateRequest=connectionWorker.submit(()->{
            GitHubUpdates.Candidate result=null;String status;boolean successful=false,rateLimited=false;
            try{result=GitHubUpdates.check(BuildConfig.VERSION_NAME,BuildConfig.VERSION_CODE,true,includeBeta);successful=true;status=result==null?(includeBeta?"No newer beta update":"No newer stable update"):"Update available: "+result.displayVersion();}
            catch(Exception failure){rateLimited=GitHubUpdates.rateLimited(failure);status=rateLimited?"GitHub is limiting update checks. Please try again later.":"Couldn’t check for updates. Try again when connected; automatic checks will retry sooner.";}
            final long nextInterval=GitHubUpdates.retryInterval(successful,rateLimited);
            final GitHubUpdates.Candidate candidate=result;final String message=status;
            new Handler(Looper.getMainLooper()).post(()->{
                MainActivity a=owner.get();
                if(a==null||a.isDestroyed()||a.updateGeneration!=generation)return;
                a.updateChecking=false;a.updateRequest=null;
                a.lastGitHubCheck=android.os.SystemClock.elapsedRealtime();a.gitHubCheckInterval=nextInterval;
                a.setUpdateMessage(message);
                a.renderUpdateCandidate(candidate);
                if(candidate!=null)UpdateAlerts.offer(a,candidate);
            });
        });
    }
    private void downloadAndInstallUpdate(){
        GitHubUpdates.Candidate candidate=availableUpdate;
        if(candidate==null||updateDownloading||updateChecking||isDestroyed()||!GitHubUpdates.channelMatches(UpdateAlerts.betaEnabled(this),candidate.beta))return;
        if(!getPackageManager().canRequestPackageInstalls()){
            setDownloadMessage("Allow installs from AvoCARDo in Android settings, then tap Download & install again.");
            try{startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,android.net.Uri.parse("package:"+getPackageName())));}
            catch(Exception e){setDownloadMessage("Installation permission is unavailable on this device.");}
            return;
        }
        updateDownloading=true;setInstallEnabled(false);
        setDownloadMessage("Downloading and checking the update…");
        final int generation=updateGeneration;
        Context app=getApplicationContext();
        java.lang.ref.WeakReference<MainActivity> owner=new java.lang.ref.WeakReference<>(this);
        updateDownloadRequest=apkWorker.submit(()->{
            java.io.File apk=null;
            try{apk=GitHubUpdates.download(app,candidate);}catch(Exception ignored){}
            final java.io.File verified=apk;
            new Handler(Looper.getMainLooper()).post(()->{
                MainActivity a=owner.get();
                if(a==null||a.isDestroyed()||a.updateGeneration!=generation||!GitHubUpdates.channelMatches(UpdateAlerts.betaEnabled(a),candidate.beta)){
                    if(verified!=null)verified.delete();return;
                }
                a.updateDownloading=false;a.updateDownloadRequest=null;a.setInstallEnabled(true);
                if(verified==null){a.setDownloadMessage("Download or verification failed. No APK was installed.");return;}
                if(!a.uiResumed){verified.delete();a.setDownloadMessage("Return to the app and tap Download & install again.");return;}
                try{
                    android.net.Uri uri=androidx.core.content.FileProvider.getUriForFile(a,a.getPackageName()+".updates",verified);
                    Intent install=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    a.startActivity(install);
                    a.setDownloadMessage("Verified APK — confirm the update in Android.");
                    // Installer retains the URI grant; stale cached APKs are removed on a later download.
                }catch(Exception failure){verified.delete();a.setDownloadMessage("Android installer unavailable. No APK was installed.");}
            });
        });
    }
    private void openProvider(String url){
        try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}
        catch(Exception ex){Toast.makeText(this,"No browser is available to open this link.",Toast.LENGTH_SHORT).show();}
    }
    private static String tvmazeRecord(String raw){
        try{
            java.net.URI u=new java.net.URI(raw);String path=u.getPath();
            if("https".equals(u.getScheme())&&"www.tvmaze.com".equals(u.getHost())&&u.getUserInfo()==null&&u.getPort()==-1&&path!=null&&path.matches("/(shows|episodes)/[0-9]+(?:[-/][A-Za-z0-9-]+)*/?")&&path.equals(u.getRawPath()))
                return "https://www.tvmaze.com"+path;
        }catch(Exception ignored){}
        return "https://www.tvmaze.com/";
    }
    // Only bundled, checksum-verified attribution art; no remote or user HTML.
    private void addTmdbLogo(LinearLayout parent){
        try(java.io.InputStream in=getAssets().open("attribution/tmdb.svg")){
            java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
            byte[] buffer=new byte[4096];int count;
            while((count=in.read(buffer))!=-1)out.write(buffer,0,count);
            String data=android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);
            tmdbLogo=new android.webkit.WebView(this);
            android.webkit.WebSettings settings=tmdbLogo.getSettings();
            settings.setJavaScriptEnabled(false);settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);settings.setBlockNetworkLoads(true);settings.setDomStorageEnabled(false);
            tmdbLogo.setBackgroundColor(Color.TRANSPARENT);tmdbLogo.setFocusable(false);tmdbLogo.setVerticalScrollBarEnabled(false);tmdbLogo.setHorizontalScrollBarEnabled(false);
            tmdbLogo.setContentDescription("TMDB official attribution logo");
            parent.addView(tmdbLogo,new LinearLayout.LayoutParams(dp(128),dp(25)));
            tmdbLogo.loadDataWithBaseURL(null,"<!doctype html><html><head><meta name='viewport' content='width=device-width, initial-scale=1'><meta http-equiv='Content-Security-Policy' content=\"default-src 'none'; img-src data:; style-src 'unsafe-inline'\"></head><body style='margin:0'><img alt='TMDB' style='display:block;width:100%;height:auto' src='data:image/svg+xml;base64,"+data+"'></body></html>","text/html","UTF-8",null);
        }catch(Exception ignored){parent.addView(label("TMDB logo unavailable — see provider credits.",12,MUTED));}
    }
    private void showLicences(){
        String[] titles={"Apache 2.0 licence","AvoCARDo copyright notice","Third-party credits (review draft)"};
        String[] names={"LICENSE","NOTICE","THIRD_PARTY_NOTICES.md"};
        new android.app.AlertDialog.Builder(this).setTitle("Licences and third-party credits")
            .setItems(titles,(d,which)->{
                try(java.io.InputStream in=getAssets().open("legal/"+names[which])){
                    java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
                    byte[] buffer=new byte[4096];int count;
                    while((count=in.read(buffer))!=-1)out.write(buffer,0,count);
                    String document=new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);
                    if(tvLayout){new TvLicenceDialog(this,titles[which],document).show();return;}
                    TextView body=label(document,14,WHITE);
                    body.setTextIsSelectable(true);body.setPadding(dp(16),dp(8),dp(16),dp(16));
                    ScrollView scroll=VisibleScrollbars.create(this);scroll.setFillViewport(true);scroll.setFocusable(true);scroll.addView(body);
                    new android.app.AlertDialog.Builder(this).setTitle(titles[which]).setView(scroll).setPositiveButton("Close",null).show();
                }catch(java.io.IOException ex){Toast.makeText(this,"Couldn’t open the licence file.",Toast.LENGTH_LONG).show();}
            }).setNegativeButton("Close",null).show();
    }
    private static Button dialogButton(android.app.Dialog dialog,int which){
        return dialog instanceof TvActionDialog?((TvActionDialog)dialog).action(which):((android.app.AlertDialog)dialog).getButton(which);
    }
    private static void enableDialogPositive(android.app.Dialog dialog,boolean enabled){
        if(dialog instanceof TvActionDialog)((TvActionDialog)dialog).enablePositive(enabled);
        else{Button b=dialogButton(dialog,android.app.AlertDialog.BUTTON_POSITIVE);if(b!=null)b.setEnabled(enabled);}
    }
    private boolean lanBusy(){return lanReceiver!=null||lanSender!=null||lanDialog!=null;}
    private Runnable pairingExpiry;
    private void stopLan(){
        if(pairingExpiry!=null){handler.removeCallbacks(pairingExpiry);pairingExpiry=null;}
        lanGeneration++;
        if(lanReceiver!=null){lanReceiver.close();lanReceiver=null;}
        if(lanSender!=null){lanSender.close();lanSender=null;}
        if(lanDialog!=null){android.app.Dialog d=lanDialog;lanDialog=null;d.dismiss();}
    }
    private void lanMessage(String title,String msg){
        if(!isFinishing()&&!isDestroyed())new android.app.AlertDialog.Builder(this).setTitle(title).setMessage(msg).setPositiveButton("OK",null).show();
    }
    private void chooseLanReceiver(){
        if(backupBusy||lanBusy())return;
        try{
            java.util.List<java.net.InetAddress> list=LanTransfer.addresses();
            if(list.isEmpty()){lanMessage("No local connection","Connect the device to a private Wi-Fi or Ethernet network.");return;}
            if(list.size()==1){startLanReceiver(list.get(0));return;}
            String[] names=new String[list.size()];for(int i=0;i<names.length;i++)names[i]=list.get(i).getHostAddress();
            new android.app.AlertDialog.Builder(this).setTitle("Choose local network address").setItems(names,(d,w)->startLanReceiver(list.get(w))).setNegativeButton("Cancel",null).show();
        }catch(Exception e){lanMessage("Cannot receive","Local network address unavailable.");}
    }
    private void startLanReceiver(java.net.InetAddress address){
        if(backupBusy||lanBusy())return;
        try{lanReceiver=new LanTransfer.Session(address);}catch(Exception e){lanMessage("Cannot receive","Unable to open a temporary local listener.");return;}
        final LanTransfer.Session session=lanReceiver;
        final long generation=++lanGeneration;
        LinearLayout receivePanel=new LinearLayout(this);receivePanel.setOrientation(LinearLayout.VERTICAL);receivePanel.setGravity(Gravity.CENTER_HORIZONTAL);receivePanel.setPadding(dp(16),dp(8),dp(16),dp(8));
        receivePanel.addView(label("On your phone, open AvoCARDo and select Scan pairing QR.",14,WHITE));
        try{
            String payload=LanTransfer.qrPayload(session.endpoint(),session.keyText,DeviceDirectory.own(prefs));
            com.google.zxing.common.BitMatrix matrix=new com.google.zxing.qrcode.QRCodeWriter().encode(payload,com.google.zxing.BarcodeFormat.QR_CODE,512,512);
            int[] pixels=new int[512*512];for(int y=0;y<512;y++)for(int x=0;x<512;x++)pixels[y*512+x]=matrix.get(x,y)?Color.BLACK:Color.WHITE;
            android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(pixels,512,512,android.graphics.Bitmap.Config.ARGB_8888);
            ImageView qr=new ImageView(this);qr.setImageBitmap(bitmap);qr.setScaleType(ImageView.ScaleType.FIT_CENTER);qr.setContentDescription("Scan AvoCARDo pairing QR with the sending device");
            int side=Math.max(dp(120),Math.min(dp(tvLayout?250:230),getResources().getDisplayMetrics().widthPixels-dp(100)));receivePanel.addView(qr,new LinearLayout.LayoutParams(side,side));
        }catch(Exception e){receivePanel.addView(label("QR unavailable. Use the manual pairing details below.",13,MUTED));}
        receivePanel.addView(label("Expires in 2 minutes. Settings require your approval.",13,MUTED));
        LinearLayout manual=settingsSection(receivePanel,"Manual pairing details");
        manual.addView(label("Address: "+session.endpoint()+"\nPairing key: "+session.keyText,14,WHITE));
        ScrollView receiveScroll=VisibleScrollbars.create(this);receiveScroll.addView(receivePanel);
        lanDialog=tvLayout?new TvActionDialog(this,"Receive settings",null,receiveScroll,"Cancel",null,false):
            new android.app.AlertDialog.Builder(this).setTitle("Receive settings")
                .setView(receiveScroll).setNegativeButton("Cancel",(d,w)->stopLan()).create();
        ScreenshotPolicy.apply(this,lanDialog.getWindow(),true);
        lanDialog.setOnCancelListener(d->stopLan());lanDialog.show();
        pairingExpiry=()->{if(lanGeneration==generation&&lanReceiver==session){stopLan();lanMessage("Pairing expired","Start Receive again to generate a new key.");}};handler.postDelayed(pairingExpiry,LanTransfer.LIFETIME_MS);
        lanWorker.execute(()->{
            JSONObject received=null;String failure="";
            try{received=session.receive();}catch(Exception e){failure=LanTransfer.safeFailure(e);}
            final JSONObject data=received;final String error=failure;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing()||lanGeneration!=generation||lanReceiver!=session)return;
                stopLan();
                if(data==null){lanMessage("Transfer not received",error);return;}
                showSelectiveRestore(data);
            });
        });
    }
    private void scanLanQr(){
        if(backupBusy||lanBusy())return;
        if(!getPackageManager().hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY)){lanMessage("Camera unavailable","Use Send settings manually on this device.");return;}
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{android.Manifest.permission.CAMERA},QR_CAMERA_PERMISSION);return;
        }
        try{
            com.journeyapps.barcodescanner.ScanOptions options=new com.journeyapps.barcodescanner.ScanOptions();
            options.setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE);
            options.setPrompt("Scan the AvoCARDo pairing QR shown on your other device");
            options.setBeepEnabled(false);options.setBarcodeImageEnabled(false);options.setOrientationLocked(false);
            options.setCaptureActivity(PairingScanActivity.class);
            startActivityForResult(options.createScanIntent(this),SCAN_PAIRING);
        }catch(RuntimeException|LinkageError e){lanMessage("Scanner unavailable","Unable to start scanner ("+e.getClass().getSimpleName()+"). Use Send settings manually instead.");}
    }
    private void refreshNetworkRuleInfo(){
        if(networkRuleInfo!=null)networkRuleInfo.setText(
            (prefs.getBoolean(MqttNetworkPolicy.RESTRICT,false)?"Saved restriction: on. ":"Saved restriction: off. ")+
            MqttNetworkAccess.permissionDescription(this));
    }
    private void chooseCurrentHomeWifi(){
        if(checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            new android.app.AlertDialog.Builder(this).setTitle("Recognise your home Wi-Fi")
                .setMessage("Android requires precise location permission to read the connected Wi-Fi name. AvoCARDo does not request GPS coordinates, scan networks or send the name to your broker. You can enter it manually instead, or use VPN-only mode.")
                .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->requestPermissions(new String[]{
                    android.Manifest.permission.ACCESS_COARSE_LOCATION,android.Manifest.permission.ACCESS_FINE_LOCATION},NETWORK_WIFI_PERMISSION)).show();
            return;
        }
        if(!MqttNetworkAccess.foregroundPermission(this)){
            new android.app.AlertDialog.Builder(this).setTitle("Wi-Fi name unavailable")
                .setMessage("Turn on Android Location to read your connected Wi-Fi name, or enter it manually. Automatic Wi-Fi recognition also needs Location enabled.")
                .setNegativeButton("Cancel",null).setPositiveButton("Location settings",(d,w)->startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))).show();
            return;
        }
        String wifi=MqttNetworkAccess.currentWifi(this);
        if(wifi==null){lanMessage("Wi-Fi name unavailable","Connect directly to your home Wi-Fi without an active VPN, then try again, or enter the exact name manually.");return;}
        if(homeWifiField!=null)homeWifiField.setText(wifi);
        refreshNetworkRuleInfo();
    }
    private void allowBackgroundWifiRecognition(){
        if(Build.VERSION.SDK_INT<29){chooseCurrentHomeWifi();return;}
        if(checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            chooseCurrentHomeWifi();return;
        }
        if(MqttNetworkAccess.backgroundPermission(this)){refreshNetworkRuleInfo();return;}
        if(!MqttNetworkAccess.foregroundPermission(this)){chooseCurrentHomeWifi();return;}
        new android.app.AlertDialog.Builder(this).setTitle("Recognise home Wi-Fi in the background")
            .setMessage("If you want MQTT to reconnect to home Wi-Fi while the screen is off, Android requires location access set to Allow all the time. This is optional. AvoCARDo only reads the connected Wi-Fi name; it does not request GPS coordinates or scan networks. VPN detection does not require location permission.")
            .setNegativeButton("Cancel",null).setPositiveButton("Continue",(d,w)->{
                if(Build.VERSION.SDK_INT==29)requestPermissions(new String[]{android.Manifest.permission.ACCESS_BACKGROUND_LOCATION},NETWORK_BACKGROUND_PERMISSION);
                else startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())));
            }).show();
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(request==NETWORK_WIFI_PERMISSION||request==NETWORK_BACKGROUND_PERMISSION){
            if(request==NETWORK_WIFI_PERMISSION&&checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED)chooseCurrentHomeWifi();
            refreshNetworkRuleInfo();
            if(prefs.getBoolean(MqttNetworkPolicy.RESTRICT,false))MqttBridge.networkRuleChanged();
        }
        if(request==UPDATE_ALERT_PERMISSION){refreshUpdateAlerts();if(UpdateAlerts.canPost(this)&&!updateDisabledInProcess)checkGitHubUpdate(true);}
        if(request==QR_CAMERA_PERMISSION){
            if(results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)scanLanQr();
            else lanMessage("Camera permission denied","Allow camera access in Android settings, or use Send settings manually.");
        }
    }
    private boolean deviceImportBusy;
    private void findKnownDevices(Runnable after){
        if(deviceImportBusy)return;
        MqttNetworkPolicy.Decision decision=MqttNetworkAccess.manual(this,prefs);
        if(!decision.allowed){lanMessage("MQTT paused",decision.label+". Change Network restrictions or connect to an approved network.");return;}
        final String broker,user,password;
        try{
            synchronized(prefs){
                broker=prefs.getString("broker","").trim();
                user=prefs.getString("username","");
                password=prefs.getString("password","");
            }
        }catch(Exception failure){lanMessage("Saved MQTT settings unavailable","Check secure settings and try again.");return;}
        if(!ConnectionChecks.validBroker(broker)){lanMessage("Connect MQTT first","Save your household MQTT broker details before looking for devices.");return;}
        Runnable search=()->{
            if(deviceImportBusy||isFinishing()||isDestroyed())return;
            deviceImportBusy=true;
            Toast.makeText(this,"Finding registered AvoCARDo devices…",Toast.LENGTH_SHORT).show();
            connectionWorker.execute(()->{
                java.util.List<DeviceDirectory.Entry> matches=null;
                try{matches=DeviceDiscovery.find(this,broker,user,password);}catch(Exception ignored){}
                final java.util.List<DeviceDirectory.Entry> found=matches;
                runOnUiThread(()->{
                    deviceImportBusy=false;
                    if(isFinishing()||isDestroyed())return;
                    if(found==null){lanMessage("Could not find devices","Check your MQTT connection and whether your broker account can read Home Assistant discovery topics.");return;}
                    if(!broker.equals(prefs.getString("broker","").trim())||!user.equals(prefs.getString("username",""))){
                        lanMessage("MQTT settings changed","Search again using your current broker.");return;
                    }
                    final String own=MqttBridge.deviceId(prefs);
                    java.util.List<DeviceDirectory.Entry> candidates=new java.util.ArrayList<>();
                    for(DeviceDirectory.Entry e:found)if(!own.equals(e.id))candidates.add(e);
                    if(candidates.isEmpty()){lanMessage("No other devices found","The broker did not return retained AvoCARDo discovery records for other devices. Add a saved identity manually or try from a connected installation.");return;}
                    String[] rows=new String[candidates.size()];boolean[] checked=new boolean[candidates.size()];
                    for(int i=0;i<rows.length;i++){rows[i]=candidates.get(i).toString();checked[i]=true;}
                    new android.app.AlertDialog.Builder(this).setTitle("Import registered devices")
                        .setMultiChoiceItems(rows,checked,(d,w,on)->checked[w]=on)
                        .setNegativeButton("Cancel",null).setPositiveButton("Save selected",(d,w)->{
                            try{
                                java.util.Map<String,DeviceDirectory.Entry> incoming=new java.util.LinkedHashMap<>();
                                for(int i=0;i<checked.length;i++)if(checked[i])incoming.put(candidates.get(i).id,candidates.get(i));
                                if(incoming.isEmpty())return;
                                synchronized(prefs){
                                    if(!broker.equals(prefs.getString("broker","").trim())||!user.equals(prefs.getString("username","")))throw new IllegalStateException();
                                    String merged=DeviceDirectory.merge(prefs,DeviceDirectory.encode(incoming));
                                    if(!prefs.edit().putString(DeviceDirectory.KEY,merged).commit())throw new IllegalStateException();
                                }
                                Toast.makeText(this,"Saved "+incoming.size()+" selected device identities",Toast.LENGTH_LONG).show();
                                after.run();
                            }catch(Exception failure){lanMessage("Devices not saved","Check secure settings and saved list capacity, then try again.");}
                        }).show();
                });
            });
        };
        if(MqttTransportPolicy.isPlain(broker)){
            new android.app.AlertDialog.Builder(this).setTitle("Find devices over MQTT?")
                .setMessage(MqttTransportPolicy.WARNING).setNegativeButton("Cancel",null)
                .setPositiveButton("Trust this network and find", (d,w)->search.run()).show();
        }else search.run();
    }
    private java.util.List<DeviceDirectory.Entry> recipientOptions(LinearLayout fields,DeviceDirectory.Entry scanned){
        java.util.List<DeviceDirectory.Entry> choices=new java.util.ArrayList<>();
        fields.addView(label("Send to",14,WHITE));
        Spinner spinner=new Spinner(this);spinner.setMinimumHeight(dp(48));
        spinner.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
        Runnable refresh=()->{
            DeviceDirectory.Entry selected=spinner.getSelectedItemPosition()>=0&&spinner.getSelectedItemPosition()<choices.size()?choices.get(spinner.getSelectedItemPosition()):null;
            choices.clear();choices.add(null);
            try{choices.addAll(DeviceDirectory.recipients(prefs));}catch(Exception ignored){}
            if(scanned!=null&&!scanned.id.equals(MqttBridge.deviceId(prefs))&&choices.stream().noneMatch(e->e!=null&&e.id.equals(scanned.id)))choices.add(scanned);
            java.util.List<String> names=new java.util.ArrayList<>();names.add("New device / keep recipient ID");
            int selection=0;
            for(int i=1;i<choices.size();i++){names.add(choices.get(i).toString());if(selected!=null&&selected.id.equals(choices.get(i).id))selection=i;}
            ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,names){
                @Override public View getView(int position,View convert,android.view.ViewGroup parent){
                    View view=super.getView(position,convert,parent);
                    if(view instanceof TextView){TextView text=(TextView)view;text.setTextColor(WHITE);text.setMinHeight(dp(48));text.setGravity(Gravity.CENTER_VERTICAL);text.setSingleLine(false);text.setMaxLines(3);}
                    return view;
                }
                @Override public View getDropDownView(int position,View convert,android.view.ViewGroup parent){
                    View view=super.getDropDownView(position,convert,parent);
                    view.setBackgroundColor(Appearance.surface(MainActivity.this));
                    if(view instanceof TextView){TextView text=(TextView)view;text.setTextColor(WHITE);text.setMinHeight(dp(48));text.setSingleLine(false);text.setMaxLines(3);}
                    return view;
                }
            };
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spinner.setAdapter(adapter);spinner.setSelection(selection);
        };
        actionButton(fields,"Find registered devices",SoftUi.Kind.SOFT,()->findKnownDevices(refresh));
        fields.addView(spinner);refresh.run();return choices;
    }
    private void showSavedDevices(){
        java.util.List<DeviceDirectory.Entry> entries;
        try{entries=DeviceDirectory.recipients(prefs);}catch(Exception e){lanMessage("Saved devices unavailable","Check secure settings.");return;}
        java.util.List<String> rows=new java.util.ArrayList<>();
        for(DeviceDirectory.Entry e:entries)rows.add(e.toString());
        rows.add("Find registered devices");
        rows.add("Add saved device");
        new android.app.AlertDialog.Builder(this).setTitle("Saved devices").setItems(rows.toArray(new String[0]),(d,index)->{
            if(index==entries.size()){findKnownDevices(this::showSavedDevices);return;}
            if(index==entries.size()+1){editSavedDevice(null);return;}
            DeviceDirectory.Entry entry=entries.get(index);
            new android.app.AlertDialog.Builder(this).setTitle(entry.name).setItems(new String[]{"Edit name / ID","Recover this identity","Remove from saved devices"},(dd,w)->{
                if(w==0)editSavedDevice(entry);
                else if(w==1)new android.app.AlertDialog.Builder(this).setTitle("Recover "+entry.name+"?").setMessage("Only use this identity on its intended replacement device. Retire the old installation first. MQTT and offline recording must be off.").setNegativeButton("Cancel",null).setPositiveButton("Recover",(a,b)->{
                    synchronized(prefs){if(!DeviceDirectory.canChangeIdentity(this,prefs)||!prefs.edit().putString("device_id",entry.id).putString("device_name",entry.name).putBoolean("mqtt_enabled",false).commit()){lanMessage("Recovery blocked","Turn off MQTT and offline recording; resolve any queued or enrolled history.");return;}}
                    recreate();
                }).show();
                else new android.app.AlertDialog.Builder(this).setTitle("Remove saved device?").setMessage("Only removes this local address book entry.").setNegativeButton("Cancel",null).setPositiveButton("Remove",(a,b)->{if(!DeviceDirectory.forget(prefs,entry.id))credentialSaveFailed();else showSavedDevices();}).show();
            }).setNegativeButton("Cancel",null).show();
        }).setNegativeButton("Close",null).show();
    }
    private void editSavedDevice(DeviceDirectory.Entry existing){
        LinearLayout fields=new LinearLayout(this);fields.setOrientation(LinearLayout.VERTICAL);fields.setPadding(dp(20),dp(8),dp(20),dp(8));
        EditText name=new EditText(this);protectPrivateField(name);name.setHint("Device name");fields.addView(name);
        EditText id=new EditText(this);protectPrivateField(id);id.setSingleLine(true);id.setHint("MQTT device ID");fields.addView(id);
        if(existing!=null){name.setText(existing.name);id.setText(existing.id);}
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle("Save device").setView(fields).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
        dialog.setOnShowListener(d->dialog.getButton(-1).setOnClickListener(v->{
            try{DeviceDirectory.Entry entry=new DeviceDirectory.Entry(id.getText().toString().trim(),name.getText().toString());
                if(entry.id.equals(MqttBridge.deviceId(prefs))||!DeviceDirectory.remember(prefs,entry))throw new IllegalArgumentException();
                if(existing!=null&&!existing.id.equals(entry.id))DeviceDirectory.forget(prefs,existing.id);
                dialog.dismiss();showSavedDevices();
            }catch(Exception e){id.setError("Enter a valid different device ID and name");}
        }));dialog.show();
    }
    private void showLanSender(){showLanSender("","",null);}
    private void showLanSender(String scannedEndpoint,String scannedKey,DeviceDirectory.Entry scannedDevice){
        if(backupBusy||lanBusy())return;
        LinearLayout fields=new LinearLayout(this);fields.setOrientation(LinearLayout.VERTICAL);fields.setPadding(dp(20),dp(8),dp(20),dp(8));
        EditText endpoint=new EditText(this);endpoint.setSingleLine(true);protectPrivateField(endpoint);endpoint.setHint("192.168.x.x:port");endpoint.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);endpoint.setText(scannedEndpoint);fields.addView(endpoint);
        EditText key=new EditText(this);key.setSingleLine(true);protectPrivateField(key);key.setHint("22-character pairing key");key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);key.setText(scannedKey);fields.addView(key);
        java.util.List<DeviceDirectory.Entry> targets=recipientOptions(fields,scannedDevice);
        Spinner recipient=(Spinner)fields.getChildAt(fields.getChildCount()-1);
        CheckBox[] checks=new CheckBox[SettingsBackup.LABELS.length];
        for(int k=0;k<checks.length;k++){if((SettingsBackup.IDENTITY&(1<<k))!=0)continue;CheckBox cb=new CheckBox(this);cb.setText(SettingsBackup.LABELS[k]);cb.setChecked((SettingsBackup.DEFAULT_SELECTION&(1<<k))!=0);if((1<<k)==SettingsBackup.DIRECTORY){cb.setChecked(true);cb.setEnabled(false);}if((SettingsBackup.EPG&(1<<k))!=0&&!TivimateRefresh.configured(this)){cb.setEnabled(false);cb.setChecked(false);}fields.addView(cb);checks[k]=cb;}
        fields.addView(label("Choose the intended device. Keep recipient identity for a new device, or select a saved identity to recover it. The receiver must approve any identity change.",13,MUTED));
        ScrollView scroll=VisibleScrollbars.create(this);scroll.addView(fields);
        android.app.Dialog dialog=tvLayout?new TvActionDialog(this,"Send settings",null,scroll,"Cancel","Send selected",true):
            new android.app.AlertDialog.Builder(this).setTitle("Send settings").setView(scroll).setNegativeButton("Cancel",null).setPositiveButton("Send selected",null).create();
        dialog.setOnShowListener(d->{
            dialogButton(dialog,android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            java.net.InetSocketAddress target;
            try{target=LanTransfer.endpoint(endpoint.getText().toString().trim());}catch(Exception e){endpoint.setError("Enter the receiver's private IPv4 address and port");return;}
            String code=key.getText().toString().trim();if(!code.matches("[A-Za-z0-9_-]{22}")){key.setError("Enter the exact 22-character key");return;}
            int mask=0;for(int k=0;k<checks.length;k++)if(checks[k]!=null&&checks[k].isChecked())mask|=1<<k;
            if(mask==0){Toast.makeText(this,"Select at least one category",Toast.LENGTH_SHORT).show();return;}
            final int selected=(mask&SettingsBackup.TRANSFER)|SettingsBackup.DIRECTORY;
            DeviceDirectory.Entry chosen=targets.get(recipient.getSelectedItemPosition());
            key.getText().clear();dialog.dismiss();startLanSender(target,code,selected,chosen,scannedDevice);
            });
            enableDialogPositive(dialog,true);
        });
        dialog.setOnDismissListener(d->key.getText().clear());ScreenshotPolicy.apply(this,dialog.getWindow(),true);dialog.show();
    }
    private void startLanSender(java.net.InetSocketAddress target,String code,int mask,DeviceDirectory.Entry recipient,DeviceDirectory.Entry scannedDevice){
        if(backupBusy||lanBusy())return;
        lanSender=new LanTransfer.Sender();final LanTransfer.Sender sender=lanSender;final long generation=++lanGeneration;
        lanDialog=new android.app.AlertDialog.Builder(this).setTitle("Sending encrypted settings").setMessage("Keep both apps open. Waiting for an authenticated receipt…").setNegativeButton("Cancel",(d,w)->stopLan()).create();
        lanDialog.setOnCancelListener(d->stopLan());lanDialog.show();
        pairingExpiry=()->{if(lanGeneration==generation&&lanSender==sender){stopLan();lanMessage("Transfer timed out","Start a new pairing session.");}};handler.postDelayed(pairingExpiry,30000);
        lanWorker.execute(()->{
            boolean success=false;String failure="";
            try{sender.send(target,code,DeviceDirectory.target(SettingsBackup.snapshot(this,prefs,mask),recipient,prefs));success=true;
                if(recipient!=null)DeviceDirectory.remember(prefs,recipient);
                else if(scannedDevice!=null)DeviceDirectory.remember(prefs,scannedDevice);
            }catch(Exception e){failure=LanTransfer.safeFailure(e);}
            final boolean ok=success;final String error=failure;
            runOnUiThread(()->{
                if(isDestroyed()||isFinishing()||lanGeneration!=generation||lanSender!=sender)return;
                stopLan();
                lanMessage(ok?"Settings received":"Transfer failed",ok?"The destination authenticated and validated the settings. Approve the categories on that device to apply them.":error);
            });
        });
    }
    private void chooseBackup(int request){
        if(backupBusy||lanBusy()){Toast.makeText(this,"A backup or restore is already running.",Toast.LENGTH_SHORT).show();return;}
        boolean export=request==EXPORT_SETTINGS||request==TRANSFER_SETTINGS;
        if(export){showBackupForm(request,null);return;}
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try{startActivityForResult(i,request);}catch(Exception e){Toast.makeText(this,"Your device couldn’t open the file picker. Try again.",Toast.LENGTH_LONG).show();}
    }
    // The password and selected settings are authenticated before any document is created.
    private void prepareBackupExport(int request,int mask,char[] secret,DeviceDirectory.Entry recipient){
        backupBusy=true;
        Toast.makeText(this,"Preparing encrypted backup…",Toast.LENGTH_SHORT).show();
        backupWorker.execute(()->{
            PendingBackup ready=null;
            byte[] bytes=null;
            try{
                JSONObject saved=SettingsBackup.snapshot(this,prefs,mask);
                if(request==TRANSFER_SETTINGS)saved=DeviceDirectory.target(saved,recipient,prefs);
                SettingsBackup.validate(saved);
                bytes=SettingsBackup.encrypt(saved,secret);
                JSONObject checked=SettingsBackup.decrypt(new java.io.ByteArrayInputStream(bytes),secret);
                if(!SettingsBackup.sameSettings(saved,checked))throw new java.io.IOException("Preflight mismatch");
                ready=new PendingBackup(request,bytes);
            }catch(Exception ignored){}finally{
                java.util.Arrays.fill(secret,'\0');if(bytes!=null)java.util.Arrays.fill(bytes,(byte)0);
            }
            final PendingBackup prepared=ready;
            runOnUiThread(()->{
                if(isFinishing()||isDestroyed()){if(prepared!=null)prepared.close();return;}
                if(prepared==null){backupBusy=false;lanMessage("Backup not prepared","No file was created. Check the selected settings and try again.");return;}
                pendingBackup=prepared;
                Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream");
                i.putExtra(Intent.EXTRA_TITLE,(request==TRANSFER_SETTINGS?"AvoCARDo-Transfer-":"AvoCARDo-")+new java.text.SimpleDateFormat("yyyy-MM-dd-HHmmss",java.util.Locale.ROOT).format(new java.util.Date())+".mbbackup");
                try{startActivityForResult(i,request);}catch(Exception e){pendingBackup=null;prepared.close();backupBusy=false;lanMessage("Your device couldn’t open the file picker. Try again.","No backup was saved.");}
            });
        });
    }
    private void finishBackupExport(int request,int result,Intent data){
        PendingBackup prepared=pendingBackup;pendingBackup=null;
        if(prepared==null||!prepared.matches(request)){
            if(prepared!=null)prepared.close();backupBusy=false;
            if(result==RESULT_OK)lanMessage("Backup interrupted","No verified backup was saved. A file picker may have created an empty document. Create a new backup and remove only the failed file you recognise.");
            return;
        }
        if(result!=RESULT_OK||data==null||data.getData()==null){prepared.close();backupBusy=false;return;}
        final android.net.Uri uri=data.getData();
        backupWorker.execute(()->{
            boolean ok=false;
            try{
                try(java.io.OutputStream out=getContentResolver().openOutputStream(uri,"wt")){prepared.write(out);}
                try(java.io.InputStream in=getContentResolver().openInputStream(uri)){prepared.verify(in);}
                ok=true;
            }catch(Exception ignored){}finally{prepared.close();}
            final boolean success=ok;
            runOnUiThread(()->{
                backupBusy=false;if(isFinishing()||isDestroyed())return;
                lanMessage(success?"Backup verified":"Backup not verified",success?"Backup saved and verified. The encrypted contents were authenticated before saving and the actual saved file was reopened and matched byte for byte. Keep your password separately.":"The selected file may be incomplete. Do not rely on it. Remove only the failed file you recognise and retry using local Downloads.");
            });
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==HISTORY_DASHBOARD){
            if(result==HistoryDashboardActivity.RESULT_HISTORY_SETTINGS){showNativePage("History settings");if(tvLayout)restoreTvPageFocus(true);}
            else if(tvLayout)restoreTvPageFocus(false);
            return;
        }
        if(request==SETUP_GUIDE){if(result==RESULT_OK)recreate();return;}
        if(request==SCAN_PAIRING){
            if(result==RESULT_OK&&data!=null){try{String[] parsed=LanTransfer.parseQr(data.getStringExtra("SCAN_RESULT"));showLanSender(parsed[0],parsed[1],parsed.length==4?new DeviceDirectory.Entry(parsed[2],parsed[3]):null);}catch(Exception e){lanMessage("Invalid pairing QR","Scan a fresh AvoCARDo Receive settings QR, or enter the details manually.");}}
            else if(data!=null&&data.hasExtra("MB_SCAN_ERROR"))lanMessage("Scanner could not start","Scanner error: "+data.getStringExtra("MB_SCAN_ERROR")+". Use Send settings manually, or report this error.");
            return;
        }
        if(request==IMPORT_GUIDE){if(result==RESULT_OK&&data!=null&&data.getData()!=null){Toast.makeText(this,"Reading selected guide…",Toast.LENGTH_SHORT).show();TivimateGuide.importFile(this,data.getData(),Integer.parseInt(prefs.getString("tivimate_import_slot_text","1").matches("[1-4]")?prefs.getString("tivimate_import_slot_text","1"):"1"),prefs.getString("tivimate_import_region",""),msg->runOnUiThread(()->{if(!isDestroyed())new android.app.AlertDialog.Builder(this).setTitle("Local TV guide").setMessage(msg).setPositiveButton("OK",null).show();}));}return;}
        if(request==EXPORT_SETTINGS||request==TRANSFER_SETTINGS){finishBackupExport(request,result,data);return;}
        if(result!=RESULT_OK||data==null||data.getData()==null||(request!=IMPORT_SETTINGS&&request!=VERIFY_SETTINGS))return;
        showBackupForm(request,data.getData());
    }
    private void showBackupForm(int request,final android.net.Uri uri){
        final boolean transfer=request==TRANSFER_SETTINGS, export=request==EXPORT_SETTINGS||transfer, verify=request==VERIFY_SETTINGS;
        LinearLayout fields=new LinearLayout(this);fields.setOrientation(LinearLayout.VERTICAL);fields.setPadding(dp(20),dp(4),dp(20),dp(4));
        EditText password=new EditText(this);password.setSingleLine(true);protectPrivateField(password);password.setHint("Backup password");password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);fields.addView(password);
        EditText confirm=new EditText(this);confirm.setSingleLine(true);protectPrivateField(confirm);confirm.setHint("Confirm backup password");confirm.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);if(export)fields.addView(confirm);
        CheckBox reveal=new CheckBox(this);reveal.setText(R.string.main_show_password);fields.addView(reveal);
        reveal.setOnCheckedChangeListener((v,show)->{
            for(EditText field:new EditText[]{password,confirm}){
                int cursor=Math.max(0,field.getSelectionEnd());
                field.setTransformationMethod(show?null:android.text.method.PasswordTransformationMethod.getInstance());
                field.setSelection(Math.min(cursor,field.length()));
            }
        });
        final java.util.List<DeviceDirectory.Entry> targets=transfer?recipientOptions(fields,null):null;
        final Spinner recipient=transfer?(Spinner)fields.getChildAt(fields.getChildCount()-1):null;
        final CheckBox[] categories=new CheckBox[SettingsBackup.LABELS.length];
        if(export){
            for(int k=0;k<categories.length;k++){
                CheckBox cb=new CheckBox(this);cb.setText(SettingsBackup.LABELS[k]);cb.setChecked((SettingsBackup.DEFAULT_SELECTION&(1<<k))!=0);if(transfer&&(1<<k)==SettingsBackup.DIRECTORY){cb.setChecked(true);cb.setEnabled(false);}if((SettingsBackup.EPG&(1<<k))!=0&&!TivimateRefresh.configured(this)){cb.setEnabled(false);cb.setChecked(false);}if(transfer&&(SettingsBackup.IDENTITY&(1<<k))!=0){cb.setEnabled(false);cb.setText("Device identity comes from the Send to selector");}categories[k]=cb;fields.addView(cb);
            }
        }
        TextView feedback=new TextView(this);feedback.setPadding(0,dp(8),0,dp(8));fields.addView(feedback);
        ScrollView backupScroll=VisibleScrollbars.create(this);backupScroll.addView(fields);
        String backupTitle=export?"Encrypt and verify backup":verify?"Verify settings backup":"Unlock settings backup";
        String backupMessage=export?"Choose a unique password of at least 12 characters. Enter it twice. The encrypted backup is prepared first. Then choose a file location. The saved file will be reopened and compared with the authenticated encrypted contents. Only settings already saved in the app are included.":verify?"Check that this backup decrypts and contains valid settings. No current settings will change.":"Unlock the backup to choose which categories to restore. Confirm the intended device identity if restoring it. MQTT stays off until you review and enable it.";
        String backupAction=export?"Choose file and save":verify?"Verify":"Choose settings";
        android.app.Dialog dialog=new TvActionDialog(this,backupTitle,backupMessage,backupScroll,"Cancel",backupAction,true);
        Runnable validate=()->{
            boolean enough=BackupPassphrase.valid(password.getText());
            boolean match=!export||BackupPassphrase.matches(password.getText(),confirm.getText());
            boolean ok=enough&&match;
            feedback.setText(!enough?"Enter 12–1024 characters":!match?"Passwords do not match":export?"Passwords match":"Ready to unlock");
            feedback.setTextColor(ok?GREEN:Appearance.warning(this));
            enableDialogPositive(dialog,ok&&!backupBusy);
        };
        android.text.TextWatcher watcher=new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int count,int after){}
            public void onTextChanged(CharSequence s,int st,int before,int count){validate.run();}
            public void afterTextChanged(android.text.Editable e){}
        };
        password.addTextChangedListener(watcher);confirm.addTextChangedListener(watcher);
        dialog.setOnShowListener(d->{
            validate.run();
            dialogButton(dialog,android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                if(!BackupPassphrase.valid(password.getText())||(export&&!BackupPassphrase.matches(password.getText(),confirm.getText()))||backupBusy)return;
                int mask=0;
                if(export){for(int k=0;k<categories.length;k++)if(categories[k].isChecked())mask|=1<<k;if(mask==0){Toast.makeText(this,"Select at least one category",Toast.LENGTH_SHORT).show();return;}}
                final int exportMask=transfer?(mask&SettingsBackup.TRANSFER)|SettingsBackup.DIRECTORY:mask;
                final DeviceDirectory.Entry targetDevice=transfer?targets.get(recipient.getSelectedItemPosition()):null;
                char[] secret=BackupPassphrase.copy(password.getText());password.getText().clear();confirm.getText().clear();dialog.dismiss();
                if(export){prepareBackupExport(request,exportMask,secret,targetDevice);return;}
                backupBusy=true;
                Toast.makeText(this,verify?"Checking backup…":"Unlocking your backup…",Toast.LENGTH_SHORT).show();
                backupWorker.execute(()->{
                    boolean ok=false;
                    String message;
                    JSONObject decoded=null;
                    try{
                        JSONObject restored=readBackup(uri,secret);SettingsBackup.validate(restored);
                        if(verify)message="Backup verified. The password is correct and the settings file is valid. Your current settings have not changed.";
                        else{decoded=restored;message="Choose the categories to restore.";}
                        ok=true;
                    }catch(Exception e){
                        if(e instanceof SettingsBackup.EmptyBackupException)message="This backup file is empty. Create a new backup and wait for Backup verified.";
                        else if(e instanceof javax.crypto.AEADBadTagException||e instanceof javax.crypto.BadPaddingException)message="Couldn’t unlock the backup. The password may be wrong or the file may be damaged. Check capitals and spaces, then try again.";
                        else if(e instanceof SettingsBackup.InvalidBackupException||e instanceof org.json.JSONException||e instanceof IllegalArgumentException)message="This backup or its settings aren’t supported. Choose a valid AvoCARDo .mbbackup file.";
                        else if(e instanceof java.io.IOException||e instanceof SecurityException)message="Cannot access or save the selected file. Try local Downloads and check storage access.";
                        else message="Couldn’t complete the backup check. It has not been verified.";
                    }finally{java.util.Arrays.fill(secret,'\0');}
                    final boolean success=ok;final String detail=message;final JSONObject importData=decoded;
                    runOnUiThread(()->{
                        backupBusy=false;if(isFinishing()||isDestroyed())return;
                        if(success&&!export&&!verify){
                            showSelectiveRestore(importData);
                        }else new android.app.AlertDialog.Builder(this).setTitle(success?"Backup verified":"Backup not verified").setMessage(detail).setPositiveButton("OK",null).show();
                    });
                });
            });
        });
        dialog.setOnDismissListener(d->{password.getText().clear();confirm.getText().clear();});
        ScreenshotPolicy.apply(this,dialog.getWindow(),true);
        dialog.show();
    }
    private void showSelectiveRestore(JSONObject data){
        final int available=SettingsBackup.available(data);
        java.util.ArrayList<String> labels=new java.util.ArrayList<>();
        java.util.ArrayList<Integer> bits=new java.util.ArrayList<>();
        for(int k=0;k<SettingsBackup.LABELS.length;k++)if((available&(1<<k))!=0){labels.add((1<<k)==SettingsBackup.IDENTITY?"Device identity: "+data.optString("device_name")+" ("+data.optString("device_id")+")":SettingsBackup.LABELS[k]);bits.add(1<<k);}
        boolean[] selected=new boolean[bits.size()];
        for(int k=0;k<selected.length;k++)selected[k]=(bits.get(k)&SettingsBackup.IDENTITY)==0;
        backupBusy=true;
        final android.app.Dialog choose;
        if(tvLayout){
            LinearLayout fields=new LinearLayout(this);fields.setOrientation(LinearLayout.VERTICAL);
            for(int i=0;i<labels.size();i++){
                final int index=i;CheckBox cb=new CheckBox(this);cb.setText(labels.get(i));cb.setChecked(selected[i]);
                cb.setOnCheckedChangeListener((button,checked)->selected[index]=checked);fields.addView(cb);
            }
            ScrollView scroll=VisibleScrollbars.create(this);scroll.addView(fields);
            choose=new TvActionDialog(this,"Choose settings to restore","Review the selected categories. Cancel leaves all current settings unchanged.",scroll,"Cancel","Restore selected",false);
        }else choose=new android.app.AlertDialog.Builder(this).setTitle("Choose settings to restore")
            .setMultiChoiceItems(labels.toArray(new String[0]),selected,(dialog,which,checked)->selected[which]=checked)
            .setNegativeButton("Cancel",(dialog,which)->backupBusy=false)
            .setPositiveButton("Restore selected",null).create();
        choose.setOnCancelListener(dialog->backupBusy=false);
        choose.setOnShowListener(dialog->{
            dialogButton(choose,android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            int mask=0;for(int k=0;k<selected.length;k++)if(selected[k])mask|=bits.get(k);
            if(mask==0){Toast.makeText(this,"Select at least one category",Toast.LENGTH_SHORT).show();return;}
            final int chosen=mask;choose.dismiss();
            if((chosen&SettingsBackup.IDENTITY)!=0){
                new android.app.AlertDialog.Builder(this).setTitle("Restore device identity?")
                    .setMessage("Restore this saved MQTT identity only on its intended device or replacement. The previous installation must no longer use it. Turn MQTT and offline recording off first.")
                    .setNegativeButton("Cancel",(d,w)->backupBusy=false)
                    .setPositiveButton("Restore identity",(d,w)->applySelectedBackup(data,chosen))
                    .setOnCancelListener(d->backupBusy=false).show();
            }else applySelectedBackup(data,chosen);
            });
            enableDialogPositive(choose,true);
        });
        choose.show();
    }
    private void applySelectedBackup(JSONObject data,int mask){
        backupBusy=true;
        backupWorker.execute(()->{
            boolean ordinaryDone=false,epgDone=false;
            String failure="";
            final int ordinary=mask&~SettingsBackup.EPG;
            final boolean restart=(ordinary&~SettingsBackup.DIRECTORY)!=0;
            try{
                synchronized(prefs){
                    SettingsBackup.validate(data);
                    if((mask&SettingsBackup.IDENTITY)!=0&&!data.optString("device_id").equals(MqttBridge.deviceId(prefs))&&!DeviceDirectory.canChangeIdentity(this,prefs))throw new IllegalStateException("Identity change blocked");
                    if(ordinary!=0){SettingsBackup.restore(prefs,data,ordinary);ordinaryDone=true;}
                }
                if((mask&SettingsBackup.EPG)!=0){TivimateRefresh.restoreSource(this,data);epgDone=true;}
            }catch(Exception e){failure=LanTransfer.safeFailure(e);}
            final boolean success=failure.isEmpty(),ordinaryApplied=ordinaryDone,epgApplied=epgDone;
            final String error=failure;
            final boolean needsSourceReview=epgApplied&&!data.optString("epg_source_url").toLowerCase(java.util.Locale.ROOT).startsWith("https://");
            runOnUiThread(()->{
                backupBusy=false;if(isFinishing()||isDestroyed())return;
                if(ordinaryApplied&&restart)MonitoringService.stop(this);
                String message=success?"Selected settings restored.":error+(ordinaryApplied?" Other selected settings were saved.":"")+(epgApplied?" EPG settings were saved.":"");
                if(ordinaryApplied&&restart)message+=" MQTT broadcasting is off; review the settings and start monitoring manually.";
                else if(success)message+=" Existing MQTT and monitoring settings are unchanged.";
                if(epgApplied)message+=needsSourceReview?" EPG connection saved; this source needs a supported protocol or local HTTP approval before downloading.":" EPG connection and refresh preferences are ready.";
                boolean changed=ordinaryApplied||epgApplied;
                new android.app.AlertDialog.Builder(this).setTitle(success?"Settings restored":changed?"Settings partially restored":"Restore failed")
                    .setMessage(message).setPositiveButton("OK",(d,w)->{if(changed)recreate();}).setOnCancelListener(d->{if(changed)recreate();}).show();
            });
        });
    }
    private JSONObject readBackup(android.net.Uri uri,char[] secret)throws Exception{
        try(java.io.InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new java.io.IOException("Cannot open backup");return SettingsBackup.decrypt(in,secret);}
    }
    @Override protected void onDestroy(){artworkGeneration++;artworkWorker.shutdownNow();videoDisplayWorker.shutdownNow();invalidateUpdateCheck();if(historyPage!=null)historyPage.close();uiResumed=false;syncTechnicalDiagnostics();handler.removeCallbacksAndMessages(null);if(pendingBackup!=null){pendingBackup.close();pendingBackup=null;}stopLan();lanWorker.shutdownNow();backupWorker.shutdown();connectionWorker.shutdownNow();apkWorker.shutdownNow();if(tmdbLogo!=null){android.view.ViewParent p=tmdbLogo.getParent();if(p instanceof android.view.ViewGroup)((android.view.ViewGroup)p).removeView(tmdbLogo);tmdbLogo.destroy();tmdbLogo=null;}super.onDestroy();}
    private static String get(JSONObject s,String key){return s.isNull(key)?"—":s.optString(key,"—");}
    private static String time(JSONObject s,String key){if(s.isNull(key)||!s.has(key))return "—";long sec=s.optLong(key)/1000;return String.format(java.util.Locale.ROOT,"%02d:%02d:%02d",sec/3600,(sec/60)%60,sec%60);}
    private Button logoRefreshButton;
    private ProgressBar logoProgress;
    private TextView logoProgressText;
    private void refreshLogoProgress(){
        if(logoRefreshButton==null)return;
        boolean active=ChannelLogos.refreshing();
        logoRefreshButton.setEnabled(!active);
        setTextIfChanged(logoRefreshButton,active?"Downloading worldwide logo catalogue…":"Download / update worldwide logo catalogue");
        logoProgress.setVisibility(active?View.VISIBLE:View.GONE);
        if(active){
            JSONObject j=ChannelLogos.progress();
            int records=j.optInt("records");long total=j.optLong("stage_total",-1);
            boolean known=records>0||total>0;
            logoProgress.setIndeterminate(!known);
            if(known)logoProgress.setProgress((int)Math.min(1000,records>0?1000L*j.optInt("processed")/records:1000L*j.optLong("stage_bytes")/total));
        }
        setTextIfChanged(logoProgressText,ChannelLogos.progressText(this));
    }
    private void refreshEpgProgress(){
        if(epgRefreshButton==null)return;
        boolean active=TivimateRefresh.refreshing();
        epgRefreshButton.setEnabled(!active);setTextIfChanged(epgRefreshButton,active?"Refreshing EPG…":"Refresh EPG now");
        epgProgress.setVisibility(active?View.VISIBLE:View.GONE);
        if(active){
            JSONObject j=TivimateRefresh.progress(this);
            long total=j.optLong("expected_bytes",-1),read=j.optLong("received_bytes");
            boolean determinate=total>0&&read<=total&&"Downloading and processing".equals(j.optString("phase"));
            epgProgress.setIndeterminate(!determinate);
            if(determinate)epgProgress.setProgress((int)Math.min(1000,1000L*read/total));
        }
        setTextIfChanged(epgProgressText,TivimateRefresh.progressText(this));
    }
    private static String mediaText(JSONObject s,String key){
        if(s.isNull(key))return "";String value=s.optString(key,"").trim();
        return "null".equalsIgnoreCase(value)?"":value;
    }
    private static String distinctMedia(String candidate,String a,String b){
        return candidate.equalsIgnoreCase(a)||candidate.equalsIgnoreCase(b)?"":candidate;
    }
    private static String joinMedia(String a,String b,String separator){return a.isEmpty()?b:b.isEmpty()?a:a+separator+b;}
    private static String shortTime(JSONObject s,String key){
        if(s.isNull(key))return "";long millis=s.optLong(key,-1);if(millis<0)return "";
        long seconds=millis/1000;
        return seconds>=3600?String.format(java.util.Locale.ROOT,"%d:%02d:%02d",seconds/3600,(seconds/60)%60,seconds%60):String.format(java.util.Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
    }
    static String nowPlayingCategory(String type){
        switch(type){
            case "film": return "Film"; case "episode": return "TV episode";
            case "video": return "Video"; case "live_tv": return "Live TV";
            case "music": return "Music"; case "podcast": return "Podcast";
            case "audiobook": return "Audiobook"; default: return "";
        }
    }
    private static String timingNote(String value){
        if(value.isEmpty())return "";
        String lower=value.toLowerCase(java.util.Locale.ROOT);
        if(lower.contains("estimat"))return "Timing estimated from last observation";
        if(lower.contains("last_observed")||lower.contains("stale"))return "Last observed timing";
        if(lower.contains("observed")||lower.contains("verified"))return "Observed timing";
        if(lower.contains("unavailable")||lower.contains("unknown")||lower.contains("expired"))return "Timing not verified";
        return "Timing: "+value.replace('_',' ');
    }
    private static void setTextIfChanged(TextView view,CharSequence value){if(!android.text.TextUtils.equals(view.getText(),value))view.setText(value);}
    private void refresh(){
        if(pageRoot==null)return;
        switch(currentPage){
            case "Welcome": updateDashboard();refreshPlayer(MediaListener.latest);break;
            case "Monitoring": refreshHealth();break;
            case "Media sources": refreshEpgProgress();refreshLogoProgress();break;
            case "Offline recording": setTextIfChanged(offlineDetail,OfflineSync.dashboard());break;
            case "Diagnostics & updates": refreshDiagnostics(MediaListener.latest);break;
            default: break;
        }
    }
    private String smartTubeDisplayTitle(JSONObject state,String original){
        String id=mediaText(state,"video_id");
        boolean eligible="SmartTube".equals(mediaText(state,"app"))&&"identified".equals(mediaText(state,"video_id_status"))&&SmartTubeDisplay.validId(id)&&SmartTubeDisplay.needsTitle(original);
        String route="";
        if(eligible)try{route=HistoryCache.route(this);}catch(Exception ignored){}
        if(!eligible||route.isEmpty()){
            videoDisplayId="";videoDisplayRoute="";videoDisplayTitle="";videoDisplayExpires=0;return original;
        }
        if(!id.equals(videoDisplayId)||!route.equals(videoDisplayRoute)){
            videoDisplayId=id;videoDisplayRoute=route;videoDisplayTitle="";videoDisplayExpires=0;
        }
        long nowMs=android.os.SystemClock.elapsedRealtime();
        if(videoDisplayExpires<=nowMs&&!videoDisplayPending){
            videoDisplayPending=true;
            final String binding=route;
            videoDisplayWorker.execute(()->{
                String title="";
                try{if(binding.equals(HistoryCache.route(this)))title=SmartTubeDisplay.resolve(java.util.Collections.singletonList(id)).optString(id,"");}catch(Exception ignored){}
                final String recovered=title;
                runOnUiThread(()->{
                    videoDisplayPending=false;
                    if(isDestroyed()||!id.equals(videoDisplayId)||!binding.equals(videoDisplayRoute))return;
                    try{if(!binding.equals(HistoryCache.route(this)))return;}catch(Exception ignored){return;}
                    videoDisplayTitle=recovered;
                    videoDisplayExpires=android.os.SystemClock.elapsedRealtime()+(recovered.isEmpty()?30000L:60000L);
                    if(uiResumed&&"Welcome".equals(currentPage))refreshPlayer(MediaListener.latest);
                });
            });
        }
        return videoDisplayExpires>nowMs&&!videoDisplayTitle.isEmpty()?videoDisplayTitle:original;
    }
    private void refreshPlayer(MediaListener.Snapshot snap){
        if(nowPlayingCard.getVisibility()!=View.VISIBLE)return;
        JSONObject s=snap.state;
        String app=mediaText(s,"app"), state=mediaText(s,"state"), type=mediaText(s,"content_type");
        boolean tivi="TiviMate".equals(app), live=tivi&&"live_tv".equals(s.optString("tivimate_mode"))&&!s.isNull("tivimate_last_channel"), vod=tivi&&"vod".equals(s.optString("tivimate_mode"));
        int accent="Grayjay".equals(app)?Color.rgb(83,190,227):"Spotify".equals(app)?Color.rgb(30,215,96):"Plex".equals(app)?Color.rgb(229,160,13):"TiviMate".equals(app)?Color.rgb(55,166,255):("SmartTube".equals(app)||app.startsWith("YouTube"))?Color.rgb(255,83,83):GREEN;
        String heading=smartTubeDisplayTitle(s,mediaText(s,"title")), subtitle="", note="";
        double shownProgress=s.optDouble("progress_pct",Double.NaN);
        String elapsed=shortTime(s,"position_ms"), remaining=shortTime(s,"remaining_ms");
        String stateLabel=state.isEmpty()?"":state.substring(0,1).toUpperCase(java.util.Locale.ROOT)+state.substring(1).replace('_',' ');
        if(live){
            heading=mediaText(s,"tivimate_last_channel");
            subtitle=joinMedia(mediaText(s,"tivimate_programme_title"),joinMedia(mediaText(s,"tivimate_programme_start_display"),mediaText(s,"tivimate_programme_end_display")," – "),"\n");
            shownProgress=s.optDouble("tivimate_programme_progress_pct",Double.NaN);
            elapsed=shortTime(s,"tivimate_programme_position_ms");remaining=shortTime(s,"tivimate_programme_remaining_ms");
            stateLabel="visible_live_channel".equals(s.optString("tivimate_live_evidence"))?"Live TV observed":"Last observed";
            if(!"unknown".equals(state)&&!"idle".equals(state)&&!state.isEmpty())stateLabel=state.substring(0,1).toUpperCase(java.util.Locale.ROOT)+state.substring(1).replace('_',' ');
            note=timingNote(mediaText(s,"tivimate_programme_progress_status"));
            if(note.isEmpty())note="Live TV · last observed information";
        }else if("Spotify".equals(app)||"music".equals(type)||"podcast".equals(type)||"audiobook".equals(type)){
            String artist=distinctMedia(mediaText(s,"artist"),heading,""), album=mediaText(s,"album");
            subtitle=joinMedia(artist,distinctMedia(album,heading,artist),"\n");
        }else if(!app.isEmpty()){
            String series=mediaText(s,"series_name");
            if(!series.isEmpty()){
                String episode=s.isNull("season_number")?"":String.format(java.util.Locale.ROOT,"S%02d",s.optInt("season_number"))+(s.isNull("episode_number")?"":String.format(java.util.Locale.ROOT,"E%02d",s.optInt("episode_number")));
                heading=series;subtitle=joinMedia(episode,distinctMedia(mediaText(s,"episode_title"),heading,episode)," · ");
            }else if("Grayjay".equals(app)||"SmartTube".equals(app)||app.startsWith("YouTube")){
                subtitle=distinctMedia(mediaText(s,"channel_name"),heading,"");
                if(subtitle.isEmpty())subtitle=distinctMedia(mediaText(s,"subtitle"),heading,"");
            }else if("film".equals(type)){
                String date=mediaText(s,"release_date");
                String year=date.matches("[0-9]{4}.*")?date.substring(0,4):mediaText(s,"release_year");
                subtitle=joinMedia(year,mediaText(s,"genre")," · ");
            }else subtitle=distinctMedia(mediaText(s,"subtitle"),heading,"");
            if(vod){
                note=timingNote(mediaText(s,"tivimate_vod_progress_status"));
                if("inferred_stationary_after_advancing".equals(s.optString("tivimate_playback_evidence"))){stateLabel="Paused (inferred)";note="Stationary visible timing · buffering still possible";}
                else if("visible_buffering_indicator".equals(s.optString("tivimate_playback_evidence")))note="Visible loading/buffering indicator · playback unconfirmed";
            }
        }
        if(app.isEmpty()){heading="Nothing playing";subtitle="Start playback in a monitored app.";stateLabel="";shownProgress=Double.NaN;elapsed="";remaining="";}
        else if(heading.isEmpty())heading="Media title unavailable";
        String hint=PlexActivityHint.describe(s,android.os.SystemClock.elapsedRealtime()-snap.capturedElapsed);
        if(!hint.isEmpty()){
            heading="Plex open";
            subtitle=hint;
            note="No verified session · no history credit";
            if("theme_music_workaround".equals(s.optString("plex_troubleshooting")))
                note="Possible Plex theme music issue. Turn Theme Music off in Plex, force stop Plex (do not clear data), then reopen and retry. Playback is not verified.";
        }
        String displaySource=s.optBoolean("generic_media_provider",false)?GenericMediaPolicy.displayName(this,mediaText(s,"package")):app;
        if(displaySource.isEmpty())displaySource=app;
        String categoryLabel=nowPlayingCategory(type);
        setTextIfChanged(playerSource,displaySource.isEmpty()?"Now playing":joinMedia(displaySource,categoryLabel," · "));playerSource.setTextColor(Appearance.readable(this,accent));setTextIfChanged(playerState,stateLabel);playerState.setVisibility(stateLabel.isEmpty()?View.GONE:View.VISIBLE);
        setTextIfChanged(now,heading);setTextIfChanged(playerSubtitle,subtitle);playerSubtitle.setVisibility(subtitle.isEmpty()?View.GONE:View.VISIBLE);
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        progress.setVisibility(Double.isFinite(shownProgress)?View.VISIBLE:View.GONE);progress.setProgress(Double.isFinite(shownProgress)?(int)Math.round(Math.max(0,Math.min(100,shownProgress))*10):0);
        setTextIfChanged(playerElapsed,elapsed);setTextIfChanged(playerRemaining,remaining.isEmpty()?"":"−"+remaining);
        ((View)playerElapsed.getParent()).setVisibility(elapsed.isEmpty()&&remaining.isEmpty()?View.GONE:View.VISIBLE);
        setTextIfChanged(playerNote,note);playerNote.setVisibility(note.isEmpty()?View.GONE:View.VISIBLE);
        String metaProvider=mediaText(s,"metadata_source"), artProvider=mediaText(s,"artwork_source");
        boolean tmdb=!app.isEmpty()&&("TMDB".equalsIgnoreCase(metaProvider)||"TMDB".equalsIgnoreCase(artProvider));
        boolean mazeData=!app.isEmpty()&&"TVmaze".equalsIgnoreCase(metaProvider), mazeArt=!app.isEmpty()&&"TVmaze".equalsIgnoreCase(artProvider);
        setTextIfChanged(youtubeCredit,"SmartTube".equals(app)&&!heading.equals(mediaText(s,"title"))&&!videoDisplayTitle.isEmpty()?"Title: YouTube Data API":"YouTube content · local Android media session");
        youtubeCredit.setVisibility(YoutubeMetadata.supported(app)?View.VISIBLE:View.GONE);
        tmdbCredit.setVisibility(tmdb?View.VISIBLE:View.GONE);
        setTextIfChanged(tvmazeCredit,mazeData?"Data: TVmaze · CC BY-SA 4.0 (see About for licence)":"Artwork: TVmaze");
        tvmazeCredit.setVisibility(mazeData||mazeArt?View.VISIBLE:View.GONE);
        tvmazeCredit.setOnClickListener(v->openProvider(tvmazeRecord(mediaText(s,"metadata_url"))));
        refreshArtwork(snap.artwork);
    }
    private void refreshArtwork(byte[] bytes){
        if(java.util.Arrays.equals(priorArt,bytes))return;
        priorArt=bytes;final long generation=++artworkGeneration;
        image.setImageDrawable(null);image.setVisibility(View.GONE);
        if(bytes==null||bytes.length==0)return;
        final int target=dp(tvLayout?312:176);
        artworkWorker.execute(()->{
            android.graphics.Bitmap decoded=null;
            try{
                BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
                options.inSampleSize=1;
                while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>target*2)options.inSampleSize*=2;
                options.inJustDecodeBounds=false;
                decoded=BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);
            }catch(RuntimeException ignored){}
            final android.graphics.Bitmap bitmap=decoded;
            runOnUiThread(()->{
                if(isDestroyed()||!uiResumed||generation!=artworkGeneration){if(bitmap!=null)bitmap.recycle();return;}
                image.setImageBitmap(bitmap);image.setVisibility(bitmap==null?View.GONE:View.VISIBLE);
            });
        });
    }
    private void refreshDiagnostics(MediaListener.Snapshot snap){
        JSONObject s=snap.state;
        StringBuilder detail=new StringBuilder();for(String k:new String[]{"plex_troubleshooting","local_history_status","plex_detection_source","plex_companion_status","plex_transition_recovery","plex_notification_check","plex_audio_media_count","plex_audio_music_count","plex_audio_movie_count","plex_reader_status","tivimate_reader_status","tivimate_mode","tivimate_vod_status","tivimate_vod_scan_nodes","tivimate_vod_scan_labels","tivimate_vod_timing_labels","tivimate_vod_title_labels","tivimate_vod_single_times","tivimate_vod_slash_labels","tivimate_vod_aligned_matches","tivimate_vod_observed_at","tivimate_vod_progress_status","tivimate_vod_motion_evidence","tivimate_vod_estimate_limit_minutes","tivimate_vod_estimate_until_end","tivimate_vod_observed_position_ms","release_year","series_year","series_country","tivimate_foreground_status","tivimate_info_bar_status","tivimate_epg_selection_status","tivimate_epg_scan_nodes","tivimate_epg_scan_labels","tivimate_programme_observation_source","tivimate_guide_status","tivimate_epg_refresh_status","tivimate_epg_refresh_hours","tivimate_epg_last_success","tivimate_guide_slot","tivimate_guide_country","tivimate_channel_logo_url","tivimate_channel_logo_status","tivimate_channel_logo_source","tivimate_channel_country","tivimate_channel_logo_country","tivimate_channel_logo_lookup_name","tivimate_channel_logo_match_scope","tivimate_guide_match_scope","tivimate_guide_world_candidates","tivimate_guide_world_verified","tivimate_guide_channel_candidates","tivimate_guide_candidates_with_listings","tivimate_guide_verified_candidates","tivimate_last_channel","tivimate_observed_at","tivimate_channel_number","tivimate_programme_title","tivimate_programme_description","tivimate_programme_start","tivimate_programme_end","tivimate_programme_start_display","tivimate_programme_end_display","tivimate_display_zone","tivimate_observation_device_zone","tivimate_programme_clock_source","tivimate_programme_start_utc","tivimate_programme_end_utc","tivimate_guide_match_diagnostics","tivimate_programme_duration_ms","tivimate_programme_position_ms","tivimate_programme_remaining_ms","tivimate_programme_progress_pct","tivimate_programme_progress_status","tivimate_programme_observed_remaining_ms","tivimate_next_programme", "tivimate_scan_nodes","tivimate_scan_labels","tivimate_scan_badges","tivimate_scan_at","channel_name","video_id","video_id_status","thumbnail_status","video_url","content_type","metadata_status","metadata_source","metadata_license","match_confidence","artwork_source","release_date","director","cast","genre","rating","synopsis","metadata_url"})if(!s.isNull(k))detail.append(k.replace('_',' ')).append(": ").append(s.optString(k)).append("\n");
        if(RemoteLocator.supported(this))detail.append("Remote locator: ").append(RemoteLocator.status).append("\n");
        setTextIfChanged(details,detail.toString());
        raw.setVisibility(showRaw?View.VISIBLE:View.GONE);
        if(showRaw)try{
            JSONArray data=MediaListener.technicalMedia(technicalOwner);
            setTextIfChanged(raw,data!=null?data.toString(2):MediaListener.listenerReady?"Waiting for fresh technical media data…":"Media listener unavailable");
        }catch(Exception ignored){}
        else setTextIfChanged(raw,"");
    }
    private boolean uiResumed;
    private final Runnable update=new Runnable(){public void run(){
        if(!uiResumed||pageRoot==null||isDestroyed()||drawerOpen)return;
        refresh();
        if(isLivePage(currentPage))handler.postDelayed(this,"Welcome".equals(currentPage)&&nowPlayingCard.getVisibility()==View.VISIBLE?1000:3000);
    }};
    private static boolean isLivePage(String name){
        return "Welcome".equals(name)||"Monitoring".equals(name)||"Media sources".equals(name)||"Offline recording".equals(name)||"Diagnostics & updates".equals(name);
    }
    private boolean technicalPageVisible(){
        return uiResumed&&!drawerOpen&&!isDestroyed()&&"Diagnostics & updates".equals(currentPage);
    }
    private void syncTechnicalDiagnostics(){
        boolean visible=technicalPageVisible();
        MediaListener.technicalVisible(technicalOwner,visible&&showRaw);
        if(!visible){MediaListener.cancelTechnical(technicalOwner);fullReportPending=false;}
        if((!visible||!showRaw)&&raw!=null)setTextIfChanged(raw,"");
    }
    private void restartUiRefresh(){
        syncTechnicalDiagnostics();
        handler.removeCallbacks(update);
        if(!drawerOpen&&isLivePage(currentPage))handler.post(update);
    }
    @Override protected void onResume(){super.onResume();uiResumed=true;refreshNetworkRuleInfo();if(prefs!=null&&prefs.getBoolean(MqttNetworkPolicy.RESTRICT,false))MqttBridge.networkRuleChanged();ScreenshotPolicy.apply(this,getWindow(),revealedSecretFields>0);if(pageRoot==null)return;refreshUpdateAlerts();if(MediaListener.recoveryAllowed(this)){if(MediaListener.listenerReady)MediaListener.refreshCapture();else MediaListener.requestRecovery(this);}if(monitorSwitch!=null)monitorSwitch.setChecked(prefs.getBoolean("monitor",true));restartUiRefresh();if(historyPage!=null&&"History settings".equals(currentPage))historyPage.show();if("Welcome".equals(currentPage)||"Diagnostics & updates".equals(currentPage))checkGitHubUpdate(false);}
    @Override protected void onPause(){if(historyPage!=null)historyPage.hide();uiResumed=false;syncTechnicalDiagnostics();releasePlayerArtwork();stopLan();handler.removeCallbacks(update);super.onPause();}

}


/** Presentation settings only. No credentials, network requests or capture changes. */
final class Appearance {
    private static SharedPreferences prefs(Context c){return SecureSettings.open(c);}
    static int themeChoice(Context c){return Math.max(0,Math.min(2,prefs(c).getInt("appearance_theme",1)));}
    static int sizeChoice(Context c){return Math.max(0,Math.min(3,prefs(c).getInt("appearance_size",0)));}
    static boolean high(Context c){return prefs(c).getBoolean("appearance_contrast",false);}
    static boolean light(Context c){
        int mode=themeChoice(c);
        return mode==1||(mode==2&&(c.getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_NO);
    }
    static Context context(Context base){
        android.content.res.Configuration system=base.getResources().getConfiguration();
        android.content.res.Configuration override=new android.content.res.Configuration();
        // Only override the chosen presentation dimensions; keep other system configuration live.
        float[] scales={1f,1.15f,1.30f,1.50f};int size=sizeChoice(base);
        override.fontScale=size==0?0f:system.fontScale*scales[size];
        override.uiMode=themeChoice(base)==2?0:(system.uiMode&~android.content.res.Configuration.UI_MODE_NIGHT_MASK)|(light(base)?android.content.res.Configuration.UI_MODE_NIGHT_NO:android.content.res.Configuration.UI_MODE_NIGHT_YES);
        return base.createConfigurationContext(override);
    }
    static int theme(Context c){return light(c)?R.style.BuddyLight:R.style.BuddyDark;}
    static int background(Context c){return high(c)?(light(c)?Color.WHITE:Color.BLACK):(light(c)?0xfffaf9f4:0xff18221b);}
    static int surface(Context c){return high(c)?background(c):(light(c)?0xffffffff:0xff222e25);}
    static int border(Context c){return high(c)?foreground(c):(light(c)?0xffa9ada0:0xff75866f);}
    static int foreground(Context c){return light(c)?0xff20251d:0xfff3f5ed;}
    static int muted(Context c){return high(c)?foreground(c):(light(c)?0xff64685e:0xffc4cec1);}
    static int accent(Context c){return light(c)?0xff496d20:0xffb5d97c;}
    static int warning(Context c){return light(c)?0xff884000:0xffffc166;}
    static double linear(int v){double f=v/255.0;return f<=0.04045?f/12.92:Math.pow((f+0.055)/1.055,2.4);}
    static double luminance(int color){return .2126*linear(Color.red(color))+.7152*linear(Color.green(color))+.0722*linear(Color.blue(color));}
    static double ratio(int a,int b){double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    static int readable(Context c,int color){
        double target=high(c)?7:4.5;
        int fg=foreground(c);
        for(int i=0;i<=10;i++){
            int r=(Color.red(color)*(10-i)+Color.red(fg)*i)/10,g=(Color.green(color)*(10-i)+Color.green(fg)*i)/10,b=(Color.blue(color)*(10-i)+Color.blue(fg)*i)/10;
            int candidate=Color.rgb(r,g,b);
            if(ratio(candidate,surface(c))>=target&&ratio(candidate,background(c))>=target)return candidate;
        }
        return fg;
    }
}
