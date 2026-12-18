package uk.co.avocardo;

import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Optional guided setup. No secrets in instance state, logs, or diagnostic output. */
public class SetupActivity extends Activity {
    static final String SEEN="setup_wizard_seen";
    private int GREEN,WHITE,MUTED,AMBER;
    @Override protected void attachBaseContext(Context base){super.attachBaseContext(Appearance.context(base));}
    private static final String[] APPS={"Plex","SmartTube","TiviMate","Spotify","YouTube","Grayjay","AntennaPod","Smart AudioBook Player"};
    private static final String[] KEYS={"monitor_plex","monitor_smarttube","monitor_tivimate","monitor_spotify","youtube","monitor_grayjay","monitor_antennapod","monitor_audiobook"};
    private final boolean[] selected=new boolean[APPS.length];
    private final boolean[] accepted=new boolean[APPS.length];
    private boolean homeAssistant;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private boolean tv, tested, busy, connectedByWizard, changed;
    private int step, generation;
    private String name="", broker="", user="", password="";
    private LinearLayout root;
    private TextView permission, playback, testResult;
    private EditText nameField, brokerField, userField, passwordField;
    private Button testButton, saveButton;
    private CheckBox plainConsent;
    private TextView transportStatus;
    private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle state){
        setTheme(Appearance.theme(this));super.onCreate(state);
        GREEN=Appearance.accent(this);WHITE=Appearance.foreground(this);MUTED=Appearance.muted(this);AMBER=Appearance.warning(this);
        prefs=SecureSettings.open(this);
        if(!((SecureSettings)prefs).ready()){((SecureSettings)prefs).showRecovery(this);return;}
        tv=TivimateReader.isTv(this);
        name=prefs.getString("device_name",Build.MODEL);
        try{
            broker=prefs.getString("broker","");
            user=prefs.getString("username","");
            password=prefs.getString("password","");
        }catch(SecureSettings.Unavailable error){
            ((SecureSettings)prefs).showRecovery(this);return;
        }
        for(int i=0;i<selected.length;i++){
            String key=KEYS[i];
            selected[i]=ProviderConsent.managed(key)?ProviderConsent.enabled(prefs,key,false):prefs.getBoolean(key,i<3);
            accepted[i]=ProviderConsent.managed(key)&&ProviderConsent.acknowledged(prefs,key);
        }
        // Re-open at the welcome screen after process death/rotation; saved settings are retained.
        ScreenshotPolicy.apply(this,getWindow(),true);
        render();
    }
    private TextView text(String value,int size,int color){
        TextView t=new TextView(this);t.setText(value);t.setTextColor(color);t.setTextSize(size+(tv?2:0));t.setPadding(0,dp(6),0,dp(6));return t;
    }
    private void paragraph(String value){root.addView(text(value,16,MUTED));}
    private void focusStyle(View v){
        v.setMinimumHeight(dp(48));v.setFocusable(true);
        if(!tv)return;
        android.graphics.drawable.GradientDrawable border=new android.graphics.drawable.GradientDrawable();
        border.setColor(Color.TRANSPARENT);border.setCornerRadius(SoftUi.corner(this));border.setStroke(dp(3),GREEN);
        android.graphics.drawable.StateListDrawable focus=new android.graphics.drawable.StateListDrawable();
        focus.addState(new int[]{android.R.attr.state_focused},border);
        focus.addState(new int[]{},new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        v.setForeground(focus);
    }
    private Button button(String title,Runnable action){
        Button b=new Button(this);b.setText(title);
        boolean primary=title.equals("Continue")||title.equals("Finish setup")||title.startsWith("Save ")||title.equals("Connect to Home Assistant");
        SoftUi.button(b,primary?SoftUi.Kind.PRIMARY:SoftUi.Kind.OUTLINE);b.setOnClickListener(v->action.run());focusStyle(b);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(4);lp.bottomMargin=dp(4);root.addView(b,lp);return b;
    }
    private void heading(String title,String info){TextView t=text(title,26,WHITE);t.setTypeface(null,Typeface.BOLD);root.addView(t);paragraph(info);}
    private EditText field(String label,String value,String hint,boolean secret){
        root.addView(text(label,14,WHITE));EditText f=new EditText(this);
        f.setSingleLine(true);f.setSaveEnabled(false);f.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);f.setImeOptions(f.getImeOptions()|android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);f.setTextColor(WHITE);f.setHintTextColor(MUTED);f.setHint(hint);
        f.setInputType(InputType.TYPE_CLASS_TEXT|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS));
        f.setText(value);focusStyle(f);root.addView(f);
        f.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int before,int c){
                invalidateTest();
                if(f==brokerField&&plainConsent!=null){plainConsent.setChecked(false);showTransport();}
            }
            public void afterTextChanged(Editable e){}
        });
        return f;
    }
    private boolean permissionGranted(){
        String list=Settings.Secure.getString(getContentResolver(),"enabled_notification_listeners");
        if(list==null)return false;
        ComponentName target=new ComponentName(this,MediaListener.class);
        for(String item:list.split(":"))if(target.equals(ComponentName.unflattenFromString(item)))return true;
        return false;
    }
    private void refreshChecks(){
        if(permission!=null){
            boolean granted=permissionGranted();
            permission.setText(!granted?"Media access: permission needed":MediaListener.listenerReady?"Media access: connected":"Media access: allowed, connecting…");
            permission.setTextColor(granted&&MediaListener.listenerReady?GREEN:AMBER);
        }
        if(playback!=null){
            org.json.JSONObject s=MediaListener.latest.state;
            String app=s.optString("app",""), title=s.optString("title","");
            long age=System.currentTimeMillis()-s.optLong("captured_at_ms",0);
            boolean fresh=age>=-5000&&age<=45000&&MediaListener.listenerReady&&s.optInt("session_count",0)>0&&!app.isEmpty();
            playback.setText(fresh?"Detected: "+app+(title.isEmpty()?"":" — "+title):"Nothing playing has been detected yet. You can continue and try again later.");
            playback.setTextColor(fresh?GREEN:MUTED);
        }
    }
    private void startMonitoring(){
        if(!permissionGranted()){Toast.makeText(this,"Allow media access first.",Toast.LENGTH_LONG).show();return;}
        prefs.edit().putBoolean("monitor",true).apply();changed=true;
        try{
            android.service.notification.NotificationListenerService.requestRebind(new ComponentName(this,MediaListener.class));
            MonitoringService.start(this);
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},42);
            Toast.makeText(this,"Background monitoring start requested.",Toast.LENGTH_SHORT).show();
        }catch(Exception e){Toast.makeText(this,"Couldn’t start background monitoring. Check Android permissions and try again.",Toast.LENGTH_LONG).show();}
        refreshChecks();
    }
    private void captureDraft(){
        if(nameField==null)return;
        name=nameField.getText().toString().trim();broker=brokerField.getText().toString().trim();
        user=userField.getText().toString().trim();password=passwordField.getText().toString();
    }
    private void invalidateTest(){
        generation++;tested=false;
        if(saveButton!=null)saveButton.setEnabled(false);
        if(testResult!=null)testResult.setText(R.string.setup_test_the_current_details_before_saving);
    }
    private void go(int next){
        captureDraft();generation++;tested=false;step=next;render();
    }
    private void finishSetup(){
        prefs.edit().putBoolean(SEEN,true).apply();
        setResult(RESULT_OK);finish();
    }
    private void confirmExit(){
        new android.app.AlertDialog.Builder(this).setTitle("Leave setup?")
            .setMessage("You can open Setup guide again at any time. Permissions and settings you have explicitly saved stay in place; unsaved connection details are discarded.")
            .setPositiveButton("Leave setup",(d,w)->finishSetup()).setNegativeButton("Keep going",null).show();
    }
    private void showTransport(){
        if(brokerField==null||plainConsent==null||transportStatus==null)return;
        String address=brokerField.getText().toString().trim();
        boolean plain=MqttTransportPolicy.isPlain(address);
        transportStatus.setText(MqttTransportPolicy.description(address)+(plain?"\n"+MqttTransportPolicy.WARNING:""));
        transportStatus.setTextColor(plain?AMBER:MUTED);
        plainConsent.setVisibility(plain?View.VISIBLE:View.GONE);
    }
    private void testConnection(){
        captureDraft();
        if(busy)return;
        if(name.isEmpty()){nameField.setError("Give this device a name.");return;}
        if(!ConnectionChecks.validBroker(broker)){brokerField.setError("Enter tcp:// or ssl:// with a host and port.");return;}
        if(!MqttTransportPolicy.mayTest(broker,plainConsent!=null&&plainConsent.isChecked())){
            Toast.makeText(this,"Acknowledge the unencrypted MQTT warning before testing.",Toast.LENGTH_LONG).show();return;
        }
        final int attempt=++generation;final String address=broker,username=user,secret=password;
        tested=false;busy=true;testButton.setEnabled(false);saveButton.setEnabled(false);
        testResult.setText(R.string.setup_checking_your_broker);testResult.setTextColor(MUTED);
        worker.execute(()->{
            ConnectionChecks.Result result;
            try{result=ConnectionChecks.mqtt(this,address,username,secret);}catch(Exception e){result=new ConnectionChecks.Result(false,"Connection check failed.");}
            final ConnectionChecks.Result r=result;
            runOnUiThread(()->{
                busy=false;
                if(isFinishing()||isDestroyed()||step!=SetupFlow.MQTT)return;
                testButton.setEnabled(true);
                if(attempt!=generation){tested=false;saveButton.setEnabled(false);testResult.setText(R.string.setup_details_changed_test_again_before_saving);return;}
                tested=r.ok;saveButton.setEnabled(tested);
                testResult.setText((r.ok?"Connection test passed. ":"Could not connect. ")+r.message);testResult.setTextColor(r.ok?GREEN:AMBER);
            });
        });
    }
    private void recoverSavedIdentity(){
        captureDraft();
        final java.util.List<DeviceDirectory.Entry> devices;
        try{devices=DeviceDirectory.recipients(prefs);}catch(Exception e){Toast.makeText(this,"Saved devices unavailable",Toast.LENGTH_LONG).show();return;}
        if(devices.isEmpty()){
            new android.app.AlertDialog.Builder(this).setTitle("No saved devices yet")
                .setMessage("Leave setup and open Backup and restore. Receive settings by QR or import an encrypted transfer from another AvoCARDo device. You can then restore the intended identity.")
                .setPositiveButton("OK",null).show();return;
        }
        String[] rows=new String[devices.size()];for(int i=0;i<rows.length;i++)rows[i]=devices.get(i).toString();
        new android.app.AlertDialog.Builder(this).setTitle("Choose saved device").setItems(rows,(d,w)->{
            DeviceDirectory.Entry entry=devices.get(w);
            new android.app.AlertDialog.Builder(this).setTitle("Recover "+entry.name+"?")
                .setMessage("Retire the previous installation first. MQTT and offline recording must be off.")
                .setNegativeButton("Cancel",null).setPositiveButton("Recover",(a,b)->{
                    synchronized(prefs){if(!DeviceDirectory.canChangeIdentity(this,prefs)||!prefs.edit().putString("device_id",entry.id).putString("device_name",entry.name).putBoolean("mqtt_enabled",false).commit()){
                        Toast.makeText(this,"Recovery blocked: check MQTT and offline history",Toast.LENGTH_LONG).show();return;
                    }}
                    name=entry.name;generation++;tested=false;changed=true;render();
                }).show();
        }).setNegativeButton("Cancel",null).show();
    }
    private void saveConnection(){
        if(!tested||busy)return;
        captureDraft();
        if(name.isEmpty()||!MqttTransportPolicy.mayTest(broker,plainConsent!=null&&plainConsent.isChecked())){invalidateTest();return;}
        SharedPreferences.Editor editor=prefs.edit().putString("device_name",name).putString("broker",broker)
                .putString("username",user).putString("password",password).putBoolean("mqtt_enabled",true);

        if(!editor.commit()){
            testResult.setText(R.string.setup_could_not_save_settings_try_again);return;
        }
        connectedByWizard=true;changed=true;go(SetupFlow.FINISH);
    }
    private void selectApp(int idx,CheckBox box,boolean on){
        String key=KEYS[idx];
        if(!on){selected[idx]=false;return;}
        if(!ProviderConsent.managed(key)||ProviderConsent.legacyProfile()||accepted[idx]){
            selected[idx]=true;return;
        }
        selected[idx]=false;
        box.setChecked(false);
        new android.app.AlertDialog.Builder(this).setTitle("Monitor "+APPS[idx]+"?")
            .setMessage(ProviderConsent.disclosure(key))
            .setNegativeButton("Not now",null)
            .setPositiveButton("Acknowledge and enable",(dialog,which)->{
                accepted[idx]=true;box.setChecked(true);
            }).show();
    }
    private void saveApps(){
        SharedPreferences.Editor editor=prefs.edit();
        for(int i=0;i<KEYS.length;i++){
            String key=KEYS[i];
            boolean managed=ProviderConsent.managed(key)&&!ProviderConsent.legacyProfile();
            if(managed&&selected[i]&&!accepted[i])continue;
            editor.putBoolean(key,selected[i]);
            if(managed&&selected[i])editor.putInt(ProviderConsent.revisionKey(key),ProviderConsent.revision());
        }
        if(!editor.commit()){Toast.makeText(this,"Couldn’t save your app choices. Try again.",Toast.LENGTH_LONG).show();return;}
        if(!selected[2])TivimateReader.clearObservation();
        changed=true;go(SetupFlow.HISTORY);
    }
    private void saveHistory(boolean enabled){
        try{
            LocalHistory history=LocalHistory.open(this);
            if(history.enabled()!=enabled&&!history.saveEnabled(enabled)){
                Toast.makeText(this,"Couldn’t save history settings. Try again.",Toast.LENGTH_LONG).show();return;
            }
            changed=true;go(SetupFlow.afterHistory(homeAssistant));
        }catch(RuntimeException failure){Toast.makeText(this,"Local history is unavailable. You can skip this step.",Toast.LENGTH_LONG).show();}
    }
    private void render(){
        permission=null;playback=null;testResult=null;nameField=null;brokerField=null;userField=null;passwordField=null;testButton=null;saveButton=null;plainConsent=null;transportStatus=null;
        ScrollView scroll=VisibleScrollbars.create(this);scroll.setFillViewport(true);scroll.setBackgroundColor(Appearance.background(this));
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        final int side=dp(tv?48:20),top=dp(tv?28:20),bottom=dp(32);
        root.setPadding(side,top,side,bottom);scroll.addView(root);setContentView(scroll);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(side+bars.left,top+bars.top,side+bars.right,bottom+bars.bottom);return insets;
        });
        LinearLayout brand=new LinearLayout(this);brand.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.bridge_icon);logo.setContentDescription("AvoCARDo");
        brand.addView(logo,new LinearLayout.LayoutParams(dp(64),dp(64)));
        TextView word=text("AvoCARDo",28,GREEN);word.setTypeface(null,Typeface.BOLD);brand.addView(word);root.addView(brand);
        int total=SetupFlow.total(homeAssistant),position=SetupFlow.position(step,homeAssistant);
        root.addView(text(step==0?"Your media, ripe and ready.":"Step "+position+" of "+total,13,GREEN));
        ProgressBar p=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);p.setMax(total);p.setProgress(position);p.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));root.addView(p,new LinearLayout.LayoutParams(-1,dp(7)));
        switch(step){
            case 0:
                heading("Welcome to AvoCARDo","See what’s playing and keep track of what you watch and listen to. Choose how you want to use the app.");
                button("Use on this device only",()->{homeAssistant=false;go(SetupFlow.ACCESS);});
                paragraph("No Home Assistant, MQTT broker or account needed. Existing connection settings stay unchanged.");
                button("Connect to Home Assistant",()->{homeAssistant=true;go(SetupFlow.ACCESS);});
                paragraph("Connect your devices using your existing MQTT broker. You can also set this up later.");
                button("Skip setup for now",this::finishSetup);break;
            case 1:
                heading("Let us see what's playing","Android media access lets AvoCARDo read playback titles, artwork and timing when apps make them available. We don't read everyday notification messages or record your screen.");
                permission=text("",16,MUTED);root.addView(permission);
                button("Allow media access",()->{try{startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}catch(Exception e){Toast.makeText(this,"Find Notification access in Android Settings.",Toast.LENGTH_LONG).show();}});
                button("Check permission again",this::refreshChecks);
                button("Start background monitoring",this::startMonitoring);
                paragraph("Background monitoring uses an ongoing notification. You can turn it off any time. Android may still suspend the app.");
                button("Continue",()->go(2));break;
            case 2:
                heading("Choose your apps","Tick the apps you'd like AvoCARDo to monitor. You can change these choices later.");
                for(int i=0;i<APPS.length;i++){final int idx=i;CheckBox c=new CheckBox(this);c.setText(APPS[i]);c.setTextColor(WHITE);c.setChecked(selected[i]);focusStyle(c);c.setOnCheckedChangeListener((v,on)->selectApp(idx,c,on));root.addView(c);}
                paragraph("Extra readers, metadata lookups and listening-history permissions are separate optional settings. No API keys are needed for basic media detection.");
                playback=text("",14,MUTED);root.addView(playback);
                button("Check current playback",this::refreshChecks);
                button("Save app choices and continue",this::saveApps);break;
            case SetupFlow.HISTORY:
                heading("Remember what you watch","Optional device history records supported playback on this device and works offline. It does not automatically join household totals.");
                CheckBox record=new CheckBox(this);record.setText("Record history on this device");record.setTextColor(WHITE);focusStyle(record);record.setChecked(prefs.getBoolean(LocalHistory.ENABLED,false));root.addView(record);
                paragraph("Recording is optional and uses encrypted playback payloads with roughly 30 days of device history. Listening history for some apps needs separate permission in Media sources. You can change or clear local history in History settings.");
                button("Save history choice and continue",()->saveHistory(record.isChecked()));
                button("Keep current history settings",()->go(SetupFlow.afterHistory(homeAssistant)));break;
            case SetupFlow.MQTT:
                heading("Connect to Home Assistant","MQTT is the messenger that sends playback updates to Home Assistant. Enter the details of your existing broker, then test them.");
                button("Recover saved identity",this::recoverSavedIdentity);
                nameField=field("Device name",name,"Living Room TV",false);
                brokerField=field("MQTT broker address",broker,"ssl://broker.example:8883",false);
                userField=field("MQTT username",user,"Your MQTT account",false);
                passwordField=field("MQTT password",password,"Your password",true);
                paragraph("The test sends no viewing data, but it uses your broker credentials. Choose TLS (ssl://) where available.");
                transportStatus=text("",14,MUTED);root.addView(transportStatus);
                plainConsent=new CheckBox(this);plainConsent.setText(MqttTransportPolicy.ACKNOWLEDGEMENT);plainConsent.setTextColor(WHITE);focusStyle(plainConsent);root.addView(plainConsent);
                plainConsent.setOnCheckedChangeListener((v,on)->invalidateTest());
                showTransport();
                testResult=text("Test your connection before saving.",14,MUTED);root.addView(testResult);
                testButton=button("Test connection",this::testConnection);testButton.setEnabled(!busy);
                saveButton=button("Save and connect",this::saveConnection);saveButton.setEnabled(false);
                button("Connect later",()->go(SetupFlow.FINISH));break;
            case SetupFlow.FINISH:
                heading("You’re ready!",connectedByWizard?"Your broker connection test passed and your settings were saved. Check Home Assistant to confirm live playback.":"You can use AvoCARDo without Home Assistant. Existing MQTT settings were not changed by skipping connection setup.");
                if(connectedByWizard)paragraph("In Home Assistant, open Settings → Devices & services → MQTT, find your device, then add AvoCARDo Now Playing.");
                paragraph("Open History and choose This device only to see local recordings. You can enable update notifications under About and licences → Software updates.");
                paragraph("You can open Setup guide again or customise the app in its normal settings.");
                button("Finish setup",this::finishSetup);break;
        }
        if(step>0)button("Back",()->go(SetupFlow.previous(step,homeAssistant)));
        if(step>0)button("Leave setup",this::confirmExit);
        refreshChecks();
    }
    @Override protected void onResume(){super.onResume();refreshChecks();}
    @Override public void onBackPressed(){if(step>0)go(SetupFlow.previous(step,homeAssistant));else confirmExit();}
    @Override protected void onDestroy(){generation++;worker.shutdownNow();password="";super.onDestroy();}
}

