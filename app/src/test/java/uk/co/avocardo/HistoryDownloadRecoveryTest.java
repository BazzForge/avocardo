package uk.co.avocardo;
import org.junit.Test;
import static org.junit.Assert.*;
public class HistoryDownloadRecoveryTest {
 @Test public void incompleteAndBusyBatchesRemainEligibleForRecovery(){
  for(int count=-1;count<4;count++)assertFalse(HistorySnapshotPolicy.batchComplete(count));
  assertTrue(HistorySnapshotPolicy.batchComplete(4));
 }
 @Test public void recoveryRespectsOneMinuteCooldown(){
  assertFalse(HistorySnapshotPolicy.downloadDue(true,59999,0,0,0));
  assertTrue(HistorySnapshotPolicy.downloadDue(true,60000,0,0,0));
  assertFalse(HistorySnapshotPolicy.downloadDue(false,60000,0,0,0));
  assertTrue(HistorySnapshotPolicy.downloadDue(false,300000,0,0,0));
 }
 @Test public void userMessagesDistinguishZeroPartialAndComplete(){
  assertTrue(HistorySnapshotPolicy.batchMessage(-1).contains("already"));
  assertTrue(HistorySnapshotPolicy.batchMessage(0).contains("No summaries"));
  assertTrue(HistorySnapshotPolicy.batchMessage(2).contains("2 of 4"));
  assertTrue(HistorySnapshotPolicy.batchMessage(4).contains("up to date"));
  assertTrue(HistorySnapshotPolicy.batchMessage(0).contains("Previous downloads are kept"));
 }
}
