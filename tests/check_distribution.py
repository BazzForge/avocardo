"""Offline structural preflight; does not claim HACS compatibility."""
import json
import xml.etree.ElementTree as ET
from pathlib import Path

root = Path(__file__).resolve().parents[1]
domain = root / "custom_components" / "viewmetry_history"
manifest = json.loads((domain / "manifest.json").read_text())
assert manifest["domain"] == domain.name
assert manifest["config_flow"] is True
assert manifest["version"]
for name in ("__init__.py", "config_flow.py", "sensor.py", "strings.json", "translations/en.json"):
    assert (domain / name).is_file(), name
for p in domain.rglob("*.py"):
    compile(p.read_text(), str(p), "exec")
strings = json.loads((domain / "strings.json").read_text())
translations = json.loads((domain / "translations/en.json").read_text())
assert strings == translations, "English translation differs from strings.json"
hacs = json.loads((root / "hacs.json").read_text())
assert hacs["name"] == manifest["name"]
domains = {p.parent.name for p in (root / "custom_components").glob("*/manifest.json")}
assert domains in ({"viewmetry_history"}, {"viewmetry_history", "avocardo_history"})
for filename in ("viewmetry-card.js", "viewmetry-history-card.js"):
    assert (root / "home-assistant-card" / filename).is_file()
print("PASS: local integration and distribution structure (not full HACS validation)")

# Static release-gate checks, not a network or device test.
java = root / "app/src/main/java/uk/co/avocardo"
assert "static boolean externalLookupsAllowed(){return false;}" in (java / "YoutubeLookup.java").read_text()
for filename in ("YoutubeMetadata.java", "ConnectionChecks.java"):
    assert "if(!YoutubeLookup.externalLookupsAllowed())" in (java / filename).read_text()
assert 'if(!externalLookupsAllowed())' in (java / "YoutubeLookup.java").read_text()
assert 'toggle(videoApi,' not in (java / "MainActivity.java").read_text()
assert 'if(!externalLookupsAllowed())throw new java.io.IOException' in (java / "YoutubeLookup.java").read_text()
assert 'YoutubeLookup.externalLookupsAllowed()?MetadataEnricher.art(' in (java / "YoutubeMetadata.java").read_text()
assert '"metadata_license"' in (java / "MqttBridge.java").read_text()
print("PASS: YouTube external request release gates present at both entry and network call; metadata licence discovery present")

# The OS backup transports must exclude the full app sandbox. Explicit encrypted
# export and LAN pairing are app workflows and do not use either transport.
android = "{http://schemas.android.com/apk/res/android}"
main = root / "app/src/main"
application = ET.parse(main / "AndroidManifest.xml").getroot().find("application")
assert application.get(android + "allowBackup") == "false"
assert application.get(android + "fullBackupContent") == "false"
assert application.get(android + "dataExtractionRules") == "@xml/data_extraction_rules"
rules = ET.parse(main / "res/xml/data_extraction_rules.xml").getroot()
domains = {
    "root", "file", "database", "sharedpref", "external",
    "device_root", "device_file", "device_database", "device_sharedpref",
}
assert rules.tag == "data-extraction-rules"
assert [transport.tag for transport in rules] == ["cloud-backup", "device-transfer"]
for transport in rules:
    assert len(transport) == len(domains)
    assert all(rule.tag == "exclude" and rule.get("path") == "." for rule in transport)
    assert {rule.get("domain") for rule in transport} == domains
print("PASS: automatic cloud backup and device transfers exclude all app data domains")
