package uk.co.avocardo;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.nio.charset.StandardCharsets;

/** A bounded transfer from the packaged, network-blocked History renderer. */
final class HistoryExportTransfer {
    static final int MAX=8*1024*1024;
    static final class Payload {
        final String format,name;
        final byte[] bytes;
        Payload(String format,String name,byte[] bytes){this.format=format;this.name=name;this.bytes=bytes;}
        String mime(){return "pdf".equals(format)?"application/pdf":"jpg".equals(format)?"image/jpeg":"text/csv";}
    }
    private ByteArrayOutputStream buffer;
    private int expected;
    private String format,name;
    synchronized boolean begin(String format,String name,int expected){
        clear();
        if(format==null||name==null||!format.matches("csv|pdf|jpg")||expected<1||expected>MAX||
            !name.matches("AvoCARDo-History-[0-9]{4}-[0-9]{2}-[0-9]{2}-to-[0-9]{4}-[0-9]{2}-[0-9]{2}\\."+format))return false;
        this.format=format;this.name=name;this.expected=expected;buffer=new ByteArrayOutputStream(Math.min(expected,65536));return true;
    }
    synchronized boolean append(String encoded){
        if(buffer==null||encoded==null||encoded.isEmpty()||encoded.length()>32768){clear();return false;}
        try{
            byte[] part=Base64.getDecoder().decode(encoded);
            if(part.length==0||part.length>expected-buffer.size()){clear();return false;}
            buffer.write(part,0,part.length);return true;
        }catch(IllegalArgumentException invalid){clear();return false;}
    }
    synchronized Payload finish(){
        if(buffer==null||buffer.size()!=expected){clear();return null;}
        byte[] bytes=buffer.toByteArray();String kind=format,filename=name;clear();
        boolean valid;
        if("pdf".equals(kind))valid=prefix(bytes,"%PDF-1.4");
        else if("csv".equals(kind))valid=prefix(bytes,"\ufeffcard,label,seconds,count,detail,source,from,to,timezone,status,filters");
        else valid=bytes.length>=4&&(bytes[0]&255)==255&&(bytes[1]&255)==216&&(bytes[bytes.length-2]&255)==255&&(bytes[bytes.length-1]&255)==217;
        return valid?new Payload(kind,filename,bytes):null;
    }
    private static boolean prefix(byte[] bytes,String prefix){
        byte[] p=prefix.getBytes(StandardCharsets.UTF_8);
        if(bytes.length<p.length)return false;
        for(int i=0;i<p.length;i++)if(bytes[i]!=p[i])return false;
        return true;
    }
    synchronized void clear(){buffer=null;expected=0;format=null;name=null;}
}
