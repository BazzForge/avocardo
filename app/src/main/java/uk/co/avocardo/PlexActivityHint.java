package uk.co.avocardo;

import org.json.JSONObject;

/** Presentation only. Device audio configurations do not identify the player. */
final class PlexActivityHint {
    private PlexActivityHint() {}

    static boolean themeWorkaround(JSONObject state,long ageMs) {
        return "Movie audio detected · source unconfirmed".equals(describe(state,ageMs))
            &&"no_plex_notice".equals(state.optString("plex_notification_check"));
    }

    static String describe(JSONObject state, long ageMs) {
        long foregroundAge = state.optLong("plex_foreground_age_ms", -1);
        if (ageMs < 0 || ageMs > 15000 || foregroundAge < 0 || foregroundAge > 5000
                || !"idle".equals(state.optString("state")) || !state.optString("app").isEmpty()
                || state.optInt("session_count", -1) != 0 || state.optInt("android_session_count", -1) != 0
                || state.optInt("android_plex_session_count", -1) != 0
                || !state.optBoolean("plex_monitor_enabled", false)
                || !"episode_unavailable".equals(state.optString("plex_reader_status"))
                || !"anonymous_device_activity".equals(state.optString("plex_audio_probe"))) return "";
        int media = state.optInt("plex_audio_media_count", -1);
        int movie = state.optInt("plex_audio_movie_count", -1);
        if (media == 1 && movie == 1) return "Movie audio detected · source unconfirmed";
        if (media == 0 && movie == 0) return "No media audio detected";
        return "";
    }
}
