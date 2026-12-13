package uk.co.avocardo;
import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class ProviderConsentTest {
    private final Map<String,Object> values=new HashMap<>();
    private final SharedPreferences prefs=(SharedPreferences)Proxy.newProxyInstance(
        SharedPreferences.class.getClassLoader(),new Class[]{SharedPreferences.class},(proxy,m,a)->{
            switch(m.getName()){
                case "getBoolean": case "getInt": return values.getOrDefault(a[0],a[1]);
                case "edit":
                    Map<String,Object> pending=new HashMap<>();
                    return Proxy.newProxyInstance(SharedPreferences.Editor.class.getClassLoader(),new Class[]{SharedPreferences.Editor.class},(editor,method,args)->{
                        switch(method.getName()){
                            case "putBoolean": case "putInt": pending.put((String)args[0],args[1]);return editor;
                            case "remove": pending.put((String)args[0],null);return editor;
                            case "commit": pending.forEach((k,v)->{if(v==null)values.remove(k);else values.put(k,v);});return true;
                            default: throw new UnsupportedOperationException(method.getName());
                        }
                    });
                default: throw new UnsupportedOperationException(m.getName());
            }
        });
    @Test public void independentConsentAndRestore(){
        String tm="metadata_enabled",tv="tvmaze_enabled";
        assertFalse(ProviderConsent.acknowledged(prefs,tm));
        assertTrue(ProviderConsent.accept(prefs,tv));
        assertTrue(ProviderConsent.acknowledged(prefs,tv));
        assertFalse(ProviderConsent.acknowledged(prefs,tm));
        SharedPreferences.Editor edit=prefs.edit();
        ProviderConsent.invalidateRestored(edit,tv);
        assertTrue(edit.commit());
        assertFalse(ProviderConsent.acknowledged(prefs,tv));
        assertFalse(prefs.getBoolean(tv,true));
    }
    @Test public void staleConsentAndRevocation(){
        String key="monitor_spotify";
        values.put(ProviderConsent.revisionKey(key),ProviderConsent.revision()+1);
        assertFalse(ProviderConsent.acknowledged(prefs,key));
        assertTrue(ProviderConsent.accept(prefs,key));
        assertTrue(ProviderConsent.revoke(prefs,key));
        assertFalse(ProviderConsent.acknowledged(prefs,key));
        assertFalse(prefs.getBoolean(key,true));
    }
    @Test public void disclosureForEachManagedProvider(){
        for(String key:new String[]{"metadata_enabled","tvmaze_enabled","plex_enabled","monitor_spotify","spotify_history_enabled","tivimate_public_catalogue_enabled","tivimate_reader_enabled","plex_reader_enabled","plex_companion_enabled"}){
            assertTrue(ProviderConsent.managed(key));
            assertTrue(ProviderConsent.disclosure(key).contains("https://"));
        }
        assertFalse(ProviderConsent.managed("youtube_lookup_enabled"));
    }
}
