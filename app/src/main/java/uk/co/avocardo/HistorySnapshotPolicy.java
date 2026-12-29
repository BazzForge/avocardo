package uk.co.avocardo;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Pure cache ordering and bounded refresh policy; no Android or network dependency. */
final class HistorySnapshotPolicy {
    static final class Ticket {
        final long sequence,startedMs;
        Ticket(long sequence,long startedMs){this.sequence=sequence;this.startedMs=startedMs;}
    }
    private long sequence,barrier;
    synchronized Ticket begin(long now){return new Ticket(++sequence,now);}
    synchronized boolean maySave(Ticket t){return t.sequence>barrier;}
    synchronized void saved(Ticket t){barrier=Math.max(barrier,t.sequence);}
    synchronized void clear(){barrier=++sequence;}
    static void checkCancelled()throws InterruptedException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException("History request cancelled");
    }
    static void rethrowCancellation(Exception failure)throws InterruptedException{
        if(failure instanceof InterruptedException||Thread.currentThread().isInterrupted()){
            Thread.currentThread().interrupt();
            throw new InterruptedException("History request cancelled");
        }
    }
    // Do not trust file length, available(), or a single read. Stop at the limit
    // even when an input grows during recovery or contains malformed data.
    static byte[] readBounded(java.io.InputStream input,int limit)throws java.io.IOException,InterruptedException{
        if(limit<1)throw new IllegalArgumentException("Invalid read limit");
        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream(Math.min(limit,8192));
        byte[] buffer=new byte[8192];
        while(true){
            checkCancelled();
            int remaining=limit-out.size();
            int n=input.read(buffer,0,Math.min(buffer.length,remaining==0?1:remaining));
            if(n<0)return out.toByteArray();
            if(n==0){int b=input.read();if(b<0)return out.toByteArray();if(remaining==0)throw new java.io.IOException("History cache too large");out.write(b);}
            else{if(n>remaining)throw new java.io.IOException("History cache too large");out.write(buffer,0,n);}
        }
    }
    static String[] periods(){return new String[]{"month","week","today","all"};}
    static boolean cacheable(String period){
        return "today".equals(period)||"week".equals(period)||"month".equals(period)||"all".equals(period);
    }
    static boolean previousPeriod(String period,java.time.LocalDate end,java.time.LocalDate today){
        if("today".equals(period))return !end.equals(today);
        if("week".equals(period))return !end.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
            .equals(today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)));
        if("month".equals(period))return !java.time.YearMonth.from(end).equals(java.time.YearMonth.from(today));
        return false;
    }
    static boolean validRange(String period,java.time.LocalDate first,java.time.LocalDate end,java.time.LocalDate today){
        if(!cacheable(period)||first.isAfter(end)||end.isAfter(today))return false;
        if("today".equals(period))return first.equals(end);
        if("week".equals(period))return !previousPeriod(period,first,end);
        if("month".equals(period))return !previousPeriod(period,first,end);
        return true;
    }
    static boolean batchComplete(int count){return count==periods().length;}
    static String batchMessage(int count){
        int total=periods().length;
        if(count<0)return "History is already syncing.";
        if(batchComplete(count))return "All four history summaries are up to date.";
        if(count==0)return "No summaries updated. Previous downloads are kept. Check the connection and try again.";
        return count+" of "+total+" summaries updated. Previous downloads are kept if a connection fails.";
    }
    static boolean downloadDue(boolean fresh,long now,long lastAttempt,long lastAck,long downloadedAck){
        if(lastAttempt<0||now<lastAttempt)return true;
        long age=now-lastAttempt;
        return age>=300000||((fresh||lastAck>downloadedAck)&&age>=60000);
    }
    static boolean ackDownloadDue(long now,long lastAttempt,long lastAck,long downloadedAck){
        return lastAck>0&&lastAck>downloadedAck&&(lastAttempt<0||now<lastAttempt||now-lastAttempt>=60000L);
    }
    static boolean ackAfterSnapshot(long lastSync,long requestStarted){return lastSync>0&&(requestStarted<=0||lastSync>=requestStarted);}
    static boolean matchesEnrollment(String server,String local){
        return server!=null&&local!=null&&server.matches("[a-f0-9]{64}")&&local.matches("[a-f0-9]{64}")
            &&MessageDigest.isEqual(server.getBytes(StandardCharsets.US_ASCII),local.getBytes(StandardCharsets.US_ASCII));
    }
}
