package uk.co.avocardo;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import org.json.JSONArray;
import org.json.JSONObject;

/** In-memory overview. Local and household responses are never summed. */
final class HistoryReport {
    static final String[] DIMENSIONS={"provider","device","type","genre"};
    static final String[] PERIODS={"today","yesterday","week","month","year","all","custom"};
    final LocalDate start,end;
    final ZoneId zone;
    final Map<String,String> filters;
    final Map<String,Long> daily=new TreeMap<>();
    final Map<String,Map<String,Long>> groups=new LinkedHashMap<>();
    final Map<String,TreeSet<String>> options=new LinkedHashMap<>();
    final ArrayList<JSONObject> recent=new ArrayList<>();
    long total;
    private final long[] videoHours=new long[24];
    private final long[][] videoWeekHours=new long[7][24];
    private final Map<String,Map<String,Long>> rankedTitles=new TreeMap<>();
    private final Map<String,TreeSet<String>> distinctVideos=new TreeMap<>();
    private final TreeSet<String> distinctSeries=new TreeSet<>();
    private long videoMillis,videoSessions;
    private boolean missingTitles,missingSeries;
    static boolean resumeGap(long gap){return gap>=0&&gap<=3600000L;}
    static boolean videoKind(String kind){return "film".equals(kind)||"episode".equals(kind)||"video".equals(kind)||"live_tv".equals(kind);}
    static void addVideoHours(long[] buckets,long from,long until,ZoneId zone){
        addVideoHours(buckets,null,from,until,zone);
    }
    static void addVideoHours(long[] buckets,long[][] weekHours,long from,long until,ZoneId zone){
        while(from<until){
            java.time.Instant instant=java.time.Instant.ofEpochMilli(from);
            java.time.ZonedDateTime local=instant.atZone(zone);
            long next=local.toLocalDateTime().withMinute(0).withSecond(0).withNano(0).plusHours(1).toInstant(local.getOffset()).toEpochMilli();
            java.time.zone.ZoneOffsetTransition transition=zone.getRules().nextTransition(instant);
            if(transition!=null)next=Math.min(next,transition.getInstant().toEpochMilli());
            next=Math.min(next,until);
            if(next<=from)throw new IllegalStateException("Invalid hour boundary");
            long credited=next-from;
            buckets[local.getHour()]+=credited;
            if(weekHours!=null)weekHours[local.getDayOfWeek().getValue()-1][local.getHour()]+=credited;
            from=next;
        }
    }
    private final Map<String,JSONObject> lastByDevice=new LinkedHashMap<>();
    private final Map<String,String> identityByDevice=new LinkedHashMap<>();
    private final Map<String,Long> unclassified=new TreeMap<>();

