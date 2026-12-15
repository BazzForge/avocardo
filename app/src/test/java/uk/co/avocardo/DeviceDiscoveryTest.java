package uk.co.avocardo;

import java.nio.charset.StandardCharsets;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class DeviceDiscoveryTest {
    private static final String ID="ac_0123456789abcdef";
    private static byte[] config(String id,String name,String prefix)throws Exception{
        return new JSONObject().put("unique_id",id+"_state")
            .put("state_topic",prefix+"/"+id+"/state").put("availability_topic",prefix+"/"+id+"/availability")
            .put("device",new JSONObject().put("identifiers",new JSONArray().put(id)).put("name",name))
            .toString().getBytes(StandardCharsets.UTF_8);
    }
    @Test public void currentAndLegacyDiscovery()throws Exception{
        DeviceDirectory.Entry entry=DeviceDiscovery.parse("homeassistant/sensor/"+ID+"/state/config",config(ID,"Lounge TV AvoCARDo","avocardo"));
        assertEquals(ID,entry.id);assertEquals("Lounge TV",entry.name);
        String legacy="mb_1111111111111111";
        entry=DeviceDiscovery.parse("homeassistant/sensor/"+legacy+"/state/config",config(legacy,"Phone Media Bridge","mediabridge"));
        assertEquals(legacy,entry.id);assertEquals("Phone",entry.name);
    }
    @Test public void rejectsUnrelatedAndMismatchedRecords()throws Exception{
        byte[] valid=config(ID,"TV AvoCARDo","avocardo");
        assertNull(DeviceDiscovery.parse("homeassistant/sensor/unrelated/state/config",valid));
        assertNull(DeviceDiscovery.parse("homeassistant/sensor/"+ID+"/title/config",valid));
        assertNull(DeviceDiscovery.parse("homeassistant/sensor/mb_1111111111111111/state/config",valid));
        assertNull(DeviceDiscovery.parse("homeassistant/sensor/"+ID+"/state/config",new byte[16385]));
        JSONObject wrong=new JSONObject(new String(valid,StandardCharsets.UTF_8));
        wrong.put("availability_topic","other/topic");
        assertNull(DeviceDiscovery.parse("homeassistant/sensor/"+ID+"/state/config",wrong.toString().getBytes(StandardCharsets.UTF_8)));
    }
}
