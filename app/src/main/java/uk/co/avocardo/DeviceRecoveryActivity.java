package uk.co.avocardo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

/** Explicit recovery only; never save a capability or change broker credentials. */
public final class DeviceRecoveryActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private SecureSettings prefs;
    private EditText origin,code;
    private TextView status;
    private LinearLayout results;
    private Button load;
    private boolean busy;
    private String base="",ticket="";
    private int generation;

    @Override protected void attachBaseContext(Context context){super.attachBaseContext(Appearance.context(context));}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private TextView text(LinearLayout parent,String message,int size){
        TextView t=new TextView(this);t.setText(message);t.setTextSize(size);
        t.setTextColor(Appearance.foreground(this));t.setPadding(0,dp(6),0,dp(6));parent.addView(t);return t;
    }
    private Button button(LinearLayout parent,String label,Runnable action){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setMinHeight(dp(48));
        b.setOnClickListener(v->action.run());parent.addView(b);return b;
    }
    private EditText field(LinearLayout parent,String label,boolean secret){
        text(parent,label,14);EditText e=new EditText(this);
        e.setSingleLine(true);e.setSaveEnabled(false);
        e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        e.setImeOptions(e.getImeOptions()|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        e.setInputType(InputType.TYPE_CLASS_TEXT|(secret?InputType.TYPE_TEXT_VARIATION_PASSWORD:InputType.TYPE_TEXT_VARIATION_URI)|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        parent.addView(e);return e;
    }
    @Override protected void onCreate(Bundle state){
        setTheme(Appearance.theme(this));super.onCreate(state);
        prefs=SecureSettings.open(this);
        ScreenshotPolicy.apply(this,getWindow(),true);
        ScrollView scroll=VisibleScrollbars.create(this);scroll.setFillViewport(true);
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(24),dp(24),dp(24),dp(32));scroll.addView(layout);setContentView(scroll);
        if(android.os.Build.VERSION.SDK_INT>=35)layout.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());
            v.setPadding(dp(24)+bars.left,dp(24)+bars.top,dp(24)+bars.right,dp(32)+bars.bottom);return insets;
        });
        text(layout,"Recover existing device",26);
        text(layout,"On your trusted Home Assistant, open AvoCARDo History → dashboard settings → Recover device. An administrator selects retired devices and creates a three-minute, one-use recovery code.",16);
        text(layout,"Turn MQTT and offline recording off on this installation first. Retire the old installation and revoke its broker access. Recovery preserves the old Home Assistant identity, not its queued offline records.",14);
        origin=field(layout,"Home Assistant HTTPS address",false);origin.setHint("https://home.example");
        code=field(layout,"Administrator recovery code",true);
        status=text(layout,"",14);load=button(layout,"Find existing devices",this::find);
        results=new LinearLayout(this);results.setOrientation(LinearLayout.VERTICAL);layout.addView(results);
        button(layout,"Cancel",this::finish);
    }
    static boolean eligible(Context context,SharedPreferences prefs){
        synchronized(prefs){
            if(prefs.getBoolean("mqtt_enabled",false)||prefs.getBoolean("offline_journal_enabled",false))return false;
            try(OfflineJournal journal=new OfflineJournal(context)){return journal.canChangeIdentity();}
            catch(Exception unavailable){return false;}
        }
    }
    static boolean saveIdentity(Context context,SharedPreferences prefs,String id,String name){
        synchronized(prefs){
            if(!MqttBridge.validDeviceId(id)||name==null||name.isEmpty()||name.length()>160||!eligible(context,prefs))return false;
            return prefs.edit().putString("device_id",id).putString("device_name",name)
                .putBoolean("mqtt_enabled",false).putBoolean("offline_journal_enabled",false).commit();
        }
    }
    static boolean validCode(String value){return value!=null&&value.matches("[0-9a-f]{64}");}
    private static JSONObject request(String base,String token,JSONObject data)throws Exception{
        if(!validCode(token))throw new IllegalArgumentException();
        URL url=new URL(HouseholdHistory.origin(base).toASCIIString()+"/api/avocardo_history/v1/device_recovery");
        HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
        try{
            c.setRequestMethod("POST");c.setDoOutput(true);c.setConnectTimeout(5000);c.setReadTimeout(6000);
            c.setInstanceFollowRedirects(false);c.setUseCaches(false);
            c.setRequestProperty("Cache-Control","no-store");c.setRequestProperty("Content-Type","application/json");
            c.setRequestProperty("Accept","application/json");c.setRequestProperty("Authorization","Bearer "+token);
            byte[] raw=data.toString().getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(raw.length);
            try(java.io.OutputStream out=c.getOutputStream()){out.write(raw);}
            if(c.getResponseCode()!=200||c.getContentLengthLong()>65536)throw new java.io.IOException("Recovery unavailable");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buffer=new byte[4096];
                for(int n;(n=in.read(buffer))!=-1;){
                    if(out.size()+n>65536||Thread.currentThread().isInterrupted())throw new java.io.IOException("Recovery unavailable");
                    out.write(buffer,0,n);
                }
                return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{c.disconnect();}
    }
    private void setBusy(boolean value){
        busy=value;load.setEnabled(!value);origin.setEnabled(!value);code.setEnabled(!value);
        for(int i=0;i<results.getChildCount();i++)results.getChildAt(i).setEnabled(!value);
    }
    private boolean current(int attempt){return attempt==generation&&!isFinishing()&&!isDestroyed();}
    private void find(){
        if(busy)return;
        results.removeAllViews();base="";ticket="";
        if(!prefs.ready()||!eligible(this,prefs)){status.setText("Turn off MQTT and offline recording. Existing journal enrollment or queued records must be reconciled first.");return;}
        final String address,token;
        try{address=HouseholdHistory.origin(origin.getText().toString().trim()).toASCIIString();token=code.getText().toString().trim();
            if(!validCode(token))throw new IllegalArgumentException();}
        catch(Exception invalid){status.setText("Enter a trusted HTTPS address and the exact recovery code.");return;}
        final int attempt=++generation;setBusy(true);status.setText("Checking approved devices…");
        worker.execute(()->{
            JSONArray devices=null;
            try{devices=request(address,token,new JSONObject().put("action","list")).getJSONArray("devices");
                if(devices.length()>64)devices=null;}catch(Exception ignored){}
            final JSONArray list=devices;
            runOnUiThread(()->{
                if(!current(attempt))return;
                setBusy(false);
                if(list==null){status.setText("Code expired, refused or connection unavailable. Ask your administrator for a new code.");return;}
                base=address;ticket=token;code.getText().clear();status.setText("Choose the identity to recover.");
                int count=0;
                for(int i=0;i<list.length();i++){
                    JSONObject d=list.optJSONObject(i);if(d==null)continue;
                    String id=d.optString("id"),name=d.optString("name");
                    if(!MqttBridge.validDeviceId(id)||name.isEmpty()||name.length()>160||!"available".equals(d.optString("status")))continue;
                    button(results,name+"\n"+id,()->confirm(id,name));count++;
                }
                if(count==0)status.setText("No approved identity is currently available. Check the old device and offline history in Home Assistant.");
            });
        });
    }
    private void confirm(String id,String name){
        if(busy||ticket.isEmpty())return;
        new AlertDialog.Builder(this).setTitle("Recover "+name+"?")
            .setMessage("Use this identity only for the retired installation. Existing local history is not deleted or merged. Use the same household broker, check settings, then enable MQTT manually.")
            .setNegativeButton("Cancel",null).setPositiveButton("Recover",(d,w)->claim(id)).show();
    }
    private void claim(String id){
        if(busy||ticket.isEmpty()||!eligible(this,prefs))return;
        final String address=base,token=ticket;ticket="";base="";
        final int attempt=++generation;setBusy(true);status.setText("Confirming identity with Home Assistant…");
        worker.execute(()->{
            JSONObject device=null;
            try{device=request(address,token,new JSONObject().put("action","claim").put("id",id)).getJSONObject("device");}
            catch(Exception ignored){}
            final JSONObject recovered=device;
            runOnUiThread(()->{
                if(!current(attempt))return;
                results.removeAllViews();setBusy(false);
                if(recovered==null||!id.equals(recovered.optString("id"))||!"available".equals(recovered.optString("status"))||
                    !saveIdentity(this,prefs,id,recovered.optString("name"))){
                    status.setText("Recovery refused or not saved. Request a new administrator code. MQTT remains off if it was off before.");return;
                }
                setResult(RESULT_OK);new AlertDialog.Builder(this).setTitle("Device identity recovered")
                    .setMessage("Your device name and MQTT ID were saved. Review the original household broker settings before enabling MQTT.")
                    .setPositiveButton("Done",(d,w)->finish()).setOnCancelListener(d->finish()).show();
            });
        });
    }
    @Override protected void onDestroy(){
        generation++;ticket="";base="";if(code!=null)code.getText().clear();worker.shutdownNow();super.onDestroy();
    }
}
