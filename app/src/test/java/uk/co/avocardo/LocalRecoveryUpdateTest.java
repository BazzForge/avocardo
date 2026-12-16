package uk.co.avocardo;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class LocalRecoveryUpdateTest {
    private static final String SHA="bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
    private static final String SOURCE="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private static JSONObject fixture()throws Exception{
        JSONObject hashes=new JSONObject();
        JSONArray assets=new JSONArray();
        long id=100;
        for(String name:new String[]{"AvoCARDo-v0.3.3.apk","AvoCARDo-v0.3.3-source.zip","SHA256SUMS"}){
            hashes.put(name,SHA);
            assets.put(new JSONObject().put("id",++id).put("name",name).put("state","uploaded").put("digest","sha256:"+SHA).put("size",200));
        }
        JSONObject manifest=new JSONObject().put("version","0.3.3").put("version_code",97)
            .put("source_commit",SOURCE).put("apk_sha256",SHA).put("signer_sha256",GitHubUpdates.CERT)
            .put("archive_readback_verified",true).put("assets",hashes).put("notes","Fixture");
        return new JSONObject().put("id",200).put("tag_name","v0.3.3")
            .put("target_commitish",SOURCE).put("draft",false).put("prerelease",false)
            .put("assets",assets).put("body",GitHubUpdates.MARKER+manifest);
    }
    private static GitHubUpdates.Candidate select(JSONObject r){return GitHubUpdates.discover("0.3.2",96,new JSONArray().put(r));}
    @Test public void exactArchiveSelected()throws Exception{
        GitHubUpdates.Candidate c=select(fixture());
        assertNotNull(c);assertEquals("0.3.3",c.version);assertEquals(97,c.code);assertEquals(101,c.asset);
        assertEquals(200,c.size);assertEquals(SHA,c.sha256);assertEquals("Fixture",c.notes);
    }
    @Test public void compareBothVersions()throws Exception{
        JSONArray releases=new JSONArray().put(fixture());
        assertNull(GitHubUpdates.discover("0.3.3",96,releases));
        assertNull(GitHubUpdates.discover("0.3.2",97,releases));
        assertNull(GitHubUpdates.discover("0.3.4",98,releases));
        assertTrue(GitHubUpdates.compare("0.3.10","0.3.9")>0);
    }
    @Test public void incompleteOrUnapprovedArchiveRejected()throws Exception{
        JSONObject r=fixture();r.put("body","Awaiting verification");assertNull(select(r));
        r=fixture();r.getJSONArray("assets").remove(1);assertNull(select(r));
        r=fixture();r.getJSONArray("assets").getJSONObject(1).put("state","starter");assertNull(select(r));
        r=fixture();r.getJSONArray("assets").getJSONObject(1).put("digest","sha256:bad");assertNull(select(r));
        r=fixture();r.put("target_commitish","cccccccccccccccccccccccccccccccccccccccc");assertNull(select(r));
        r=fixture();r.put("prerelease",true);assertNull(select(r));
        r=fixture();r.put("draft",true);assertNull(select(r));
    }
    @Test public void duplicateAndOversizeRejected()throws Exception{
        JSONObject r=fixture();r.getJSONArray("assets").put(r.getJSONArray("assets").getJSONObject(0));assertNull(select(r));
        r=fixture();r.getJSONArray("assets").getJSONObject(0).put("size",ApkReview.MAX_BYTES+1);assertNull(select(r));
        r=fixture();assertNull(GitHubUpdates.discover("0.3.2",96,new JSONArray().put(r).put(r)));
    }
    @Test public void exactBytesRequired()throws Exception{
        GitHubUpdates.Candidate c=select(fixture());assertNotNull(c);
        assertTrue(GitHubUpdates.validDownload(200,SHA,c));
        assertFalse(GitHubUpdates.validDownload(199,SHA,c));
        assertFalse(GitHubUpdates.validDownload(200,"bad",c));
    }
    @Test public void friendlyReleaseNotesAreVersionSpecific() throws Exception{
        JSONObject notes=new JSONObject().put("0.4.3",new JSONArray().put("Refresh Welcome").put("Simpler updates")).put("0.4.2",new JSONArray().put("History layout"));
        assertEquals("• Refresh Welcome\n\n• Simpler updates",GitHubUpdates.releaseNotes(notes.toString(),"0.4.3"));
        assertEquals("• History layout",GitHubUpdates.releaseNotes(notes.toString(),"0.4.2"));
        assertEquals("",GitHubUpdates.releaseNotes(notes.toString(),"0.4.4"));
    }
    @Test public void malformedReleaseNotesDoNotBecomeTrustedContent() throws Exception{
        assertEquals("",GitHubUpdates.releaseNotes("not json","0.4.3"));
        assertEquals("",GitHubUpdates.releaseNotes(new JSONObject().put("0.4.3",new JSONArray().put(42)).toString(),"0.4.3"));
        assertEquals("",GitHubUpdates.releaseNotes(new JSONObject().put("0.4.3",new JSONArray().put("bad\ncontrol")).toString(),"0.4.3"));
        assertEquals("",GitHubUpdates.releaseNotes(new JSONObject().put("0.4.3",new JSONArray().put(new String(new char[301]).replace('\0','x'))).toString(),"0.4.3"));
    }
    @Test public void notesEndpointPinsExactReleaseRevision(){
        assertEquals("/contents/app/src/main/assets/release-notes.json?ref="+SOURCE,GitHubUpdates.notesPath(SOURCE));
        try{GitHubUpdates.notesPath("main");fail("Mutable ref accepted");}catch(IllegalArgumentException expected){}
        try{GitHubUpdates.notesPath(SOURCE+"&ref=main");fail("Query injection accepted");}catch(IllegalArgumentException expected){}
    }
    private static JSONObject betaFixture()throws Exception{
        JSONObject m=new JSONObject().put("channel","beta").put("version","0.3.4").put("version_code",98)
            .put("source_commit",SOURCE).put("apk_sha256",SHA).put("signer_sha256",GitHubUpdates.CERT)
            .put("ci_run",123).put("device_deployment",false);
        JSONArray a=new JSONArray();
        a.put(new JSONObject().put("id",201).put("name","AvoCARDo-v0.3.4-beta.apk").put("state","uploaded").put("digest","sha256:"+SHA).put("size",200));
        a.put(new JSONObject().put("id",202).put("name","SHA256SUMS").put("state","uploaded").put("digest","sha256:"+SHA).put("size",92));
        return new JSONObject().put("id",300).put("tag_name","v0.3.4-beta").put("target_commitish",SOURCE)
            .put("draft",false).put("prerelease",true).put("assets",a)
            .put("body",GitHubUpdates.BETA_MARKER+m+"\n\nExperimental Samsung test build.");
    }
    @Test public void betaRequiresExplicitOptIn()throws Exception{
        JSONArray releases=new JSONArray().put(fixture()).put(betaFixture());
        assertFalse(GitHubUpdates.discover("0.3.2",96,releases).beta);
        GitHubUpdates.Candidate beta=GitHubUpdates.discover("0.3.2",96,releases,true);
        assertTrue(beta.beta);assertEquals("0.3.4",beta.version);assertEquals("v0.3.4 Beta",beta.displayVersion());
        assertNull(GitHubUpdates.discover("0.3.4",98,releases,true));
    }
    @Test public void selectedChannelNeverFallsBackToOtherChannel()throws Exception{
        assertNull(GitHubUpdates.discover("0.3.2",96,new JSONArray().put(fixture()),true));
        assertNull(GitHubUpdates.discover("0.3.2",96,new JSONArray().put(betaFixture()),false));
        JSONObject higherStable=new JSONObject(fixture().toString().replace("0.3.3","0.3.5"));
        JSONObject manifest=new JSONObject(higherStable.getString("body").substring(GitHubUpdates.MARKER.length()));
        manifest.put("version_code",99);
        higherStable.put("body",GitHubUpdates.MARKER+manifest);
        JSONArray both=new JSONArray().put(higherStable).put(betaFixture());
        assertEquals("0.3.4",GitHubUpdates.discover("0.3.2",96,both,true).version);
        assertEquals("0.3.5",GitHubUpdates.discover("0.3.2",96,both,false).version);
        assertNull(GitHubUpdates.discover("0.3.4",98,both,true));
    }
    @Test public void betaRejectsDraftWrongDigestWrongSourceAndDuplicate()throws Exception{
        JSONObject b=betaFixture();b.put("draft",true);
        assertNull(GitHubUpdates.discover("0.3.2",96,new JSONArray().put(b),true));
        b=betaFixture();b.getJSONArray("assets").getJSONObject(0).put("digest","sha256:bad");
        assertNull(GitHubUpdates.discover("0.3.2",96,new JSONArray().put(b),true));
        b=betaFixture();b.put("target_commitish","main");
        assertNull(GitHubUpdates.discover("0.3.2",96,new JSONArray().put(b),true));
        b=betaFixture();
        assertNull(GitHubUpdates.discover("0.3.2",96,new JSONArray().put(b).put(b),true));
    }
    @Test public void redirectsRestricted(){
        assertTrue(GitHubUpdates.allowedRedirect("https://release-assets.githubusercontent.com/path?sig=fixture"));
        assertTrue(GitHubUpdates.allowedRedirect("https://objects.githubusercontent.com/path"));
        for(String bad:new String[]{"http://objects.githubusercontent.com/path","https://objects.githubusercontent.com.evil.invalid/path",
            "https://user@objects.githubusercontent.com/path","https://objects.githubusercontent.com:444/path","https://api.github.com/path","https://127.0.0.1/path"})
            assertFalse(bad,GitHubUpdates.allowedRedirect(bad));
    }
}
