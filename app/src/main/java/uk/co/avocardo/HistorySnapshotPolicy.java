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
    static boolean downloadDue(boolean fresh,long now,long lastAttempt,long lastAck,long downloadedAck){
        if(lastAttempt<0||now<lastAttempt)return true;
        long age=now-lastAttempt;
        return age>=300000||((fresh||lastAck>downloadedAck)&&age>=60000);
    }
    static boolean ackAfterSnapshot(long lastSync,long requestStarted){return lastSync>0&&(requestStarted<=0||lastSync>=requestStarted);}
    static boolean matchesEnrollment(String server,String local){
        return server!=null&&local!=null&&server.matches("[a-f0-9]{64}")&&local.matches("[a-f0-9]{64}")
            &&MessageDigest.isEqual(server.getBytes(StandardCharsets.US_ASCII),local.getBytes(StandardCharsets.US_ASCII));
    }
}
