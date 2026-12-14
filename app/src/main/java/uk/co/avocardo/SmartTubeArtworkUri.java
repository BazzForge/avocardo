package uk.co.avocardo;

import java.net.URI;
import java.util.Locale;

/** Only artwork explicitly supplied by the matching SmartTube media session. */
final class SmartTubeArtworkUri {
    private SmartTubeArtworkUri() {}
    static String exactIdThumbnail(String id) {
        return id!=null&&id.matches("[A-Za-z0-9_-]{11}")?"https://i.ytimg.com/vi/"+id+"/hqdefault.jpg":"";
    }
    static String canonical(String raw,String id) {
        if(raw==null||raw.length()>2048||id==null||!id.matches("[A-Za-z0-9_-]{11}"))return "";
        try {
            URI uri=new URI(raw);
            if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||
               uri.getUserInfo()!=null||uri.getRawFragment()!=null||
               (uri.getPort()!=-1&&uri.getPort()!=443))return "";
            String host=uri.getHost().toLowerCase(Locale.ROOT);
            if(!host.equals("i.ytimg.com")&&!host.equals("img.youtube.com"))return "";
            String path=uri.getRawPath();
            if(path==null||!path.matches("/(vi|vi_webp)/"+id+"/[A-Za-z0-9_-]{1,48}\\.(jpg|webp|png)"))return "";
            // Do not send session query parameters or tracking tokens.
            return "https://"+host+path;
        }catch(Exception ignored){return "";}
    }
}
