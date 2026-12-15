package uk.co.avocardo;
import org.junit.Test;
import java.util.Base64;
import java.nio.charset.StandardCharsets;
import static org.junit.Assert.*;
public class HistoryExportTransferTest {
 @Test public void acceptsCompleteCsvAndRejectsInvalidNames(){
  HistoryExportTransfer t=new HistoryExportTransfer();
  byte[] b="\ufeffcard,label,seconds,count,detail,source,from,to,timezone,status,filters\r\n".getBytes(StandardCharsets.UTF_8);
  assertFalse(t.begin("csv","../private.csv",b.length));
  assertTrue(t.begin("csv","AvoCARDo-History-2026-12-01-to-2026-12-15.csv",b.length));
  assertTrue(t.append(Base64.getEncoder().encodeToString(b)));
  assertArrayEquals(b,t.finish().bytes);assertNull(t.finish());
 }
 @Test public void rejectsOversizeIncompleteAndWrongSignature(){
  HistoryExportTransfer t=new HistoryExportTransfer();String name="AvoCARDo-History-2026-12-01-to-2026-12-15.pdf";
  assertFalse(t.begin("pdf",name,HistoryExportTransfer.MAX+1));
  assertTrue(t.begin("pdf",name,10));assertTrue(t.append("YQ=="));assertNull(t.finish());
  assertTrue(t.begin("pdf",name,1));assertTrue(t.append("YQ=="));assertNull(t.finish());
  assertTrue(t.begin("pdf",name,1));assertFalse(t.append("YWJj"));assertNull(t.finish());
 }
}