    HistoryReport(String period,String from,String to,Map<String,String> filters,LocalDate today,ZoneId zone){
        this.zone=zone;
        this.filters=new LinkedHashMap<>(filters);
        LocalDate first,last;
        switch(period){
            case "today": first=last=today;break;
            case "yesterday": first=last=today.minusDays(1);break;
            case "week": first=today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));last=today;break;
            case "month": first=today.withDayOfMonth(1);last=today;break;
            case "year": first=today.withDayOfYear(1);last=today;break;
            case "all": first=today.minusDays(29);last=today;break;
            case "custom":
                first=LocalDate.parse(from);last=LocalDate.parse(to);
                if(first.isAfter(last)||last.isAfter(today)||first.plusDays(729).isBefore(last))
                    throw new IllegalArgumentException("Invalid date range");
                break;
            default: throw new IllegalArgumentException("Invalid period");
        }
        start=first.isBefore(today.minusDays(29))?today.minusDays(29):first;
        end=last;
        for(String dimension:DIMENSIONS){
            groups.put(dimension,new TreeMap<>());
            options.put(dimension,new TreeSet<>());
        }
        groups.put("film_genres",new TreeMap<>());
        groups.put("tv_genres",new TreeMap<>());
        for(LocalDate day=start;!day.isAfter(end);day=day.plusDays(1))daily.put(day.toString(),0L);
    }

    long fromMillis(){return start.atStartOfDay(zone).toInstant().toEpochMilli();}
    long untilMillis(){return end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();}

    void add(JSONObject point,String device,long from,long until)throws Exception{add(point,device,from,until,true);}
    void add(JSONObject point,String device,long from,long until,boolean titles)throws Exception{
        long startMs=Math.max(from,fromMillis()),endMs=Math.min(until,untilMillis());
        if(endMs<=startMs)return;
        String provider=point.optString("app","Unknown");
        if("YouTube (test)".equals(provider))provider="YouTube";
        String type=PlaybackAccounting.kind(provider,point.optString("content_type","other"));
        TreeSet<String> genres=PlaybackAccounting.genres(type,point.optString("genre"));
        String[][] labels={{provider},{device},{type},genres.toArray(new String[0])};
        boolean matches=true;
        for(int i=0;i<DIMENSIONS.length;i++){
            String key=DIMENSIONS[i];
            String filter=filters.getOrDefault(key,"");
            boolean found=filter.isEmpty();
            for(String value:labels[i]){
                if(options.get(key).size()<100)options.get(key).add(value);
                if(value.equals(filter))found=true;
            }
            matches&=found;
        }
        if(!matches){lastByDevice.remove(device);identityByDevice.remove(device);return;}
        long duration=endMs-startMs;
        total+=duration;
        if(videoKind(type)){addVideoHours(videoHours,videoWeekHours,startMs,endMs,zone);videoMillis+=duration;}
        for(int i=0;i<DIMENSIONS.length;i++)for(String label:labels[i])
            groups.get(DIMENSIONS[i]).merge(label,duration,Long::sum);
        if("film".equals(type)||"episode".equals(type)){
            Map<String,Long> target=groups.get("film".equals(type)?"film_genres":"tv_genres");
            for(String genre:genres)if(!"Unknown".equals(genre))target.merge(genre,duration,Long::sum);
            if(genres.contains("Unknown"))unclassified.merge(type,duration,Long::sum);
        }
        long position=startMs;
        while(position<endMs){
            LocalDate day=java.time.Instant.ofEpochMilli(position).atZone(zone).toLocalDate();
            long next=Math.min(endMs,day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli());
            daily.merge(day.toString(),next-position,Long::sum);
            position=next;
        }
        String title=PlaybackAccounting.title(provider,point.optString("title"),point.optString("series_name"),point.optString("artist"));
        // Derive full-period rankings from the credited intervals, not the bounded recent list.
        // Honour the caller's title-retention policy (including pending household records).
        if(titles&&!title.trim().isEmpty()&&(videoKind(type)||"music".equals(type)||"podcast".equals(type)||"audiobook".equals(type))){
            rankedTitles.computeIfAbsent(type,k->new TreeMap<>()).merge(title,duration,Long::sum);
        }
        String videoId=point.optString("history_video_id","");
        String identity="SmartTube".equals(provider)&&videoId.matches("[A-Za-z0-9_-]{11}")?new JSONArray(java.util.Arrays.asList(provider,"video_id_v1",videoId)).toString():new JSONArray(java.util.Arrays.asList(provider,point.optString("title"),point.optString("series_name"),point.optString("artist"),point.opt("season_number"),point.opt("episode_number"))).toString();
        if("film".equals(type)||"episode".equals(type)||"video".equals(type)){
            String raw=point.optString("title","").trim();
            if(titles&&!raw.isEmpty()){
                distinctVideos.computeIfAbsent(type,k->new TreeSet<>()).add(identity);
                if("episode".equals(type)){
                    String series=point.optString("series_name","").trim();
                    if(series.isEmpty())missingSeries=true;
                    else distinctSeries.add(series.toLowerCase(java.util.Locale.ROOT));
                }
            }else{missingTitles=true;if("episode".equals(type))missingSeries=true;}
        }
        JSONObject last=lastByDevice.get(device);
        long gap=last==null?-1:startMs-last.optLong("last_seen_ms");
        if(last!=null&&identity.equals(identityByDevice.get(device))&&type.equals(last.optString("type"))&&provider.equals(last.optString("provider"))
            &&resumeGap(gap)&& (gap==0 || java.time.Instant.ofEpochMilli(startMs).atZone(zone).toLocalDate().equals(java.time.Instant.ofEpochMilli(last.optLong("last_seen_ms")-1).atZone(zone).toLocalDate()))){
            last.put("seconds",last.getDouble("seconds")+duration/1000.0)
                .put("last_seen",endMs/1000.0).put("last_seen_ms",endMs);
        }else{
            if(videoKind(type))videoSessions++;
            identityByDevice.put(device,identity);
            last=new JSONObject().put("title",titles?title:JSONObject.NULL).put("provider",provider).put("device",device)
                .put("type",type).put("seconds",duration/1000.0).put("last_seen",endMs/1000.0)
                .put("last_seen_ms",endMs);
            if(titles&&"SmartTube".equals(provider)&&videoId.matches("[A-Za-z0-9_-]{11}"))
                last.put("details",new JSONObject().put("history_video_id",videoId));
            lastByDevice.put(device,last);
            recent.add(last);
        }
        recent.remove(last);recent.add(0,last);
        if(recent.size()>100)recent.remove(100);
    }

    JSONObject json()throws Exception{
        JSONObject days=new JSONObject(),breakdowns=new JSONObject(),facets=new JSONObject();
        for(Map.Entry<String,Long> day:daily.entrySet())days.put(day.getKey(),day.getValue()/1000.0);
        for(String dimension:groups.keySet()){
            JSONObject breakdown=new JSONObject();
            ArrayList<Map.Entry<String,Long>> values=new ArrayList<>(groups.get(dimension).entrySet());
            values.sort((a,b)->Long.compare(b.getValue(),a.getValue()));
            for(int i=0;i<Math.min(100,values.size());i++)
                breakdown.put(values.get(i).getKey(),values.get(i).getValue()/1000.0);
            breakdowns.put(dimension,breakdown);
            if(options.containsKey(dimension))facets.put(dimension,new JSONArray(options.get(dimension)));
        }
        JSONArray hours=new JSONArray();for(long value:videoHours)hours.put(value/1000.0);
        JSONObject habits=new JSONObject().put("seconds",hours).put("unknown_seconds",0).put("days",daily.size());
        JSONArray heatmap=new JSONArray();
        for(long[] row:videoWeekHours){JSONArray cells=new JSONArray();for(long ms:row)cells.put(ms/1000.0);heatmap.put(cells);}
        ArrayList<JSONObject> ranked=new ArrayList<>();
        for(Map.Entry<String,Map<String,Long>> group:rankedTitles.entrySet())
            for(Map.Entry<String,Long> value:group.getValue().entrySet())
                ranked.add(new JSONObject().put("type",group.getKey()).put("title",value.getKey()).put("seconds",value.getValue()/1000.0));
        ranked.sort((a,b)->Double.compare(b.optDouble("seconds"),a.optDouble("seconds")));
        JSONObject viewingStats=new JSONObject()
            .put("films",distinctVideos.getOrDefault("film",new TreeSet<>()).size())
            .put("episodes",distinctVideos.getOrDefault("episode",new TreeSet<>()).size())
            .put("videos",distinctVideos.getOrDefault("video",new TreeSet<>()).size())
            .put("series",distinctSeries.size()).put("titles_partial",missingTitles).put("series_partial",missingSeries)
            .put("video_sessions",videoSessions).put("video_seconds",videoMillis/1000.0);
        JSONObject insights=new JSONObject().put("viewing_stats",viewingStats).put("heatmap",heatmap)
            .put("ranked",new JSONArray(ranked.subList(0,Math.min(100,ranked.size()))));
        return new JSONObject().put("video_hours",habits).put("video_week_hours",heatmap).put("insights",insights).put("scope","local").put("from",start.toString()).put("to",end.toString())
            .put("zone",zone.toString()).put("seconds",total/1000.0).put("daily",days)
            .put("breakdowns",breakdowns).put("options",facets).put("recent",new JSONArray(recent))
            .put("unclassified",new JSONObject().put("film",unclassified.getOrDefault("film",0L)/1000.0).put("episode",unclassified.getOrDefault("episode",0L)/1000.0));
    }
}
