package uk.co.avocardo;

import java.util.Locale;
import java.util.Map;
import java.util.Collections;
import java.util.HashMap;
import java.util.TreeSet;

/** Same conservative wall-time and genre vocabulary as the HA accounting model. */
final class PlaybackAccounting {
    private static final String[] GENRES={"Action","Adventure","Animation","Comedy","Crime","Documentary","Drama","Family","Fantasy","History","Horror","Music","Mystery","Romance","Science Fiction","Thriller","War","Western","Reality","Talk","News","Soap","Kids","Sport","Biography","Supernatural","Legal","Medical","Travel","Food"};
    private static final Map<String,String[]> ALIASES=aliases();
    private static Map<String,String[]> aliases(){
        Map<String,String[]> values=new HashMap<>();
        values.put("sci-fi",new String[]{"Science Fiction"});
        values.put("science-fiction",new String[]{"Science Fiction"});
        values.put("action & adventure",new String[]{"Action","Adventure"});
        values.put("sci-fi & fantasy",new String[]{"Science Fiction","Fantasy"});
        values.put("science fiction & fantasy",new String[]{"Science Fiction","Fantasy"});
        values.put("war & politics",new String[]{"War","Politics"});
        values.put("sports",new String[]{"Sport"});
        values.put("children",new String[]{"Kids"});
        values.put("reality tv",new String[]{"Reality"});
        return Collections.unmodifiableMap(values);
    }
    static long creditedMillis(long gap,long advance,double speed){
        if(gap<=0||gap>35000||advance<=0||!Double.isFinite(speed)||speed<.25||speed>4)return 0;
        double expected=gap*speed;
        if(Math.abs(advance-expected)>Math.max(2500,expected*.4))return 0;
        return Math.round(Math.min(gap,advance/speed));
    }
    static String clean(String value,int max){
        String s=value==null?"":value.trim();return s.substring(0,Math.min(s.length(),max));
    }
    static String kind(String provider,String raw){
        String type=clean(raw,240).toLowerCase(Locale.ROOT);
        if("movie".equals(type))return "film";
        switch(type){case "film":case "episode":case "music":case "podcast":case "audiobook":case "video":case "live_tv":return type;default:break;}
        if("Spotify".equals(provider))return "music";
        if("AntennaPod".equals(provider))return "podcast";
        if("Smart AudioBook Player".equals(provider))return "audiobook";
        if("YouTube".equals(provider)||"SmartTube".equals(provider)||"Grayjay".equals(provider))return "video";
        return "other";
    }
    static TreeSet<String> genres(String type,String raw){
        TreeSet<String> result=new TreeSet<>();
        if("film".equals(type)||"episode".equals(type)){
            String[] labels=clean(raw,600).split("[,;|]");
            for(int i=0;i<Math.min(20,labels.length);i++){
                String key=clean(labels[i],80).toLowerCase(Locale.ROOT);
                String[] alias=ALIASES.get(key);
                if(alias!=null){java.util.Collections.addAll(result,alias);continue;}
                for(String genre:GENRES)if(genre.toLowerCase(Locale.ROOT).equals(key)){result.add(genre);break;}
            }
        }
        if(result.isEmpty())result.add("Unknown");
        return result;
    }
    static String title(String provider,String raw,String series,String artist){
        String name=clean(raw,240),show=clean(series,240),performer=clean(artist,240);
        return clean(("Spotify".equals(provider)||"AntennaPod".equals(provider)||"Smart AudioBook Player".equals(provider))&&!performer.isEmpty()?name+" — "+performer:!show.isEmpty()&&!show.equals(name)?show+" — "+name:name,300);
    }
}
