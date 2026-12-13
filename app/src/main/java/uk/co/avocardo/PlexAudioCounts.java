package uk.co.avocardo;

import android.media.AudioAttributes;

/** Anonymous device-wide counters for one authorised foreground observation. */
final class PlexAudioCounts {
    int media;
    int movie;
    int music;

    void add(int usage, int contentType) {
        if (usage != AudioAttributes.USAGE_MEDIA) return;
        media++;
        if (contentType == AudioAttributes.CONTENT_TYPE_MOVIE) movie++;
        if (contentType == AudioAttributes.CONTENT_TYPE_MUSIC) music++;
    }
}
