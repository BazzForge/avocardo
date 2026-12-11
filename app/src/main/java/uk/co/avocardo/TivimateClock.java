package uk.co.avocardo;
import android.content.SharedPreferences;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.json.JSONObject;

/** Convert only independently verified guide times or unambiguous observed overlay clocks. */
final class TivimateClock {
    private static final DateTimeFormatter HHMM=DateTimeFormatter.ofPattern("HH:mm",Locale.ROOT);
    private static final long MIN=60000L;
    private static List<Instant> possibilities(LocalDateTime local,ZoneId zone){
        List<Instant> out=new ArrayList<>();
        for(ZoneOffset offset:zone.getRules().getValidOffsets(local))out.add(local.toInstant(offset));
        return out; // no guessing during a daylight-saving gap
    }
    static void append(JSONObject state,JSONObject observed,long wall,String observedZone,SharedPreferences prefs){
        try{
            String rawStart=observed.optString("tivimate_programme_start",""),rawEnd=observed.optString("tivimate_programme_end","");
            if(rawStart.isEmpty()||rawEnd.isEmpty())return;
            state.put("tivimate_overlay_start",rawStart).put("tivimate_overlay_end",rawEnd).put("tivimate_observation_device_zone",observedZone);
            ZoneId display=prefs.getBoolean("tivimate_display_uk_time",false)?ZoneId.of("Europe/London"):ZoneId.systemDefault();
            state.put("tivimate_display_zone",display.getId());
            Instant start=null,end=null;
            if(state.has("tivimate_programme_start_utc")&&state.has("tivimate_programme_end_utc")){
                start=Instant.parse(state.getString("tivimate_programme_start_utc"));end=Instant.parse(state.getString("tivimate_programme_end_utc"));
            }else{
                long duration=observed.optLong("tivimate_programme_duration_ms",-1),remaining=observed.optLong("tivimate_programme_remaining_ms",-1);
                if(duration>0&&remaining>=0&&remaining<=duration){
                    ZoneId source=ZoneId.of(observedZone);LocalDate day=Instant.ofEpochMilli(wall).atZone(source).toLocalDate();
                    LocalTime a=LocalTime.parse(rawStart),b=LocalTime.parse(rawEnd);
                    int count=0;
                    for(int d=-1;d<=1;d++){
                        LocalDate date=day.plusDays(d);
                        LocalDate endDate=b.isAfter(a)?date:date.plusDays(1);
                        for(Instant aa:possibilities(LocalDateTime.of(date,a),source))for(Instant bb:possibilities(LocalDateTime.of(endDate,b),source)){
                            long x=aa.toEpochMilli(),y=bb.toEpochMilli();
                            if(y<=x||wall<x-MIN||wall>y+MIN||Math.abs(y-x-duration)>MIN||Math.abs(y-wall-remaining)>3*MIN)continue;
                            count++;start=aa;end=bb;
                        }
                    }
                    if(count!=1){start=null;end=null;}
                }
                if(start!=null&&end!=null){
                    state.put("tivimate_programme_start_utc",start.toString()).put("tivimate_programme_end_utc",end.toString()).put("tivimate_programme_clock_source","validated_device_overlay");
                }
            }
            if(start==null||end==null){
                state.put("tivimate_programme_clock_source","unverified_overlay_clock");
                return; // preserve original display, do not invent a timezone conversion
            }
            state.put("tivimate_programme_start_display",HHMM.format(start.atZone(display)));
            state.put("tivimate_programme_end_display",HHMM.format(end.atZone(display)));
            // Keep original observation fields unchanged for compatibility.
        }catch(Exception ignored){}
    }
}
