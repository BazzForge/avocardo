package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;

public class ThumbnailRequestScopeTest {
 @Test public void currentConsentedTargetOnly(){
  assertTrue(YoutubeMetadata.requestCurrent(false,4,4,"same","same",true));
  assertFalse(YoutubeMetadata.requestCurrent(false,4,4,"same","same",false));
  assertFalse(YoutubeMetadata.requestCurrent(true,4,4,"same","same",true));
  assertFalse(YoutubeMetadata.requestCurrent(false,4,5,"same","same",true));
  assertFalse(YoutubeMetadata.requestCurrent(false,4,4,"old","new",true));
  assertFalse(YoutubeMetadata.requestCurrent(false,4,4,"","",true));
 }
}
