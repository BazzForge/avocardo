package uk.co.avocardo;

import org.junit.Test;
import static org.junit.Assert.*;

public class SmartTubeArtworkUriTest {
    private static final String ID="AbCdEf123_-";
    @Test public void restoresPublicThumbnailForExactVideoIdOnly() {
        assertEquals("https://i.ytimg.com/vi/"+ID+"/hqdefault.jpg",SmartTubeArtworkUri.exactIdThumbnail(ID));
        for(String invalid:new String[]{null,"","../bad/path","0123456789","AbCdEf123_?","https://i.ytimg.com/"})
            assertEquals("",SmartTubeArtworkUri.exactIdThumbnail(invalid));
    }
    @Test public void acceptsMatchingSessionImageAndRemovesQuery() {
        String url="https://i.ytimg.com/vi/"+ID+"/hqdefault.jpg";
        assertEquals(url,SmartTubeArtworkUri.canonical(url+"?sqp=tracking&rs=signature",ID));
        String webp="https://img.youtube.com/vi_webp/"+ID+"/mqdefault.webp";
        assertEquals(webp,SmartTubeArtworkUri.canonical(webp,ID));
    }
    @Test public void rejectsWrongVideoHostSchemeAndPath() {
        for(String url:new String[]{
            "https://i.ytimg.com/vi/01234567890/hqdefault.jpg",
            "https://i.ytimg.com.evil.example/vi/"+ID+"/hqdefault.jpg",
            "https://user@i.ytimg.com/vi/"+ID+"/hqdefault.jpg",
            "http://i.ytimg.com/vi/"+ID+"/hqdefault.jpg",
            "https://i.ytimg.com:444/vi/"+ID+"/hqdefault.jpg",
            "https://i.ytimg.com/vi/"+ID+"/../hqdefault.jpg",
            "https://i.ytimg.com/vi/"+ID+"/hqdefault.jpg#test",
            "https://i.ytimg.com/vi/"+ID+"/hqdefault.svg",
            "content://org.smarttube.stable/thumbnail"
        }) assertEquals(url,"",SmartTubeArtworkUri.canonical(url,ID));
        assertEquals("",SmartTubeArtworkUri.canonical(null,ID));
        assertEquals("",SmartTubeArtworkUri.canonical("https://i.ytimg.com/vi/"+ID+"/hqdefault.jpg",null));
    }
}
