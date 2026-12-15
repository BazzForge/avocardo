package uk.co.avocardo;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class ArtworkQueueTest {
 @Test public void rejectedRequestCanBeRetried(){
  Set<String> active=ConcurrentHashMap.newKeySet();
  assertFalse(ArtworkQueue.submit(activeTask->{throw new RejectedExecutionException();},active,"first",()->{}));
  assertTrue(active.isEmpty());
  AtomicInteger ran=new AtomicInteger();
  assertTrue(ArtworkQueue.submit(Runnable::run,active,"first",ran::incrementAndGet));
  assertEquals(1,ran.get());assertTrue(active.isEmpty());
 }
 @Test public void duplicateIsNotQueuedAndCompletionReleasesKey(){
  Set<String> active=ConcurrentHashMap.newKeySet();
  java.util.List<Runnable> pending=new java.util.ArrayList<>();
  assertTrue(ArtworkQueue.submit(pending::add,active,"first",()->{}));
  assertFalse(ArtworkQueue.submit(pending::add,active,"first",()->{}));
  assertEquals(1,pending.size());pending.get(0).run();assertTrue(active.isEmpty());
 }
}
