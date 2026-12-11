package uk.co.avocardo;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

final class HouseholdHistory {
    static final String ORIGIN="history_read_origin", ENTRY="history_read_entry", TOKEN="history_read_token";
    private static final int MAX_RESPONSE=1024*1024;

    private HouseholdHistory(){}

    static URI origin(String text)throws Exception{
        URI value=new URI(text);
        if(!"https".equals(value.getScheme())||value.getHost()==null||value.getUserInfo()!=null
            ||value.getQuery()!=null||value.getFragment()!=null
            ||(value.getPort()!=-1&&(value.getPort()<1||value.getPort()>65535))
            ||(!value.getPath().isEmpty()&&!"/".equals(value.getPath())))
            throw new IllegalArgumentException("An HTTPS origin is required");
        return new URI("https",null,value.getHost(),value.getPort(),null,null,null);
    }

    static boolean validEntry(String value){return value.matches("[A-Za-z0-9_-]{1,64}");}
    static boolean validToken(String value){return value.matches("[a-f0-9]{64}");}

    // Dedicated History pairing format; never interpret general settings QR payloads.
    static String[] parsePairing(String payload)throws Exception{
        if(payload==null||payload.length()>2048||!payload.startsWith("AVOCARDO-HISTORY-1:"))
            throw new IllegalArgumentException("Invalid History pairing code");
        String encoded=payload.substring("AVOCARDO-HISTORY-1:".length());
        if(!encoded.matches("[A-Za-z0-9_-]+"))
            throw new IllegalArgumentException("Invalid History pairing code");
        byte[] decoded=java.util.Base64.getUrlDecoder().decode(encoded);
        JSONObject data=new JSONObject(new String(decoded,StandardCharsets.UTF_8));
        if(data.length()!=3||!data.has("origin")||!data.has("entry")||!data.has("token"))
            throw new IllegalArgumentException("Invalid History pairing fields");
        String base=origin(data.getString("origin")).toASCIIString();
        String entry=data.getString("entry"),token=data.getString("token");
        if(!validEntry(entry)||!validToken(token))
            throw new IllegalArgumentException("Invalid History pairing credentials");
        return new String[]{base,entry,token};
    }

    static URL endpoint(String base,String entry,Map<String,String> query)throws Exception{
        if(!validEntry(entry))throw new IllegalArgumentException("Invalid entry ID");
        StringBuilder target=new StringBuilder(origin(base).toASCIIString())
            .append("/api/avocardo_history/v1/").append(entry).append("/overview");
        char separator='?';
        for(Map.Entry<String,String> item:query.entrySet()){
            target.append(separator).append(URLEncoder.encode(item.getKey(),"UTF-8")).append('=')
                .append(URLEncoder.encode(item.getValue(),"UTF-8"));
            separator='&';
        }
        return new URL(target.toString());
    }

    static JSONObject read(String base,String entry,String token,Map<String,String> query)throws Exception{
        if(!validToken(token))throw new IllegalArgumentException("Invalid History access token");
        HttpsURLConnection connection=(HttpsURLConnection)endpoint(base,entry,query).openConnection();
        try{
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(6000);
            connection.setUseCaches(false);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept","application/json");
            connection.setRequestProperty("Authorization","Bearer "+token);
            if(connection.getResponseCode()!=200)throw new IOException("Household history unavailable");
            if(connection.getContentLengthLong()>MAX_RESPONSE)throw new IOException("History response is too large");
            try(InputStream in=connection.getInputStream()){
                ByteArrayOutputStream body=new ByteArrayOutputStream();
                byte[] buffer=new byte[4096];
                for(int n;(n=in.read(buffer))!=-1;){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                    if(body.size()+n>MAX_RESPONSE)throw new IOException("History response is too large");
                    body.write(buffer,0,n);
                }
                JSONObject result=new JSONObject(new String(body.toByteArray(),StandardCharsets.UTF_8));
                if(!"household".equals(result.optString("scope"))||result.optJSONObject("daily")==null
                    ||result.optJSONObject("breakdowns")==null||result.optJSONArray("recent")==null)
                    throw new IOException("Invalid household history response");
                return result;
            }
        }finally{connection.disconnect();}
    }
}
