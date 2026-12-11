package uk.co.avocardo;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONObject;

/** Short-lived one-use setup secret. No logging, redirects, or plaintext transport. */
final class SetupPairing {
    private SetupPairing(){}
    private static final String PREFIX="AVOCARDO-SETUP-1:";
    static String[] parse(String payload)throws Exception{
        if(payload==null||payload.length()>2048||!payload.startsWith(PREFIX))throw new IllegalArgumentException();
        String encoded=payload.substring(PREFIX.length());
        if(!encoded.matches("[A-Za-z0-9_-]+"))throw new IllegalArgumentException();
        JSONObject data=new JSONObject(new String(java.util.Base64.getUrlDecoder().decode(encoded),StandardCharsets.UTF_8));
        if(data.length()!=3||!data.has("origin")||!data.has("entry")||!data.has("secret"))throw new IllegalArgumentException();
        String base=HouseholdHistory.origin(data.getString("origin")).toASCIIString();
        String entry=data.getString("entry"),secret=data.getString("secret");
        if(!HouseholdHistory.validEntry(entry)||!HouseholdHistory.validToken(secret))throw new IllegalArgumentException();
        return new String[]{base,entry,secret};
    }
    static JSONObject exchange(String[] code)throws Exception{
        String base=HouseholdHistory.origin(code[0]).toASCIIString();
        if(!HouseholdHistory.validEntry(code[1])||!HouseholdHistory.validToken(code[2]))throw new IllegalArgumentException();
        HttpsURLConnection connection=(HttpsURLConnection)new URL(base+"/api/avocardo_history/v1/"+code[1]+"/setup").openConnection();
        try{
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(5000);connection.setReadTimeout(6000);
            connection.setInstanceFollowRedirects(false);connection.setUseCaches(false);
            connection.setRequestProperty("Authorization","Bearer "+code[2]);
            connection.setRequestProperty("Accept","application/json");
            if(connection.getResponseCode()!=200||connection.getContentLengthLong()>8192)throw new java.io.IOException("Setup unavailable");
            try(InputStream in=connection.getInputStream()){
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                byte[] buf=new byte[1024];
                for(int n;(n=in.read(buf))!=-1;){
                    if(out.size()+n>8192||Thread.currentThread().isInterrupted())throw new java.io.IOException("Setup unavailable");
                    out.write(buf,0,n);
                }
                return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            }
        }finally{connection.disconnect();}
    }
}
