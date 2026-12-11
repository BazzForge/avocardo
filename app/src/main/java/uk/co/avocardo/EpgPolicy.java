package uk.co.avocardo;

import java.net.URI;
import java.net.URL;

/** Build-time policy plus per-request explicit opt-in; no automatic downgrade. */
final class EpgPolicy {
    private EpgPolicy(){}
    static boolean privateHttpAvailable(){return !BuildConfig.PRIVATE_EPG_HOST.isEmpty();}
    static boolean permitsHttp(String host,boolean optedIn){
        return optedIn&&privateHttpAvailable()&&host!=null&&BuildConfig.PRIVATE_EPG_HOST.equalsIgnoreCase(host);
    }
    static boolean permits(URL url,boolean optedIn){
        if(url==null)return false;
        try{
            URI u=url.toURI();
            String host=u.getHost(),scheme=u.getScheme();
            if(host==null||u.getUserInfo()!=null||u.getRawFragment()!=null||u.getRawPath()==null||u.getRawPath().length()<2)return false;
            int port=u.getPort();
            if("https".equalsIgnoreCase(scheme))return port==-1||port==443;
            return "http".equalsIgnoreCase(scheme)&&(port==-1||port==80)&&permitsHttp(host,optedIn);
        }catch(Exception e){return false;}
    }
}
