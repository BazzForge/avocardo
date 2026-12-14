package uk.co.avocardo;

import org.junit.Test;
import static org.junit.Assert.*;

public class GenericMediaPolicyTest {
    private static final String PLAYER = "org.example.player";

    @Test public void discoveryRequiresValidUnknownPackageAndMediaEvidence() {
        assertTrue(GenericMediaPolicy.discoverable(PLAYER,false,true,true,false,false));
        assertTrue(GenericMediaPolicy.discoverable(PLAYER,false,true,false,true,false));
        assertTrue(GenericMediaPolicy.discoverable(PLAYER,false,true,false,false,true));
        assertFalse(GenericMediaPolicy.discoverable(PLAYER,true,true,true,false,false));
        assertFalse(GenericMediaPolicy.discoverable(PLAYER,false,false,true,false,false));
        assertFalse(GenericMediaPolicy.discoverable(PLAYER,false,true,false,false,false));
        for(String invalid : new String[]{null,"","uk.co.avocardo","bad package","one","org..player","org/player","org.player\n"}) {
            assertFalse(GenericMediaPolicy.discoverable(invalid,false,true,true,false,false));
            assertFalse(GenericMediaPolicy.monitorAllowed(invalid,true,true));
        }
    }

    @Test public void everyConsentCombinationFailsClosedUnlessAllRequiredFlagsAreSet() {
        for(int flags=0;flags<16;flags++) {
            boolean enabled=(flags&1)!=0, acknowledged=(flags&2)!=0;
            boolean history=(flags&4)!=0, historyAcknowledged=(flags&8)!=0;
            assertEquals((flags&3)==3,GenericMediaPolicy.monitorAllowed(PLAYER,enabled,acknowledged));
            assertEquals(flags==15,GenericMediaPolicy.historyAllowed(PLAYER,enabled,acknowledged,history,historyAcknowledged));
        }
        assertFalse(GenericMediaPolicy.historyAllowed(null,true,true,true,true));
    }
    @Test public void classificationOnlyUsesExplicitRecognizedLabels(){
        assertEquals("podcast",GenericMediaPolicy.classify(" Podcasts "));
        assertEquals("audiobook",GenericMediaPolicy.classify("AUDIO BOOK"));
        assertEquals("film",GenericMediaPolicy.classify("movie"));
        assertEquals("music",GenericMediaPolicy.classify("Music"));
        assertEquals("video",GenericMediaPolicy.classify("video"));
        for(String input:new String[]{null,"","Drama","Rock","podcast episode","unknown"})
            assertEquals("other",GenericMediaPolicy.classify(input));
    }

    @Test public void deviceLocalPermissionLifecycle(){
        java.util.Map<String,Object> values=new java.util.HashMap<>();
        android.content.SharedPreferences prefs=(android.content.SharedPreferences)java.lang.reflect.Proxy.newProxyInstance(
            android.content.SharedPreferences.class.getClassLoader(),new Class[]{android.content.SharedPreferences.class},(proxy,method,args)->{
                switch(method.getName()){
                    case "getBoolean": case "getInt": case "getString": return values.getOrDefault(args[0],args[1]);
                    case "edit":
                        java.util.Map<String,Object> pending=new java.util.HashMap<>();
                        return java.lang.reflect.Proxy.newProxyInstance(android.content.SharedPreferences.Editor.class.getClassLoader(),new Class[]{android.content.SharedPreferences.Editor.class},(editor,m,a)->{
                            switch(m.getName()){
                                case "putBoolean": case "putInt": case "putString": pending.put((String)a[0],a[1]);return editor;
                                case "remove": pending.put((String)a[0],null);return editor;
                                case "commit": pending.forEach((k,v)->{if(v==null)values.remove(k);else values.put(k,v);});return true;
                                default:throw new UnsupportedOperationException(m.getName());
                            }
                        });
                    default:throw new UnsupportedOperationException(method.getName());
                }
            });
        assertFalse(GenericMediaPolicy.enabled(prefs,PLAYER));
        assertFalse(GenericMediaPolicy.setHistory(prefs,PLAYER,true));
        assertTrue(GenericMediaPolicy.setMonitoring(prefs,PLAYER,true));
        assertTrue(GenericMediaPolicy.enabled(prefs,PLAYER));
        assertFalse(GenericMediaPolicy.historyEnabled(prefs,PLAYER));
        assertTrue(GenericMediaPolicy.setHistory(prefs,PLAYER,true));
        assertTrue(GenericMediaPolicy.historyEnabled(prefs,PLAYER));
        assertFalse(GenericMediaPolicy.enabled(prefs,"org.example.second"));
        assertFalse(GenericMediaPolicy.setCategory(prefs,PLAYER,"invalid"));
        assertTrue(GenericMediaPolicy.setCategory(prefs,PLAYER,"audiobook"));
        assertEquals("audiobook",GenericMediaPolicy.classify(prefs,PLAYER,"music"));
        assertTrue(GenericMediaPolicy.setMonitoring(prefs,PLAYER,false));
        assertFalse(GenericMediaPolicy.historyEnabled(prefs,PLAYER));
        assertEquals("auto",GenericMediaPolicy.category(prefs,PLAYER));
        assertTrue(GenericMediaPolicy.setMonitoring(prefs,PLAYER,true));
        assertFalse(GenericMediaPolicy.historyEnabled(prefs,PLAYER));
    }
}
