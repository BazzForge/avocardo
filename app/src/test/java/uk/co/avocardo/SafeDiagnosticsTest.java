package uk.co.avocardo;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class SafeDiagnosticsTest {
 @Test public void rawStringsAndNestedDataNeverLeaveSafeReport()throws Exception{
  JSONObject mqtt=new JSONObject().put("last_error","SECRET broker.example").put("connections_this_process",3)
    .put("last_successful_state_publish_ms",123456789L).put("password","SECRET");
  JSONObject media=new JSONObject().put("session_count",2).put("title","SECRET").put("url","https://private.example")
    .put("nested",new JSONObject().put("token","SECRET")).put("device_id","private-identifier");
  String report=SafeDiagnostics.report("0.6.3",35,false,true,true,true,true,true,false,false,true,
    "Connected SECRET broker.example",true,true,true,mqtt,media);
  JSONObject out=new JSONObject(report);
  assertEquals(19,out.length());
  assertEquals("connected",out.getString("mqtt_connection"));
  assertEquals(3,out.getInt("mqtt_connections_this_process"));
  assertTrue(out.getBoolean("has_published_this_process"));
  assertEquals(2,out.getInt("media_session_count"));
  assertFalse(report.contains("SECRET"));assertFalse(report.contains("example"));
  assertFalse(report.contains("private-identifier"));assertFalse(report.contains("123456789"));
 }
 @Test public void invalidCountersAndStatusAreNotEchoed()throws Exception{
  JSONObject data=new JSONObject().put("session_count","SECRET").put("connections_this_process",-1);
  JSONObject out=new JSONObject(SafeDiagnostics.report("private-version",35,true,false,false,false,false,false,false,false,
      true,"SECRET",false,false,false,data,data));
  assertEquals("unknown",out.getString("app_version"));
  assertEquals("waiting",out.getString("mqtt_connection"));
  assertEquals(0,out.getInt("media_session_count"));assertEquals(0,out.getInt("mqtt_connections_this_process"));
  assertEquals("off",SafeDiagnostics.connection(false,"Connected"));
 }
}
