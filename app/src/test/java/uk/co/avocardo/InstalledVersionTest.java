package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;

public class InstalledVersionTest {
    @Test public void channelLabelsDoNotAlterNumericVersion(){
        assertEquals("v0.9.26 Beta",InstalledVersion.display("0.9.26",true));
        assertEquals("v0.9.26",InstalledVersion.display("0.9.26",false));
        assertEquals(InstalledVersion.display(BuildConfig.VERSION_NAME,BuildConfig.BETA_BUILD),InstalledVersion.display());
    }
}
