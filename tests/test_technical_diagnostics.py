"""Static wiring checks for on-demand private technical media data."""
from pathlib import Path
import unittest

JAVA = Path(__file__).resolve().parents[1] / "app/src/main/java/uk/co/avocardo"


class TechnicalDiagnosticsWiring(unittest.TestCase):
    def test_normal_media_sample_does_not_build_private_session_json(self):
        listener = (JAVA / "MediaListener.java").read_text()
        sample = listener.split("private JSONArray sample(boolean detailed){", 1)[1]
        self.assertIn("JSONArray raw=detailed?new JSONArray():null;", sample)
        self.assertIn("if(i!=0&&raw==null)continue;", sample)
        self.assertLess(sample.index("if(raw!=null){"), sample.index("JSONObject d=new JSONObject();"))
        self.assertIn("redactKey(k)", sample)
        self.assertIn('put(d,"session_extras",bundle(c.getExtras()))', sample)
        self.assertIn('put(d,"playback_extras",bundle(p.getExtras()))', sample)
        self.assertIn("return detailed?new JSONArray():null;", sample)
        self.assertIn("boolean detailed=technicalDemand.needsRaw();", listener)
        self.assertIn("if(detailed)technicalCaptureAttempts++;", listener)

    def test_mqtt_history_and_capture_fingerprint_not_dependent_on_private_json(self):
        listener = (JAVA / "MediaListener.java").read_text()
        snapshot = listener.split("static class Snapshot {", 1)[1].split("onListenerConnected()", 1)[0]
        self.assertNotIn("JSONArray", snapshot)
        self.assertIn("Snapshot next=new Snapshot(current,art,plexPosters[0],plexPosters[1])", listener)
        self.assertIn('+"|"+sessions.size()+"|"+', listener)
        self.assertIn("if(mqtt!=null)mqtt.offer(next,true);", listener)
        self.assertIn("if(deviceHistory!=null)deviceHistory.offer(next);", listener)
        self.assertIn("for(MediaController c:sessions){", listener)  # competing-playback check remains

    def test_raw_storage_released_on_hide_and_one_shot(self):
        listener = (JAVA / "MediaListener.java").read_text()
        self.assertIn("if(technicalDemand.setVisible(owner,visible)){\n            visibleTechnical=null;", listener)
        self.assertIn("if(technicalDemand.cancel(owner))visibleTechnical=null;", listener)
        self.assertIn("visibleTechnical=technicalDemand.viewing()?raw:null;", listener)
        self.assertIn("technicalDemand.takeReport()", listener)
        self.assertIn('finishTechnical(null,"Media listener unavailable")', listener)

    def test_full_report_preserves_schema_and_marks_unavailable_sessions(self):
        listener = (JAVA / "MediaListener.java").read_text()
        export = listener.split("private static String export(", 1)[1]
        for name in ("note", "status", "mqtt", "current", "sessions", "recent_changes"):
            self.assertIn('put(o,"'+name+'"', export)
        self.assertIn('if(raw==null)put(o,"sessions_status",unavailable);', export)
        self.assertIn('put(o,"sessions_status","Monitoring paused")', export)
        self.assertIn("listener.requestCapture();", listener)
        self.assertIn('completion.accept(export(latest,null,"Media listener unavailable"))', listener)

    def test_activity_lifetime_cancels_demand_and_safe_report_stays_separate(self):
        activity = (JAVA / "MainActivity.java").read_text()
        self.assertIn('uiResumed&&!drawerOpen&&!isDestroyed()&&"Diagnostics & updates".equals(currentPage)', activity)
        self.assertIn("MediaListener.technicalVisible(technicalOwner,visible&&showRaw);", activity)
        self.assertIn("MediaListener.cancelTechnical(technicalOwner);fullReportPending=false;", activity)
        self.assertIn('if((!visible||!showRaw)&&raw!=null)setTextIfChanged(raw,"");', activity)
        self.assertIn("drawerOpen=true;handler.removeCallbacks(update);syncTechnicalDiagnostics();", activity)
        self.assertIn("private void restartUiRefresh(){\n        syncTechnicalDiagnostics();", activity)
        self.assertIn("uiResumed=false;syncTechnicalDiagnostics();releasePlayerArtwork();", activity)
        self.assertIn("uiResumed=false;syncTechnicalDiagnostics();handler.removeCallbacksAndMessages(null);", activity)
        preview = activity.split("private void previewDiagnostics(", 1)[1].split("private void showDiagnosticReport(", 1)[0]
        self.assertIn("if(full){", preview)
        self.assertIn("MediaListener.requestTechnicalReport(technicalOwner", preview)
        self.assertIn("try{report=safeDiagnostics();}", preview)
        self.assertIn("if(!technicalPageVisible())return;", preview)
        self.assertIn('if(full)ScreenshotPolicy.apply(this,dialog.getWindow(),true);', activity)


if __name__ == "__main__":
    unittest.main()
