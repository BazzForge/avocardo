package uk.co.avocardo;

import java.util.LinkedHashMap;
import org.junit.Test;
import static org.junit.Assert.*;

public class DeviceDirectoryTest {
    @Test public void roundTripAndLegacyIdentity()throws Exception{
        LinkedHashMap<String,DeviceDirectory.Entry> entries=DeviceDirectory.decode("{\"ac_0123456789abcdef\":\"Lounge TV\",\"mb_1111111111111111\":\"Phone\"}");
        assertEquals(2,entries.size());
        assertEquals("Lounge TV",entries.get("ac_0123456789abcdef").name);
        assertEquals("Phone",DeviceDirectory.decode(DeviceDirectory.encode(entries)).get("mb_1111111111111111").name);
    }
    @Test public void rejectInvalidIdAndName()throws Exception{
        for(String raw:new String[]{"{\"bad\":\"TV\"}","{\"ac_0123456789abcdef\":5}","{\"ac_0123456789abcdef\":\"  \"}"}){
            try{DeviceDirectory.decode(raw);fail("Invalid directory accepted");}
            catch(IllegalArgumentException expected){}
        }
    }
    @Test public void boundedDirectory()throws Exception{
        org.json.JSONObject data=new org.json.JSONObject();
        for(int i=0;i<65;i++)data.put(String.format(java.util.Locale.ROOT,"ac_%016x",i),"TV");
        try{DeviceDirectory.decode(data.toString());fail("Oversized directory accepted");}
        catch(IllegalArgumentException expected){}
    }
}
