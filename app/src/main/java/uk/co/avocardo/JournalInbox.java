package uk.co.avocardo;

import java.util.Arrays;

/** Two bounded inbound slots belonging to exactly one subscription generation.
 * Retired callbacks can neither write into a new generation nor retain payloads.
 * The MQTT worker owns generation changes; callback threads only offer messages.
 */
final class JournalInbox {
    private byte[] welcome,ack;
    private boolean closed;
    synchronized boolean offer(boolean acknowledgement,byte[] payload,boolean retained){
        if(closed||retained||payload==null||payload.length==0||payload.length>1024)return false;
        byte[] copy=payload.clone();
        if(acknowledgement){wipe(ack);ack=copy;}else{wipe(welcome);welcome=copy;}
        return true;
    }
    synchronized byte[] take(boolean acknowledgement){
        byte[] value=acknowledgement?ack:welcome;
        if(acknowledgement)ack=null;else welcome=null;
        return value;
    }
    synchronized void close(){closed=true;wipe(welcome);wipe(ack);welcome=ack=null;}
    private static void wipe(byte[] value){if(value!=null)Arrays.fill(value,(byte)0);}
}
