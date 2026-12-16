package uk.co.avocardo;

import android.os.SystemClock;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONObject;

/** Explicit one-shot LAN receiver with a random 128-bit out-of-band secret.
 * Reuses authenticated encrypted backups; a selected recipient identity is optional.
 */
final class LanTransfer {
    static final int MAX=131072, LIFETIME_MS=120000;
    private static final int MAGIC=0x4d425431;
    private static final SecureRandom RNG=new SecureRandom();
    private LanTransfer(){}
    /** Fixed messages only: exceptions may contain private URLs or addresses. */
    static String safeFailure(Exception e){
        if(e instanceof SettingsBackup.InvalidBackupException)return "Selected settings failed validation. Check the saved EPG or other selected settings.";
        if(e instanceof javax.crypto.AEADBadTagException||e instanceof javax.crypto.BadPaddingException)return "Pairing authentication failed. Scan a fresh QR code.";
        if(e instanceof java.net.ConnectException||e instanceof java.net.NoRouteToHostException)return "Could not connect to the receiver. Open Receive settings again and check the local network.";
        if(e instanceof java.net.SocketTimeoutException)return "The connection or encrypted receipt timed out. Start a fresh pairing session.";
        if(e instanceof java.io.EOFException)return "The receiver closed the connection before confirming the settings. Check its message.";
        if(e instanceof org.json.JSONException||e instanceof IllegalArgumentException)return "The selected settings or pairing format are invalid.";
        if(e instanceof java.io.IOException)return "The transfer was interrupted or not authenticated. Start a fresh pairing session.";
        return "Could not prepare or unlock the settings. Check the saved settings on the sending device.";
    }
    static boolean privateAddress(InetAddress a){
        if(!(a instanceof Inet4Address))return false;
        byte[] b=a.getAddress();int x=b[0]&255,y=b[1]&255;
        return x==10||x==172&&y>=16&&y<=31||x==192&&y==168;
    }
    static List<InetAddress> addresses()throws SocketException{
        List<InetAddress> result=new ArrayList<>();
        Enumeration<NetworkInterface> all=NetworkInterface.getNetworkInterfaces();
        if(all==null)return result;
        while(all.hasMoreElements()){
            NetworkInterface n=all.nextElement();
            if(!n.isUp()||n.isLoopback())continue;
            String name=n.getName().toLowerCase(Locale.ROOT);
            if(!(name.startsWith("wlan")||name.startsWith("eth")||name.startsWith("wifi")||name.startsWith("en")))continue;
            Enumeration<InetAddress> addrs=n.getInetAddresses();
            while(addrs.hasMoreElements()){InetAddress a=addrs.nextElement();if(privateAddress(a)&&!result.contains(a))result.add(a);}
        }
        return result;
    }
    private static byte[] decodeKey(String text)throws IOException{
        if(!text.matches("[A-Za-z0-9_-]{22}"))throw new IOException("Invalid pairing key");
        byte[] raw=Base64.decode(text,Base64.URL_SAFE|Base64.NO_PADDING|Base64.NO_WRAP);
        if(raw.length!=16||!Base64.encodeToString(raw,Base64.URL_SAFE|Base64.NO_PADDING|Base64.NO_WRAP).equals(text))throw new IOException("Invalid pairing key");
        return raw;
    }
    private static byte[] ack(byte[] key,byte[] encrypted)throws Exception{
        Mac m=Mac.getInstance("HmacSHA256");m.init(new SecretKeySpec(key,"HmacSHA256"));
        m.update("AvoCARDo LAN v1 validated receipt".getBytes(StandardCharsets.UTF_8));return m.doFinal(encrypted);
    }
    static final class Session implements Closeable {
        final ServerSocket server;
        final String address,keyText;
        private final byte[] key;
        private final long deadline;
        private volatile Socket active;
        private volatile boolean closed;
        Session(InetAddress address)throws IOException{
            if(!privateAddress(address))throw new IOException("Private LAN address required");
            this.address=address.getHostAddress();
            key=new byte[16];RNG.nextBytes(key);
            keyText=Base64.encodeToString(key,Base64.URL_SAFE|Base64.NO_PADDING|Base64.NO_WRAP);
            server=new ServerSocket();
            try{server.bind(new InetSocketAddress(address,0),1);server.setSoTimeout(LIFETIME_MS);}
            catch(IOException e){try{server.close();}catch(IOException ignored){}Arrays.fill(key,(byte)0);throw e;}
            deadline=SystemClock.elapsedRealtime()+LIFETIME_MS;
        }
        String endpoint(){return address+":"+server.getLocalPort();}
        JSONObject receive()throws Exception{
            byte[] secret=key.clone();char[] pass=keyText.toCharArray();byte[] encrypted=null;
            try(Socket socket=server.accept()){
                active=socket;if(closed||!privateAddress(socket.getInetAddress()))throw new IOException("Local sender required");
                server.close();
                socket.setSoTimeout(5000);
                DataInputStream in=new DataInputStream(socket.getInputStream());
                if(in.readInt()!=MAGIC)throw new IOException("Invalid transfer");
                int size=in.readInt();if(size<=0||size>MAX)throw new IOException("Invalid size");
                encrypted=new byte[size];int pos=0;
                while(pos<size){
                    if(closed||SystemClock.elapsedRealtime()>=deadline)throw new IOException("Expired");
                    int n=in.read(encrypted,pos,size-pos);if(n<0)throw new EOFException();pos+=n;
                }
                JSONObject data=SettingsBackup.decrypt(new ByteArrayInputStream(encrypted),pass);
                SettingsBackup.validate(data);
                if(((SettingsBackup.available(data)&SettingsBackup.IDENTITY)!=0&&(SettingsBackup.available(data)&SettingsBackup.DIRECTORY)==0)||closed||SystemClock.elapsedRealtime()>=deadline)throw new IOException("Identity or expiry");
                DataOutputStream out=new DataOutputStream(socket.getOutputStream());out.write(ack(secret,encrypted));out.flush();
                return data;
            }finally{Arrays.fill(secret,(byte)0);Arrays.fill(pass,'\0');if(encrypted!=null)Arrays.fill(encrypted,(byte)0);close();}
        }
        @Override public void close(){closed=true;try{server.close();}catch(IOException ignored){}Socket s=active;if(s!=null)try{s.close();}catch(IOException ignored){}Arrays.fill(key,(byte)0);}
    }
    static InetSocketAddress endpoint(String text)throws Exception{
        if(!text.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}:[0-9]{1,5}"))throw new IOException("Enter the displayed IPv4 address and port");
        String[] pieces=text.split(":");String[] octets=pieces[0].split("\\.");byte[] b=new byte[4];
        for(int i=0;i<4;i++){int n=Integer.parseInt(octets[i]);if(n>255)throw new IOException("Invalid address");b[i]=(byte)n;}
        InetAddress a=InetAddress.getByAddress(b);int port=Integer.parseInt(pieces[1]);if(!privateAddress(a)||port<1||port>65535)throw new IOException("Private LAN address required");
        return new InetSocketAddress(a,port);
    }
    // Accept only the versioned AvoCARDo pairing payload.
    static String qrPayload(String endpoint,String key)throws Exception{
        endpoint(endpoint);byte[] raw=decodeKey(key);Arrays.fill(raw,(byte)0);
        return "ACPAIR1|"+endpoint+"|"+key;
    }
    static String qrPayload(String endpoint,String key,DeviceDirectory.Entry device)throws Exception{
        qrPayload(endpoint,key);
        return "ACPAIR2|"+endpoint+"|"+key+"|"+device.id+"|"+Base64.encodeToString(device.name.getBytes(StandardCharsets.UTF_8),Base64.URL_SAFE|Base64.NO_PADDING|Base64.NO_WRAP);
    }
    static String[] parseQr(String payload)throws Exception{
        if(payload==null||payload.length()>2048)throw new IOException("Invalid pairing QR");
        String[] parts=payload.split("\\|",-1);
        if(parts.length==3&&"ACPAIR1".equals(parts[0])){qrPayload(parts[1],parts[2]);return new String[]{parts[1],parts[2]};}
        if(parts.length!=5||!"ACPAIR2".equals(parts[0]))throw new IOException("Not a AvoCARDo pairing QR");
        qrPayload(parts[1],parts[2]);
        DeviceDirectory.Entry device=new DeviceDirectory.Entry(parts[3],new String(Base64.decode(parts[4],Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING),StandardCharsets.UTF_8));
        return new String[]{parts[1],parts[2],device.id,device.name};
    }
    static final class Sender implements Closeable {
        private final Socket socket=new Socket();
        private volatile boolean closed;
        void send(InetSocketAddress endpoint,String code,JSONObject data)throws Exception{
            if(!privateAddress(endpoint.getAddress())||closed)throw new IOException("Invalid destination");
            SettingsBackup.validate(data);if((SettingsBackup.available(data)&SettingsBackup.IDENTITY)!=0&&(SettingsBackup.available(data)&SettingsBackup.DIRECTORY)==0)throw new IOException("Identity requires directory");
            byte[] key=decodeKey(code);char[] pass=code.toCharArray();byte[] encrypted=null;
            try{
                encrypted=SettingsBackup.encrypt(data,pass);
                if(closed)throw new IOException("Cancelled");
                socket.connect(endpoint,5000);socket.setSoTimeout(10000);
                DataOutputStream out=new DataOutputStream(socket.getOutputStream());out.writeInt(MAGIC);out.writeInt(encrypted.length);out.write(encrypted);out.flush();
                byte[] received=new byte[32];new DataInputStream(socket.getInputStream()).readFully(received);
                if(!MessageDigest.isEqual(received,ack(key,encrypted)))throw new IOException("Receipt not authenticated");
            }finally{Arrays.fill(key,(byte)0);Arrays.fill(pass,'\0');if(encrypted!=null)Arrays.fill(encrypted,(byte)0);close();}
        }
        @Override public void close(){closed=true;try{socket.close();}catch(IOException ignored){}}
    }
}
