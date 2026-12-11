package uk.co.avocardo;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.WindowManager;
import com.journeyapps.barcodescanner.CaptureManager;
import com.journeyapps.barcodescanner.DecoratedBarcodeView;

/** Isolate scanner lifecycle failures; never log scanned pairing secrets. */
public final class PairingScanActivity extends Activity {
    private CaptureManager capture;
    private DecoratedBarcodeView scanner;
    private boolean failed;
    private void fail(Throwable error){
        if(failed)return;
        failed=true;
        // Allow only a Java class descriptor, never a payload, URI or raw exception message.
        String detail=error.getClass().getSimpleName();
        for(Throwable cause=error;cause!=null;cause=cause.getCause()){
            if(cause instanceof NoClassDefFoundError||cause instanceof ClassNotFoundException){
                String message=cause.getMessage();
                if(message!=null){
                    java.util.regex.Matcher missing=java.util.regex.Pattern.compile("L(?:[A-Za-z0-9_$]+/)+[A-Za-z0-9_$]+;").matcher(message);
                    if(missing.find()){detail+=" ("+missing.group()+")";break;}
                    if(message.matches("(?:[A-Za-z0-9_$]+[./])+[A-Za-z0-9_$]+")){detail+=" ("+message+")";break;}
                }
            }
            if(cause.getCause()==cause)break;
        }
        setResult(RESULT_CANCELED,new Intent().putExtra("MB_SCAN_ERROR",detail));
        finish();
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        ScreenshotPolicy.apply(this,getWindow(),true);
        try{
            setContentView(com.google.zxing.client.android.R.layout.zxing_capture);
            scanner=findViewById(com.google.zxing.client.android.R.id.zxing_barcode_scanner);
            if(scanner==null)throw new IllegalStateException("Scanner layout unavailable");
            capture=new CaptureManager(this,scanner);
            capture.initializeFromIntent(getIntent(),saved);
            capture.decode();
        }catch(RuntimeException|LinkageError e){fail(e);}
    }
    @Override protected void onResume(){
        super.onResume();
        if(!failed&&capture!=null)try{capture.onResume();}catch(RuntimeException|LinkageError e){fail(e);}
    }
    @Override protected void onPause(){
        super.onPause();
        if(capture!=null)try{capture.onPause();}catch(RuntimeException|LinkageError e){fail(e);}
    }
    @Override protected void onDestroy(){
        if(capture!=null)try{capture.onDestroy();}catch(RuntimeException|LinkageError ignored){}
        super.onDestroy();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        if(!failed&&capture!=null)try{capture.onSaveInstanceState(out);}catch(RuntimeException|LinkageError e){fail(e);}
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){
        super.onRequestPermissionsResult(request,permissions,results);
        if(!failed&&capture!=null)try{capture.onRequestPermissionsResult(request,permissions,results);}catch(RuntimeException|LinkageError e){fail(e);}
    }
    @Override public boolean onKeyDown(int key,KeyEvent event){
        try{return (!failed&&scanner!=null&&scanner.onKeyDown(key,event))||super.onKeyDown(key,event);}
        catch(RuntimeException|LinkageError e){fail(e);return true;}
    }
}
