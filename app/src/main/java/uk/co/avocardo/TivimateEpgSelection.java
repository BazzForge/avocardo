package uk.co.avocardo;
import java.time.*;
import java.util.*;
import java.util.regex.*;

/** Bounded guide-layout evidence, independent of Android and playback state. */
final class TivimateEpgSelection {
    private TivimateEpgSelection(){}
    static final long HANDOFF_MS=5000L;
    private static final Pattern RANGE=Pattern.compile("(?<![0-9])([01]?\\d|2[0-3]):([0-5]\\d)\\s*[–—−-]\\s*([01]?\\d|2[0-3]):([0-5]\\d)(?![0-9])");
    static final class Cell {
        final String text;final int l,t,r,b;final boolean focused;
        Cell(String text,int l,int t,int r,int b,boolean focused){this.text=text;this.l=l;this.t=t;this.r=r;this.b=b;this.focused=focused;}
        int x(){return l+(r-l)/2;}int y(){return t+(b-t)/2;}
        boolean matches(int left,int top,int right,int bottom){
            int w=Math.min(r,right)-Math.max(l,left),h=Math.min(b,bottom)-Math.max(t,top);
            return w>0&&h>0&&(long)w*h*2>=(long)(r-l)*(b-t)&&right-left<=(r-l)*3L&&bottom-top<=(b-t)*3L;
        }
    }
    static final class Selection {
        final Cell cell;final String channel,title,start,end,description;
        Selection(Cell cell,String channel,String title,String start,String end,String description){
            this.cell=cell;this.channel=channel;this.title=title;this.start=start;this.end=end;this.description=description;
        }
    }
    static final class Result {
        final boolean guide;final Selection selection;
        Result(boolean guide,Selection selection){this.guide=guide;this.selection=selection;}
    }
    static boolean safeText(String s){
        return s!=null&&s.length()>=2&&s.length()<=1200&&s.matches(".*\\p{L}.*")
            &&!s.matches("(?is).*(https?://|rtsp://|://|www\\.|@|password|username|credential|token|playlist url|server url|api.?key|authorization|bearer\\s).*")
            &&!s.matches(".*[\\p{Cntrl}].*");
    }
    private static boolean name(String s){
        return safeText(s)&&s.length()<=120&&!RANGE.matcher(s).find()
            &&!s.matches("(?i)(tv guide|guide|epg|live|now|next|search|settings|channels|all channels|favourites|favorites|back|menu|play|pause|stop|record|info|no information|no programme information|no program information|loading|error|today|tomorrow|yesterday)")
            &&!s.matches("(?i)^\\d{1,2}:\\d{2}.*");
    }
    private static String channel(String s){return s.replaceFirst("^\\d{1,5}\\s+(?=\\p{L})","").trim();}
    private static String time(Matcher m,int i){return String.format(Locale.ROOT,"%02d:%02d",Integer.parseInt(m.group(i)),Integer.parseInt(m.group(i+1)));}
    static Result match(List<Cell> cells,int width,int height){
        if(width<240||height<180)return new Result(false,null);
        int tol=Math.max(8,height/45);
        List<Cell> channels=new ArrayList<>();
        for(Cell ch:cells){
            if(ch.y()<height*0.32||ch.x()>width*0.42||!name(channel(ch.text)))continue;
            for(Cell p:cells)if(p.l>=ch.r-tol&&p.x()>width*0.35&&Math.abs(p.y()-ch.y())<=tol&&name(p.text)&&!p.text.equals(ch.text)){channels.add(ch);break;}
        }
        Set<Integer> rows=new HashSet<>();
        for(Cell c:channels)rows.add(c.y()/Math.max(1,tol*2));
        if(rows.size()<3)return new Result(false,null);
        Selection found=null;
        for(Cell focus:cells){
            if(!focus.focused||focus.x()<=width*0.35||focus.y()<height*0.32||!name(focus.text))continue;
            Cell ch=null;boolean ambiguous=false;
            for(Cell c:channels)if(c.r<=focus.l+tol&&Math.abs(c.y()-focus.y())<=tol){
                if(ch==null||c.r>ch.r+tol){ch=c;ambiguous=false;}
                else if(Math.abs(c.r-ch.r)<=tol&&!channel(c.text).equals(channel(ch.text)))ambiguous=true;
            }
            if(ch==null||ambiguous)continue;
            Cell detail=null;
            for(Cell c:cells)if(c.y()<height*0.38&&c.y()<focus.y()-tol*2&&c.text.equals(focus.text)){
                if(detail!=null&&Math.abs(detail.y()-c.y())>tol){detail=null;break;}detail=c;
            }
            if(detail==null)continue;
            String start="",end="";boolean conflict=false;
            for(Cell c:cells){
                if(c.y()<detail.y()-tol||c.y()>Math.min(focus.y()-tol,height*0.40)||Math.abs(c.l-detail.l)>width/12)continue;
                Matcher m=RANGE.matcher(c.text);if(!m.find())continue;
                String a=time(m,1),b=time(m,3);
                if(m.find()||(!start.isEmpty()&&(!start.equals(a)||!end.equals(b)))){conflict=true;break;}
                start=a;end=b;
            }
            if(conflict||start.isEmpty()||start.equals(end))continue;
            String desc="";boolean descConflict=false;
            for(Cell c:cells){
                if(c.y()<=detail.y()+tol||c.y()>=Math.min(focus.y()-tol,height*0.40)||Math.abs(c.l-detail.l)>width/12||c.text.length()<24||!safeText(c.text)||c.text.equals(focus.text)||RANGE.matcher(c.text).find())continue;
                if(!desc.isEmpty()&&!desc.equals(c.text)){descConflict=true;break;}desc=c.text;
            }
            Selection next=new Selection(focus,channel(ch.text),focus.text,start,end,descConflict?"":desc);
            if(found!=null&&(!found.channel.equals(next.channel)||!found.title.equals(next.title)))return new Result(true,null);
            found=next;
        }
        return new Result(true,found);
    }
    static long[] currentTiming(String start,String end,long wall,ZoneId zone){
        try{
            LocalTime a=LocalTime.parse(start),b=LocalTime.parse(end);
            LocalDate day=Instant.ofEpochMilli(wall).atZone(zone).toLocalDate();long[] result=null;
            for(int offset=-1;offset<=0;offset++){
                LocalDate date=day.plusDays(offset);
                LocalDateTime x=date.atTime(a),y=(b.isAfter(a)?date:date.plusDays(1)).atTime(b);
                if(zone.getRules().getValidOffsets(x).size()!=1||zone.getRules().getValidOffsets(y).size()!=1)continue;
                long begin=x.atZone(zone).toInstant().toEpochMilli(),finish=y.atZone(zone).toInstant().toEpochMilli(),duration=finish-begin;
                if(duration<=0||duration>12*3600000L||wall<begin||wall>=finish)continue;
                if(result!=null)return null;result=new long[]{duration,finish-wall};
            }
            return result;
        }catch(RuntimeException e){return null;}
    }
    static boolean handoff(boolean guide,boolean player,boolean activated,long selectedAt,long activatedAt,long now){
        return !guide&&player&&activated&&selectedAt>0&&activatedAt>=selectedAt-HANDOFF_MS&&now>=activatedAt&&now>=selectedAt
            &&now-selectedAt<=HANDOFF_MS&&now-activatedAt<=HANDOFF_MS;
    }
}
