package uk.co.avocardo;

/** Device-local generic provider policy. Discovery is not consent. */
final class GenericMediaPolicy {
    private GenericMediaPolicy() {}
    private static final int CONSENT_REVISION = 1;
    private static String key(String name, String suffix) { return "generic_media_" + name + "_" + suffix; }
    static boolean enabled(android.content.SharedPreferences prefs, String name) {
        return validPackage(name) && monitorAllowed(name,prefs.getBoolean(key(name,"monitor"),false),prefs.getInt(key(name,"monitor_revision"),0)==CONSENT_REVISION);
    }
    static boolean historyEnabled(android.content.SharedPreferences prefs, String name) {
        return enabled(prefs,name) && historyAllowed(name,true,true,prefs.getBoolean(key(name,"history"),false),prefs.getInt(key(name,"history_revision"),0)==CONSENT_REVISION);
    }
    static boolean setMonitoring(android.content.SharedPreferences prefs,String name,boolean enabled) {
        if(!validPackage(name))return false;
        android.content.SharedPreferences.Editor edit=prefs.edit();
        if(enabled)edit.putBoolean(key(name,"monitor"),true).putInt(key(name,"monitor_revision"),CONSENT_REVISION);
        else edit.remove(key(name,"monitor")).remove(key(name,"monitor_revision")).remove(key(name,"history")).remove(key(name,"history_revision")).remove(key(name,"category"));
        return edit.commit();
    }
    static boolean setHistory(android.content.SharedPreferences prefs,String name,boolean enabled) {
        if(!validPackage(name)||enabled&&!enabled(prefs,name))return false;
        android.content.SharedPreferences.Editor edit=prefs.edit();
        if(enabled)edit.putBoolean(key(name,"history"),true).putInt(key(name,"history_revision"),CONSENT_REVISION);
        else edit.remove(key(name,"history")).remove(key(name,"history_revision"));
        return edit.commit();
    }
    // Explicit genre labels only. Artist, duration and package names are not evidence of media type.
    static String classify(String genre) {
        if(genre==null)return "other";
        switch(genre.trim().toLowerCase(java.util.Locale.ROOT)){
            case "podcast": case "podcasts": return "podcast";
            case "audiobook": case "audiobooks": case "audio book": return "audiobook";
            case "music": return "music";
            case "movie": case "film": return "film";
            case "video": return "video";
            default: return "other";
        }
    }
    static final String[] CATEGORIES={"auto","film","episode","video","live_tv","music","podcast","audiobook","other"};
    static String category(android.content.SharedPreferences prefs,String name){
        if(!validPackage(name))return "auto";
        String value=prefs.getString(key(name,"category"),"auto");
        for(String allowed:CATEGORIES)if(allowed.equals(value))return value;
        return "auto";
    }
    static boolean setCategory(android.content.SharedPreferences prefs,String name,String value){
        if(!validPackage(name)||!enabled(prefs,name))return false;
        for(String allowed:CATEGORIES)if(allowed.equals(value))return prefs.edit().putString(key(name,"category"),value).commit();
        return false;
    }
    static String classify(android.content.SharedPreferences prefs,String name,String genre){
        String value=category(prefs,name);
        return "auto".equals(value)?classify(genre):value;
    }
    static String displayName(android.content.Context context,String name){
        if(!validPackage(name))return "";
        try{
            android.content.pm.PackageManager pm=context.getPackageManager();
            String label=pm.getApplicationLabel(pm.getApplicationInfo(name,0)).toString().trim();
            if(!label.isEmpty())return label.substring(0,Math.min(100,label.length()));
        }catch(android.content.pm.PackageManager.NameNotFoundException|RuntimeException ignored){}
        return name;
    }
    static boolean validPackage(String name) {
        return name != null && name.length() <= 255
            && name.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
            && !name.equals("uk.co.avocardo");
    }
    static boolean discoverable(String name, boolean knownProvider, boolean hasTitle,
                                boolean playing, boolean paused, boolean buffering) {
        return validPackage(name) && !knownProvider && hasTitle
            && (playing || paused || buffering);
    }
    static boolean monitorAllowed(String name, boolean explicitlyEnabled, boolean acknowledged) {
        return validPackage(name) && explicitlyEnabled && acknowledged;
    }
    static boolean historyAllowed(String name, boolean explicitlyEnabled, boolean acknowledged,
                                  boolean historyEnabled, boolean historyAcknowledged) {
        return monitorAllowed(name, explicitlyEnabled, acknowledged)
            && historyEnabled && historyAcknowledged;
    }
}
