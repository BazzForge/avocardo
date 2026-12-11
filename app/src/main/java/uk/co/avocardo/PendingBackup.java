package uk.co.avocardo;

import java.io.*;
import java.security.MessageDigest;
import java.util.Arrays;

/** Single-use encrypted payload; no passphrase, plaintext preferences or saved instance state. */
final class PendingBackup implements AutoCloseable {
    private final int request;
    private byte[] bytes;
    PendingBackup(int request,byte[] encrypted){
        if(encrypted==null||encrypted.length==0||encrypted.length>131072)throw new IllegalArgumentException("Invalid encrypted payload");
        this.request=request;this.bytes=encrypted.clone();
    }
    synchronized boolean matches(int code){return bytes!=null&&request==code;}
    synchronized void write(OutputStream out)throws IOException{
        if(bytes==null||out==null)throw new IOException("Backup output unavailable");
        out.write(bytes);
    }
    synchronized void verify(InputStream in)throws IOException{
        if(bytes==null||in==null)throw new IOException("Backup input unavailable");
        byte[] readback=new byte[bytes.length];
        try{
            int offset=0;
            while(offset<readback.length){int n=in.read(readback,offset,readback.length-offset);if(n<=0)throw new IOException("Incomplete backup");offset+=n;}
            if(in.read()!=-1||!MessageDigest.isEqual(bytes,readback))throw new IOException("Backup readback mismatch");
        }finally{Arrays.fill(readback,(byte)0);}
    }
    @Override public synchronized void close(){if(bytes!=null){Arrays.fill(bytes,(byte)0);bytes=null;}}
}
