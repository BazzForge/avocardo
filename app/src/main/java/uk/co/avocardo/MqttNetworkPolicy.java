package uk.co.avocardo;

import java.nio.charset.StandardCharsets;

/** Opt-in connection pacing policy, not a network authentication mechanism. */
final class MqttNetworkPolicy {
    static final String RESTRICT="mqtt_restrict_network", HOME="mqtt_home_wifi", VPN="mqtt_allow_vpn";
    enum Decision {
        UNRESTRICTED(true,"Unrestricted"),
        HOME_WIFI(true,"Approved home Wi-Fi"),
        VPN_ROUTE(true,"VPN route allowed"),
        NO_DEFAULT(false,"Waiting for a network"),
        VPN_DISABLED(false,"VPN route not allowed"),
        OTHER_NETWORK(false,"Waiting for home Wi-Fi or an allowed VPN"),
        NO_HOME(false,"Choose your home Wi-Fi"),
        WIFI_PERMISSION(false,"Wi-Fi identification permission unavailable"),
        WIFI_UNKNOWN(false,"Waiting to identify Wi-Fi"),
        UNKNOWN(false,"Network identity unavailable");
        final boolean allowed;final String label;
        Decision(boolean allowed,String label){this.allowed=allowed;this.label=label;}
    }
    // SSIDs are case-sensitive and may legitimately include leading/trailing
    // spaces. Never trim or hash a subnet/IP as a substitute for network name.
    static boolean validName(String name){
        if(name==null||name.isEmpty()||"<unknown ssid>".equalsIgnoreCase(name)
            ||name.getBytes(StandardCharsets.UTF_8).length>32)return false;
        for(int i=0;i<name.length();i++)if(Character.isISOControl(name.charAt(i)))return false;
        return StandardCharsets.UTF_8.newEncoder().canEncode(name);
    }
    static String observedName(String raw){
        // WifiInfo quotes UTF-8 SSIDs. Do not guess names from opaque hex or
        // unknown/redacted platform values.
        if(raw==null||raw.length()<2||raw.charAt(0)!='"'||raw.charAt(raw.length()-1)!='"')return null;
        String name=raw.substring(1,raw.length()-1);
        return validName(name)?name:null;
    }
    static Decision decide(boolean restricted,boolean allowVpn,String home,boolean defaultPresent,
                           boolean capabilitiesKnown,boolean vpn,boolean wifi,boolean permission,String observed){
        if(!restricted)return Decision.UNRESTRICTED;
        if(!defaultPresent)return Decision.NO_DEFAULT;
        if(!capabilitiesKnown)return Decision.UNKNOWN;
        // Only the default network of this app counts as a VPN route. A VPN
        // running for another app, or mere Wi-Fi beneath a VPN, isn't enough.
        if(vpn)return allowVpn?Decision.VPN_ROUTE:Decision.VPN_DISABLED;
        if(!wifi)return Decision.OTHER_NETWORK;
        if(!validName(home))return Decision.NO_HOME;
        if(!permission)return Decision.WIFI_PERMISSION;
        if(!validName(observed))return Decision.WIFI_UNKNOWN;
        return home.equals(observed)?Decision.HOME_WIFI:Decision.OTHER_NETWORK;
    }
}
