package uk.co.avocardo;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure parsing policy for visible Plex TV playback controls. No device or network access. */
final class PlexOverlayPolicy {
    private static final Pattern EPISODE = Pattern.compile(
        "^S([0-9]{1,3})\\s*[•·]\\s*E([0-9]{1,4})\\s*[•·]\\s*([^•·]{1,160})\\s*[•·]\\s*([0-9]{1,4})\\s+minutes?$",
        Pattern.CASE_INSENSITIVE);
    private static final Pattern TIME = Pattern.compile("^(?:([0-9]{1,3}):)?([0-9]{1,3}):([0-5][0-9])$");
    static final class Episode {
        final int season, episode, minutes;
        final String series;
        Episode(int s,int e,String t,int m){season=s;episode=e;series=t;minutes=m;}
    }
    static Episode episode(String value) {
        if(value==null || value.length()>240 || sensitive(value))return null;
        Matcher m=EPISODE.matcher(value.trim());
        if(!m.matches())return null;
        String series=m.group(3).trim();
        int minutes=Integer.parseInt(m.group(4));
        if(series.isEmpty()||minutes<1)return null;
        return new Episode(Integer.parseInt(m.group(1)),Integer.parseInt(m.group(2)),series,minutes);
    }
    static boolean sensitive(String s){
        return s.matches("(?is).*(://|@|password|credential|authorization|bearer\\s|api.?key|token).*") || s.matches(".*[\\p{Cntrl}].*");
    }
    static long millis(String value,boolean remaining){
        if(value==null)return -1;
        String v=value.trim();
        if(remaining){if(!v.startsWith("-"))return -1;v=v.substring(1);}
        Matcher m=TIME.matcher(v);
        if(!m.matches())return -1;
        long hours=m.group(1)==null?0:Long.parseLong(m.group(1));
        long minutes=Long.parseLong(m.group(2));
        if(m.group(1)!=null&&minutes>=60)return -1;
        return (hours*3600+minutes*60+Long.parseLong(m.group(3)))*1000;
    }
    static boolean advancing(long previous,long current,long elapsed){
        if(previous<0||current<0||elapsed<1000||elapsed>10000)return false;
        long delta=current-previous;
        return delta>0 && Math.abs(delta-elapsed)<=1500;
    }
    static boolean notificationPlaybackFresh(boolean playing,long position,float speed,long updated,long age){
        return playing&&position>=0&&Float.isFinite(speed)&&speed>0&&updated>0&&age>=0&&age<=30000;
    }
    private PlexOverlayPolicy(){}
}
