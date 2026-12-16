package uk.co.avocardo;

import android.content.Context;
import android.os.SystemClock;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

/** Public release discovery and bounded credential-free asset retrieval. */
final class GitHubUpdates {
    static final String TOKEN="github_update_token";
    static final long CHECK_INTERVAL_MS=6L*60*60*1000;
    static final long RETRY_INTERVAL_MS=15L*60*1000, RATE_LIMIT_INTERVAL_MS=60L*60*1000;
    static final class CheckUnavailable extends java.io.IOException {
        final boolean rateLimited;
        CheckUnavailable(boolean rateLimited){super(rateLimited?"Update rate limited":"Update check unavailable");this.rateLimited=rateLimited;}
    }
    static final String CERT="033894eeefc607378ba064f39b33606b81a3f97776fe9e59f4e7c92b196d6ffe";
    private static final String API="https://api.github.com/repos/BazzForge/avocardo";
    static final String RELEASES="/releases?per_page=30";
    static final String MARKER="AVOCARDO-PUBLIC-VERIFIED-V1\n";
    static final String BETA_MARKER="AVOCARDO-BETA-VERIFIED-V1\n";
    private static final Pattern VERSION=Pattern.compile("(0|[1-9][0-9]{0,3})\\.(0|[1-9][0-9]{0,3})\\.(0|[1-9][0-9]{0,3})");
    private static final Pattern TAG=Pattern.compile("v([0-9.]+)");
    private static final Pattern BETA_TAG=Pattern.compile("v([0-9.]+)-beta");
    static final class Candidate {
        final String version,sha256,notes,source;
        final long code,asset,size;
        final boolean beta;
        Candidate(String version,long code,long asset,long size,String sha256,String source,String notes){
            this(version,code,asset,size,sha256,source,notes,false);
        }
        Candidate(String version,long code,long asset,long size,String sha256,String source,String notes,boolean beta){
            this.version=version;this.code=code;this.asset=asset;this.size=size;this.sha256=sha256;this.source=source;this.notes=notes;this.beta=beta;
        }
        String displayVersion(){return "v"+version+(beta?" Beta":"");}
    }
    
