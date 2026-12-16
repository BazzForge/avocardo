package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;

public class DiscoveryRecoveryTest {
 @Test public void failedBirthRefreshRemainsIncompleteUntilSuccess(){
  DiscoveryRecovery discovery=new DiscoveryRecovery();
  assertTrue(discovery.due(0));assertFalse(discovery.begin());discovery.completed(0);
  discovery.signalBirth();
  assertFalse(discovery.due(29999));assertTrue(discovery.due(30000));
  assertTrue(discovery.begin());
  // Simulate a thrown config publish: completed() is never reached.
  assertTrue(discovery.due(33000));assertFalse(discovery.begin());
  discovery.completed(34000);
  assertFalse(discovery.due(35000));assertTrue(discovery.due(1834000));
 }
 @Test public void newBirthDuringPublishIsNotLostAndIsRateLimited(){
  DiscoveryRecovery discovery=new DiscoveryRecovery();
  assertFalse(discovery.begin());
  discovery.signalBirth();
  discovery.completed(1000);
  assertFalse(discovery.due(30999));
  assertTrue(discovery.due(31000));assertTrue(discovery.begin());
  discovery.completed(32000);
  assertFalse(discovery.due(62000));
 }
 @Test public void destinationChangeRequiresCompleteDiscoveryAgain(){
  DiscoveryRecovery discovery=new DiscoveryRecovery();
  discovery.begin();discovery.completed(5000);
  assertFalse(discovery.due(6000));
  discovery.reset();
  assertTrue(discovery.due(6000));
 }
}
