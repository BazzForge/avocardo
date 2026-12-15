package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;
public class RemoteLocatorTest {
    @Test public void acceptsOnlyExactFreshPayload(){
        byte[] press="PRESS".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(RemoteLocator.validMessage(press,false,false));
        assertFalse(RemoteLocator.validMessage(press,true,false));
        assertFalse(RemoteLocator.validMessage(press,false,true));
        assertFalse(RemoteLocator.validMessage("intent:anything".getBytes(java.nio.charset.StandardCharsets.UTF_8),false,false));
        assertFalse(RemoteLocator.validMessage("PRESS ".getBytes(java.nio.charset.StandardCharsets.UTF_8),false,false));
    }
}