    static int compare(String a,String b){
        Matcher x=VERSION.matcher(a),y=VERSION.matcher(b);
        if(!x.matches()||!y.matches())throw new IllegalArgumentException("Invalid release version");
        for(int i=1;i<=3;i++){
            int c=Integer.compare(Integer.parseInt(x.group(i)),Integer.parseInt(y.group(i)));
            if(c!=0)return c;
        }
        return 0;
    }
    static boolean due(long now,long last){return due(now,last,CHECK_INTERVAL_MS);}
    static boolean due(long now,long last,long interval){return MonitoringPolicy.due(now,last,interval);}
    static long retryInterval(boolean successful,boolean rateLimited){return successful?CHECK_INTERVAL_MS:rateLimited?RATE_LIMIT_INTERVAL_MS:RETRY_INTERVAL_MS;}
    static boolean isRateLimited(int status,String remaining,String retryAfter){
        return status==429||status==403&&("0".equals(remaining)||(retryAfter!=null&&!retryAfter.trim().isEmpty()));
    }
    static boolean rateLimited(Exception failure){return failure instanceof CheckUnavailable&&((CheckUnavailable)failure).rateLimited;}
    static boolean hash(String value){return value!=null&&value.matches("[a-f0-9]{64}");}
    static Candidate check(String installed,long installedCode)throws Exception{return check(installed,installedCode,true);}
    static Candidate check(String installed,long installedCode,boolean includeNotes)throws Exception{
        return check(installed,installedCode,includeNotes,false);
    }
    static Candidate check(String installed,long installedCode,boolean includeNotes,boolean includeBeta)throws Exception{
        // Only the fixed public distribution repository is eligible.
        if(!Boolean.FALSE.equals(new JSONObject(json("")).opt("private")))throw new IllegalArgumentException("Public repository required");
        Candidate candidate=discover(installed,installedCode,new JSONArray(json(RELEASES)),includeBeta);
        if(candidate==null||!includeNotes)return candidate;
        // Notes are optional plain text from the exact verified release revision.
        try{
            JSONObject content=new JSONObject(json(notesPath(candidate.source)));
            if(!"file".equals(content.optString("type"))||!"base64".equals(content.optString("encoding"))||content.optLong("size",-1)<0||content.optLong("size")>32768)return candidate;
            String encoded=content.optString("content").replace("\n","").replace("\r","");
            if(encoded.length()>45000)return candidate;
            byte[] decoded=java.util.Base64.getDecoder().decode(encoded);
            if(decoded.length>32768||decoded.length!=content.optLong("size"))return candidate;
            String notes=releaseNotes(new String(decoded,StandardCharsets.UTF_8),candidate.version);
            if(!notes.isEmpty())return new Candidate(candidate.version,candidate.code,candidate.asset,candidate.size,candidate.sha256,candidate.source,notes,candidate.beta);
        }catch(Exception unavailable){/* Notes never change APK eligibility. */}
        return candidate;
    }
    static boolean channelMatches(boolean betaSelected,boolean candidateBeta){return betaSelected==candidateBeta;}
    static Candidate discover(String installed,long installedCode,JSONArray releases){
        return discover(installed,installedCode,releases,false);
    }
    static Candidate discover(String installed,long installedCode,JSONArray releases,boolean includeBeta){
        Candidate best=null;Set<String> ambiguous=new HashSet<>();
        Map<String,Candidate> candidates=new HashMap<>();
        for(int i=0;i<Math.min(30,releases.length());i++){
            JSONObject release=releases.optJSONObject(i);
            if(release==null)continue;
            try{
                // A channel is a selection, not permission to mix two release streams.
                // Never offer a stable APK while beta updates are selected.
                if(!channelMatches(includeBeta,release.optBoolean("prerelease",false)))continue;
                Candidate candidate=includeBeta?decodeBeta(installed,installedCode,release):decodeRelease(installed,installedCode,release);
                if(candidate==null)continue;
                String key=candidate.version+(candidate.beta?"-beta":"-stable");
                if(candidates.put(key,candidate)!=null)ambiguous.add(key);
            }catch(Exception ignored){/* Incomplete or malformed release is not eligible. */}
        }
        for(Candidate c:candidates.values()){
            if(ambiguous.contains(c.version+(c.beta?"-beta":"-stable")))continue;
            if(best==null||compare(c.version,best.version)>0)best=c;
        }
        return best;
    }
    private static Candidate decodeRelease(String installed,long installedCode,JSONObject release)throws Exception{
        Matcher match=TAG.matcher(release.optString("tag_name"));
        if(!match.matches()||!VERSION.matcher(match.group(1)).matches())return null;
        String version=match.group(1);
        if(compare(version,installed)<=0||!release.has("draft")||!release.has("prerelease")
            ||release.optBoolean("draft",true)||release.optBoolean("prerelease",true)||release.optLong("id",-1)<=0)return null;
        String body=release.optString("body");
        if(!body.startsWith(MARKER)||body.length()>8192)return null;
        JSONObject manifest=new JSONObject(body.substring(MARKER.length()));
        String source=manifest.optString("source_commit"),sha=manifest.optString("apk_sha256");
        long code=manifest.optLong("version_code",-1);
        if(!version.equals(manifest.optString("version"))||code<=installedCode||code>2100000000L
            ||!source.matches("[a-f0-9]{40}")||!source.equals(release.optString("target_commitish"))
            ||!CERT.equals(manifest.optString("signer_sha256"))||!hash(sha)
            ||!Boolean.TRUE.equals(manifest.opt("archive_readback_verified")))return null;
        JSONArray assets=release.getJSONArray("assets");
        if(assets.length()>30)return null;
        Map<String,JSONObject> byName=new HashMap<>();
        for(int i=0;i<assets.length();i++){
            JSONObject asset=assets.getJSONObject(i);
            if(byName.put(asset.optString("name"),asset)!=null)return null;
        }
        JSONObject digests=manifest.getJSONObject("assets");
        String apkName="AvoCARDo-v"+version+".apk";
        String[] required={apkName,"AvoCARDo-v"+version+"-source.zip","SHA256SUMS"};
        Set<Long> ids=new HashSet<>();
        for(String name:required){
            JSONObject asset=byName.get(name);
            if(asset==null||!"uploaded".equals(asset.optString("state"))||asset.optLong("size",0)<=0
                ||asset.optLong("id",-1)<=0||!ids.add(asset.optLong("id"))
                ||!hash(digests.optString(name))||!("sha256:"+digests.optString(name)).equals(asset.optString("digest")))return null;
        }
        JSONObject apk=byName.get(apkName);
        long size=apk.optLong("size");
        if(size>ApkReview.MAX_BYTES||!sha.equals(digests.optString(apkName)))return null;
        String notes=manifest.optString("notes","").trim();
        if(notes.length()>1500)notes=notes.substring(0,1500);
        return new Candidate(version,code,apk.optLong("id"),size,sha,source,notes);
    }
    private static Candidate decodeBeta(String installed,long installedCode,JSONObject release)throws Exception{
        Matcher match=BETA_TAG.matcher(release.optString("tag_name"));
        if(!match.matches()||!VERSION.matcher(match.group(1)).matches())return null;
        String version=match.group(1);
        if(compare(version,installed)<=0||!Boolean.FALSE.equals(release.opt("draft"))
            ||!Boolean.TRUE.equals(release.opt("prerelease"))||release.optLong("id",-1)<=0)return null;
        String body=release.optString("body");
        if(!body.startsWith(BETA_MARKER)||body.length()>8192)return null;
        // The beta controller writes one JSON manifest line, then human-readable notes.
        String manifestLine=body.substring(BETA_MARKER.length()).split("\\n",2)[0];
        JSONObject manifest=new JSONObject(manifestLine);
        String source=manifest.optString("source_commit"),sha=manifest.optString("apk_sha256");
        long code=manifest.optLong("version_code",-1);
        if(!"beta".equals(manifest.optString("channel"))||!version.equals(manifest.optString("version"))
            ||code<=installedCode||code>2100000000L||manifest.optLong("ci_run",0)<=0
            ||!source.matches("[a-f0-9]{40}")||!source.equals(release.optString("target_commitish"))
            ||!CERT.equals(manifest.optString("signer_sha256"))||!hash(sha)
            ||!Boolean.FALSE.equals(manifest.opt("device_deployment")))return null;
        JSONArray assets=release.getJSONArray("assets");
        if(assets.length()!=2)return null;
        Map<String,JSONObject> names=new HashMap<>();
        Set<Long> ids=new HashSet<>();
        for(int i=0;i<assets.length();i++){
            JSONObject asset=assets.getJSONObject(i);
            if(names.put(asset.optString("name"),asset)!=null||!"uploaded".equals(asset.optString("state"))
                ||asset.optLong("size",0)<=0||asset.optLong("id",0)<=0||!ids.add(asset.optLong("id")))return null;
        }
        JSONObject apk=names.get("AvoCARDo-v"+version+"-beta.apk"),sums=names.get("SHA256SUMS");
        if(apk==null||sums==null||apk.optLong("size")>ApkReview.MAX_BYTES||sums.optLong("size")>4096
            ||!("sha256:"+sha).equals(apk.optString("digest"))
            ||!sums.optString("digest").matches("sha256:[a-f0-9]{64}"))return null;
        return new Candidate(version,code,apk.optLong("id"),apk.optLong("size"),sha,source,
            "Experimental beta build. Device testing may uncover problems.",true);
    }
    private static HttpsURLConnection connect(URL url,String accept)throws Exception{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException("Update cancelled");
        HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(10000);
        c.setRequestMethod("GET");c.setRequestProperty("Accept",accept);c.setRequestProperty("Accept-Encoding","identity");
        c.setRequestProperty("User-Agent","AvoCARDo-public-updates");
        c.setRequestProperty("X-GitHub-Api-Version","2022-11-28");
        return c;
    }
    static final String NOTES_FILE="release-notes.json";
    private static final String NOTES_PREFIX="/contents/app/src/main/assets/"+NOTES_FILE+"?ref=";
    static String notesPath(String source){
        if(source==null||!source.matches("[a-f0-9]{40}"))throw new IllegalArgumentException("Invalid release revision");
        return NOTES_PREFIX+source;
    }
    static String releaseNotes(String json,String version){
        if(json==null||json.length()>32768||version==null||!VERSION.matcher(version).matches())return "";
        try{
            JSONArray entries=new JSONObject(json).optJSONArray(version);
            if(entries==null||entries.length()==0||entries.length()>20)return "";
            StringBuilder text=new StringBuilder();
            for(int i=0;i<entries.length();i++){
                Object raw=entries.get(i);if(!(raw instanceof String))return "";
                String line=((String)raw).trim();if(line.isEmpty()||line.length()>300||line.chars().anyMatch(c->c<32||c==127||c==0x202e||c==0x202d))return "";
                if(text.length()>0)text.append("\n\n");text.append("• ").append(line);
            }
            return text.length()<=3000?text.toString():"";
        }catch(Exception malformed){return "";}
    }
    static String installedNotes(Context context,String version){
        try(InputStream in=context.getAssets().open(NOTES_FILE);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] bytes=new byte[4096];for(int n;(n=in.read(bytes))!=-1;){if(out.size()+n>32768)return "";out.write(bytes,0,n);}
            return releaseNotes(new String(out.toByteArray(),StandardCharsets.UTF_8),version);
        }catch(Exception unavailable){return "";}
    }
    private static String json(String path)throws Exception{
        if(!path.isEmpty()&&!RELEASES.equals(path)&&!(path.startsWith(NOTES_PREFIX)&&path.substring(NOTES_PREFIX.length()).matches("[a-f0-9]{40}")))throw new IllegalArgumentException("Unexpected update endpoint");
        HttpsURLConnection c=connect(new URL(API+path),"application/vnd.github+json");
        long deadline=SystemClock.elapsedRealtime()+30000;
        try{
            int status=c.getResponseCode();
            if(status!=200)throw new CheckUnavailable(isRateLimited(status,c.getHeaderField("X-RateLimit-Remaining"),c.getHeaderField("Retry-After")));
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192];
                for(int n;(n=in.read(buf))!=-1;){
                    if(Thread.currentThread().isInterrupted()||SystemClock.elapsedRealtime()>deadline||out.size()+n>2*1024*1024)throw new java.io.IOException("Update response unavailable");
                    out.write(buf,0,n);
                }
                return new String(out.toByteArray(),StandardCharsets.UTF_8);
            }
        }finally{c.disconnect();}
    }
    static boolean allowedRedirect(String raw){
        try{
            URI u=new URI(raw);
            return "https".equals(u.getScheme())&&u.getUserInfo()==null&&u.getFragment()==null
                &&(u.getPort()==-1||u.getPort()==443)
                &&("release-assets.githubusercontent.com".equals(u.getHost())||"objects.githubusercontent.com".equals(u.getHost()));
        }catch(Exception e){return false;}
    }
    static boolean validDownload(long bytes,String actual,Candidate c){return bytes==c.size&&bytes>0&&bytes<=ApkReview.MAX_BYTES&&c.sha256.equals(actual);}
    static File download(Context context,Candidate candidate)throws Exception{
        if(candidate.asset<=0||!hash(candidate.sha256)
            ||candidate.size<=0||candidate.size>ApkReview.MAX_BYTES)throw new IllegalArgumentException("Public update unavailable");
        File dir=new File(context.getCacheDir(),"verified-updates");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new java.io.IOException("Update directory unavailable");
        File[] old=dir.listFiles();
        if(old!=null)for(File f:old)if(f.getName().startsWith("avocardo-")&&System.currentTimeMillis()-f.lastModified()>86400000L)f.delete();
        File file=File.createTempFile("avocardo-",".apk",dir);
        boolean complete=false;HttpsURLConnection c=null;
        long deadline=SystemClock.elapsedRealtime()+120000;
        try{
            URL url=new URL(API+"/releases/assets/"+candidate.asset);
            for(int redirects=0;;redirects++){
                if(redirects>3)throw new java.io.IOException("Too many redirects");
                c=connect(url,"application/octet-stream");
                int status=c.getResponseCode();
                if(status==200)break;
                String location=c.getHeaderField("Location");
                c.disconnect();c=null;
                if(status!=302||!allowedRedirect(location))throw new java.io.IOException("Untrusted update redirect");
                url=new URL(location); // Only approved HTTPS asset storage.
            }
            MessageDigest digest=MessageDigest.getInstance("SHA-256");long total=0;
            try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(file)){
                byte[] buf=new byte[32768];
                for(int n;(n=in.read(buf))!=-1;){
                    if(Thread.currentThread().isInterrupted()||SystemClock.elapsedRealtime()>deadline)throw new InterruptedException("Update cancelled or timed out");
                    total+=n;if(total>candidate.size||total>ApkReview.MAX_BYTES)throw new java.io.IOException("Unexpected APK size");
                    digest.update(buf,0,n);out.write(buf,0,n);
                }
                out.getFD().sync();
            }
            if(!validDownload(total,ApkReview.hex(digest.digest()),candidate))throw new java.io.IOException("APK checksum mismatch");
            ApkReview.verifyUpdate(context,file,candidate.version,candidate.code,CERT);
            if(Thread.currentThread().isInterrupted())throw new InterruptedException("Update cancelled");
            complete=true;return file;
        }finally{if(c!=null)c.disconnect();if(!complete)file.delete();}
    }
}
