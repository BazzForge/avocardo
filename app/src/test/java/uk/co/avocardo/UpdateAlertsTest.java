package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;
public class UpdateAlertsTest {
 @Test public void alertsRequireOptInAndPermission(){
  assertFalse(UpdateAlerts.eligible(false,true,120,0,121));
  assertFalse(UpdateAlerts.eligible(true,false,120,0,121));
  assertTrue(UpdateAlerts.eligible(true,true,120,0,121));
 }
 @Test public void notificationAndInstallerChannelGateIsExact(){
  assertTrue(GitHubUpdates.channelMatches(true,true));
  assertTrue(GitHubUpdates.channelMatches(false,false));
  assertFalse(GitHubUpdates.channelMatches(true,false));
  assertFalse(GitHubUpdates.channelMatches(false,true));
 }
 @Test public void noDuplicateOrDowngradeAlerts(){
  assertFalse(UpdateAlerts.eligible(true,true,120,121,121));
  assertFalse(UpdateAlerts.eligible(true,true,120,0,120));
  assertFalse(UpdateAlerts.eligible(true,true,120,0,119));
  assertTrue(UpdateAlerts.eligible(true,true,120,121,122));
 }
}
