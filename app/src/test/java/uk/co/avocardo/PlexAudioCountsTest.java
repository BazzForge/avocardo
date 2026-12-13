package uk.co.avocardo;

import static android.media.AudioAttributes.*;
import static org.junit.Assert.*;
import org.junit.Test;

public class PlexAudioCountsTest {
    @Test public void countsDoNotInferMusicFromOtherNonMovieMedia() {
        PlexAudioCounts counts = new PlexAudioCounts();
        counts.add(USAGE_MEDIA, CONTENT_TYPE_SPEECH);
        counts.add(USAGE_MEDIA, CONTENT_TYPE_UNKNOWN);
        counts.add(USAGE_ALARM, CONTENT_TYPE_MUSIC);
        counts.add(USAGE_GAME, CONTENT_TYPE_MOVIE);
        assertEquals(2, counts.media);
        assertEquals(0, counts.movie);
        assertEquals(0, counts.music);
        counts.add(USAGE_MEDIA, CONTENT_TYPE_MOVIE);
        counts.add(USAGE_MEDIA, CONTENT_TYPE_MUSIC);
        assertEquals(4, counts.media);
        assertEquals(1, counts.movie);
        assertEquals(1, counts.music);
    }

    @Test public void independentSamplesKeepBothOriginalCounts() {
        int[] types = {CONTENT_TYPE_MUSIC, -1, CONTENT_TYPE_MOVIE, -1, CONTENT_TYPE_MOVIE};
        for (int type : types) {
            PlexAudioCounts counts = new PlexAudioCounts();
            if (type >= 0) counts.add(USAGE_MEDIA, type);
            assertEquals(type < 0 ? 0 : 1, counts.media);
            assertEquals(type == CONTENT_TYPE_MOVIE ? 1 : 0, counts.movie);
            assertEquals(type == CONTENT_TYPE_MUSIC ? 1 : 0, counts.music);
        }
    }
}
