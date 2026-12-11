package uk.co.avocardo;

import android.content.SharedPreferences;
import org.json.JSONObject;
import java.util.Locale;

/** Portable settings only; never OS permissions, observations, caches or provider keys in logs. */
final class TivimateBackup {
    static final String[] BOOL={"tivimate_reader_enabled","tivimate_vod_reader_enabled","tivimate_vod_hidden_estimate","tivimate_vod_metadata_enabled","tivimate_hidden_bar_estimate","tivimate_guide_enabled","tivimate_display_uk_time","tivimate_logo_links_enabled","tivimate_public_catalogue_enabled"};
    static final boolean[] DEFAULT={false,true,true,true,false,false,false,false,false};
    static final String[] INT={"tivimate_vod_estimate_minutes","tivimate_guide_alias_slot"};
    static final int[] INT_DEFAULT={30,1};
    static final String[] STR={"tivimate_import_slot_text","tivimate_import_region","tivimate_guide_alias","tivimate_guide_channel_id","tivimate_alias_slot_text","tivimate_public_logo_host"};
    static final String[] STR_DEFAULT={"1","","","","1",""};
    static final String[] EPG={"epg_source_url","epg_refresh_hours","epg_guide_slot","epg_guide_region","epg_auto_requested"};
    static String[] keys(){
        String[] out=new String[BOOL.length+INT.length+STR.length];
        System.arraycopy(BOOL,0,out,0,BOOL.length);System.arraycopy(INT,0,out,BOOL.length,INT.length);System.arraycopy(STR,0,out,BOOL.length+INT.length,STR.length);return out;
    }
    static void snapshot(SharedPreferences p,JSONObject out)throws Exception{
        for(int i=0;i<BOOL.length;i++)out.put(BOOL[i],p.getBoolean(BOOL[i],DEFAULT[i]));
        for(int i=0;i<INT.length;i++)out.put(INT[i],p.getInt(INT[i],INT_DEFAULT[i]));
        for(int i=0;i<STR.length;i++)out.put(STR[i],p.getString(STR[i],STR_DEFAULT[i]));
    }
    static int integer(JSONObject j,String key,int min,int max)throws Exception{
        Object value=j.get(key);
        if(!(value instanceof Integer)&&!(value instanceof Long))throw new SettingsBackup.InvalidBackupException("Invalid numeric setting");
        long n=((Number)value).longValue();if(n<min||n>max)throw new SettingsBackup.InvalidBackupException("Invalid numeric range");return (int)n;
    }
    static String string(JSONObject j,String key,int max)throws Exception{
        Object value=j.get(key);
        if(!(value instanceof String)||((String)value).length()>max||((String)value).matches("(?s).*[\\p{Cntrl}].*"))throw new SettingsBackup.InvalidBackupException("Invalid text setting");
        return (String)value;
    }
    static boolean bool(JSONObject j,String key)throws Exception{
        Object v=j.get(key);if(!(v instanceof Boolean))throw new SettingsBackup.InvalidBackupException("Invalid switch");return (Boolean)v;
    }
    private static void country(String c)throws Exception{
        if(!c.isEmpty()&&!c.equals(TivimateGuide.country(c)))throw new SettingsBackup.InvalidBackupException("Invalid guide country");
    }
    static void validatePreferences(JSONObject j)throws Exception{
        for(String k:BOOL)bool(j,k);
        int minutes=integer(j,INT[0],0,60);
        if(minutes!=0&&minutes!=5&&minutes!=15&&minutes!=30&&minutes!=60)throw new SettingsBackup.InvalidBackupException("Invalid VOD estimate");
        integer(j,INT[1],1,4);
        for(String k:STR)string(j,k,512);
        if(!j.getString(STR[0]).matches("[1-4]")||!j.getString(STR[4]).matches("[1-4]"))throw new SettingsBackup.InvalidBackupException("Invalid slot");
        country(j.getString(STR[1]));
        String host=j.getString(STR[5]);if(!host.isEmpty()&&!TivimateGuide.validHost(host))throw new SettingsBackup.InvalidBackupException("Invalid logo host");
    }
    static void validateEpg(JSONObject j)throws Exception{
        String url=string(j,EPG[0],4096);
        // true here permits offline validation of the approved private hostname ONLY.
        // It is not user consent and must never be copied to allow_http or used for a request.
        try{TivimateRefresh.validate(url,true);}catch(Exception e){throw new SettingsBackup.InvalidBackupException("EPG source not permitted by this build");}
        integer(j,EPG[1],1,24);integer(j,EPG[2],1,4);country(string(j,EPG[3],8));bool(j,EPG[4]);
    }
    static JSONObject epg(String url,int hours,int slot,String region,boolean auto)throws Exception{
        JSONObject out=new JSONObject().put(EPG[0],url).put(EPG[1],hours).put(EPG[2],slot).put(EPG[3],region).put(EPG[4],auto);
        validateEpg(out);return out;
    }
}
