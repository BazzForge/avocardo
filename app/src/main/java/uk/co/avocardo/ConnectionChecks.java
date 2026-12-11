package uk.co.avocardo;

import java.net.URI;
import java.net.URL;
import java.net.HttpURLConnection;
import java.util.UUID;
import javax.net.ssl.HttpsURLConnection;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

/** Explicit, read-only connection probes. Never sends viewing titles or logs secrets. */
final class ConnectionChecks {
    private ConnectionChecks(){}
    static final class Result {
        final boolean ok; final String message;
        Result(boolean ok,String message){this.ok=ok;this.message=message;}
    }
    private static Result ok(String s){return new Result(true,s);}
    private static Result no(String s){return new Result(false,s);}
    static boolean validBroker(String raw){
        try{
            URI u=new URI(raw);
            return ("ssl".equals(u.getScheme())||"tcp".equals(u.getScheme()))&&u.getHost()!=null&&u.getUserInfo()==null&&u.getPort()>0&&u.getPort()<=65535&&u.getQuery()==null&&u.getFragment()==null&&(u.getPath()==null||u.getPath().isEmpty());
        }catch(Exception e){return false;}
    }
    static Result mqtt(String uri,String user,String pass){
        if(!validBroker(uri))return no("Enter a valid tcp:// or ssl:// broker URI with port.");
        MqttClient client=null;
        try{
            // Independent short-lived client ID: never disconnect the real AvoCARDo session.
            String id="mbtest_"+UUID.randomUUID().toString().replace("-","").substring(0,15);
            client=new MqttClient(uri,id,new MemoryPersistence());client.setTimeToWait(7000);
            MqttConnectOptions opts=new MqttConnectOptions();opts.setCleanSession(true);opts.setConnectionTimeout(5);opts.setKeepAliveInterval(10);opts.setAutomaticReconnect(false);
            if(!user.isEmpty()){opts.setUserName(user);opts.setPassword(pass.toCharArray());}
            if(uri.startsWith("ssl://"))opts.setHttpsHostnameVerificationEnabled(true);
            client.connect(opts);
            return ok("Broker accepted the test connection. Publish permissions and HA discovery are not tested.");
        }catch(MqttException e){
            int code=e.getReasonCode();
            if(code==4||code==5)return no("Broker refused authentication or authorization (MQTT "+code+").");
            if(code==2)return no("Broker rejected the temporary test client ID. Check its client-ID policy.");
            return no("MQTT connection failed (code "+code+"). Check address, network, TLS and credentials.");
        }catch(Exception e){return no("MQTT connection failed. Check address, network, TLS and credentials.");}
        finally{if(client!=null){try{if(client.isConnected())client.disconnect(1000);}catch(Exception ignored){}try{client.close();}catch(Exception ignored){}}}
    }
    private static Result https(String address,String header,String value,String success){
        HttpURLConnection c=null;
        try{
            URL url=new URL(address);
            if(!"https".equals(url.getProtocol()))return no("HTTPS is required.");
            c=(HttpsURLConnection)url.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(5000);c.setReadTimeout(6000);
            c.setRequestMethod("GET");c.setRequestProperty("Accept","application/json, application/xml");c.setRequestProperty("User-Agent","AvoCARDo/0.2.68");
            if(header!=null)c.setRequestProperty(header,value);
            int status=c.getResponseCode();
            if(status>=200&&status<300)return ok(success+" (HTTP "+status+").");
            if(status==401||status==403)return no("Access refused (HTTP "+status+"). Check credentials, API restrictions or quota.");
            if(status==429)return no("Rate limit or quota reached (HTTP 429).");
            if(status>=300&&status<400)return no("Redirect refused (HTTP "+status+"). Check configured endpoint.");
            return no("Service returned HTTP "+status+".");
        }catch(java.net.SocketTimeoutException e){return no("Connection timed out.");}
        catch(javax.net.ssl.SSLException e){return no("TLS certificate or handshake verification failed.");}
        catch(java.net.UnknownHostException e){return no("Host could not be resolved.");}
        catch(Exception e){return no("Connection failed. Check network and configuration.");}
        finally{if(c!=null)c.disconnect();}
    }
    static Result tmdb(String token){
        if(token.isEmpty())return no("Enter your TMDB key or read access token first.");
        if(token.matches("[a-fA-F0-9]{32}"))return https("https://api.themoviedb.org/3/configuration?api_key="+token,null,null,"TMDB configuration request accepted");
        if(!token.matches("[A-Za-z0-9._~-]{20,4096}"))return no("Token format not recognized.");
        return https("https://api.themoviedb.org/3/configuration","Authorization","Bearer "+token,"TMDB configuration request accepted");
    }
    static Result tvmaze(){return https("https://api.tvmaze.com/shows/1",null,null,"TVmaze reachable");}
    static Result youtube(String key){
        if(!YoutubeLookup.externalLookupsAllowed())return no("External YouTube requests are paused in this release candidate.");
        if(!key.matches("[A-Za-z0-9_-]{20,200}"))return no("Enter a valid YouTube Data API key first.");
        return https("https://www.googleapis.com/youtube/v3/videos?part=id&id=dQw4w9WgXcQ","X-Goog-Api-Key",key,"YouTube Data API request accepted");
    }
    static Result plex(String origin,String token){
        if(!MetadataEnricher.validPlexUrl(origin)||token.isEmpty())return no("Enter an HTTPS Plex server origin and token.");
        if(token.length()>8192||token.indexOf('\r')>=0||token.indexOf('\n')>=0)return no("Invalid Plex token format.");
        return https(origin.replaceFirst("/$","")+"/library/sections","X-Plex-Token",token,"Plex library endpoint reachable");
    }
}
