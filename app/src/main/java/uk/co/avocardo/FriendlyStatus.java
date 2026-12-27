package uk.co.avocardo;

/** User-facing connection descriptions; raw diagnostic readings stay separate. */
final class FriendlyStatus {
    private FriendlyStatus(){}
    static boolean connected(boolean enabled,String status){
        return enabled&&status!=null&&status.startsWith("Connected");
    }
    static String connection(boolean enabled,String status,long published,long now){
        String s=status==null?"":status;
        String summary;
        if(!enabled)summary="Connection switched off\nTurn on MQTT in connection settings to share playback.";
        else if(connected(true,s))summary="Connected to MQTT\nPlayback updates can be sent to your broker.";
        else if(s.startsWith("Retrying")){
            summary="Reconnecting\nCouldn’t connect to your MQTT broker. We’ll try again automatically.";
            java.util.regex.Matcher m=java.util.regex.Pattern.compile("backoff ([0-9]+)s").matcher(s);
            if(m.find())summary+="\nRetry interval: "+m.group(1)+" seconds";
        }else if(s.startsWith("Offline · network restriction"))summary="MQTT paused on this network\nWaiting for your approved home Wi-Fi or VPN. Local monitoring can continue.";
        else if(s.startsWith("Offline"))summary="Offline\nWe’ll reconnect when your network is available.";
        else if(s.startsWith("Set broker")||s.startsWith("Use a valid"))summary="Connection needs setting up\nCheck your MQTT broker address in connection settings.";
        else if(s.startsWith("Secure credential"))summary="Connection settings unavailable\nReopen AvoCARDo to try again.";
        else if(s.startsWith("Waiting for fresh"))summary="Waiting for media access\nChecking for a fresh playback reading.";
        else if(s.equals("Disabled"))summary="Connection paused\nCheck that background monitoring is enabled.";
        else summary="Waiting to connect\nCheck your network and connection settings if this continues.";
        return summary+"\nLast successful playback update: "+(published>0?age(Math.max(0,now-published)):"Not yet in this session");
    }
    static String age(long millis){
        long seconds=millis/1000;
        if(seconds<5)return "Just now";
        if(seconds<60)return seconds+" seconds ago";
        long minutes=seconds/60;
        if(minutes<60)return minutes+(minutes==1?" minute ago":" minutes ago");
        long hours=minutes/60;
        if(hours<24)return hours+(hours==1?" hour ago":" hours ago");
        long days=hours/24;return days+(days==1?" day ago":" days ago");
    }
}
