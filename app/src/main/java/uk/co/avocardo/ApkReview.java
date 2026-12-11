package uk.co.avocardo;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Set;

/** Preliminary local inspection, never an installer or a release approval. */
final class ApkReview {
    static final long MAX_BYTES=32L*1024*1024;
    static final class Result {
        final String version,sha256,status;
        Result(String version,String sha256,String status){this.version=version;this.sha256=sha256;this.status=status;}
    }
    static String hex(byte[] value){
        char[] out=new char[value.length*2];String alphabet="0123456789abcdef";
        for(int i=0;i<value.length;i++){int b=value[i]&255;out[i*2]=alphabet.charAt(b>>>4);out[i*2+1]=alphabet.charAt(b&15);}
        return new String(out);
    }
    @SuppressWarnings("deprecation")
    private static int flags(){return Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;}
    @SuppressWarnings("deprecation")
    private static long code(PackageInfo info){return Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;}
    @SuppressWarnings("deprecation")
    private static Set<String> signers(PackageInfo info)throws Exception{
        Signature[] values=Build.VERSION.SDK_INT>=28?
            (info.signingInfo==null?null:info.signingInfo.getApkContentsSigners()):info.signatures;
        if(values==null||values.length==0)throw new IllegalArgumentException("Missing signer");
        Set<String> result=new HashSet<>();
        for(Signature s:values)result.add(hex(MessageDigest.getInstance("SHA-256").digest(s.toByteArray())));
        return result;
    }
    /** Fail closed if Android cannot inspect the actual downloaded signing identity. */
    static void verifyUpdate(Context context,File apk,String version,long versionCode,String expectedCert)throws Exception{
        PackageManager pm=context.getPackageManager();
        PackageInfo installed=pm.getPackageInfo(context.getPackageName(),flags());
        PackageInfo candidate=pm.getPackageArchiveInfo(apk.getAbsolutePath(),flags());
        Set<String> expected=java.util.Collections.singleton(expectedCert);
        if(candidate==null||candidate.applicationInfo==null||!context.getPackageName().equals(candidate.packageName)
            ||!version.equals(candidate.versionName)||code(candidate)!=versionCode||code(candidate)<=code(installed)
            ||candidate.applicationInfo.minSdkVersion>Build.VERSION.SDK_INT
            ||(candidate.applicationInfo.flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0
            ||!expected.equals(signers(installed))||!expected.equals(signers(candidate)))
            throw new IllegalArgumentException("APK identity, version or compatibility verification failed");
    }
    static String classify(long installed,long candidate,boolean samePackage,boolean sameSigner,boolean compatible){
        if(!samePackage)return "Wrong application";
        if(!sameSigner)return "Signing identity differs";
        if(!compatible)return "Requires a newer Android version";
        if(candidate<installed)return "Older version — do not downgrade";
        if(candidate==installed)return "Same version code";
        return "Newer version — review before installing";
    }
    /** Require a bounded regular descriptor, not an unbounded pipe or socket.
     * Android's local-only picker hint alone cannot enforce this. */
    static long validateDescriptor(android.os.ParcelFileDescriptor descriptor)throws Exception{
        android.system.StructStat info=android.system.Os.fstat(descriptor.getFileDescriptor());
        if(!android.system.OsConstants.S_ISREG(info.st_mode)||info.st_size<=0||info.st_size>MAX_BYTES)
            throw new IllegalArgumentException("Select a regular local APK under 32 MiB");
        return info.st_size;
    }
    private static final java.util.concurrent.atomic.AtomicBoolean ACTIVE=new java.util.concurrent.atomic.AtomicBoolean();
    static Result inspect(Context context,InputStream input)throws Exception{
        if(!ACTIVE.compareAndSet(false,true))throw new IllegalStateException("APK review already active");
        try{return inspectOne(context,input);}
        finally{ACTIVE.set(false);}
    }
    private static Result inspectOne(Context context,InputStream input)throws Exception{
        if(input==null||Thread.currentThread().isInterrupted())throw new IllegalArgumentException("File unavailable or cancelled");
        File file=File.createTempFile("apk-review-",".apk",context.getCacheDir());
        try{
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            long size=0;byte[] buffer=new byte[32768];
            try(FileOutputStream out=new FileOutputStream(file)){
                for(int n;(n=input.read(buffer))!=-1;){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                    if(n==0){int b=input.read();if(b==-1)break;buffer[0]=(byte)b;n=1;}
                    size+=n;if(size>MAX_BYTES)throw new IllegalArgumentException("APK exceeds 32 MiB");
                    out.write(buffer,0,n);digest.update(buffer,0,n);
                }
            }
            if(size==0||Thread.currentThread().isInterrupted())throw new IllegalArgumentException("Empty or cancelled");
            PackageManager pm=context.getPackageManager();
            PackageInfo installed=pm.getPackageInfo(context.getPackageName(),flags());
            PackageInfo candidate=pm.getPackageArchiveInfo(file.getAbsolutePath(),flags());
            if(candidate==null||candidate.applicationInfo==null)throw new IllegalArgumentException("Not a readable APK");
            boolean samePackage=context.getPackageName().equals(candidate.packageName);
            // Some Android versions omit archive signingInfo even for a signed APK.
            // Never downgrade to a legacy certificate lookup on API 28+ or infer trust.
            boolean signerKnown=false,sameSigner=false;
            if(samePackage){
                try{sameSigner=signers(installed).equals(signers(candidate));signerKnown=true;}
                catch(IllegalArgumentException missing){/* Explicitly inconclusive below. */}
            }
            if(Thread.currentThread().isInterrupted())throw new InterruptedException();
            String version=candidate.versionName;
            if(version==null||!version.matches("[0-9A-Za-z._+-]{1,48}"))version="Unrecognised";
            return new Result(version+" (code "+code(candidate)+")",hex(digest.digest()),
                samePackage&&!signerKnown?"Signing identity unavailable — verify trusted checksum; no compatibility decision":
                classify(code(installed),code(candidate),samePackage,sameSigner,candidate.applicationInfo.minSdkVersion<=Build.VERSION.SDK_INT));
        }finally{file.delete();}
    }
}
