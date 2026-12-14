package uk.co.avocardo;

import android.content.SharedPreferences;

/** Device-local acknowledgement, separate from transferable provider settings. */
final class ProviderConsent {
    private static final int REVISION = 1;
    private ProviderConsent() {}
    static boolean legacyProfile() { return BuildConfig.LEGACY_PROVIDER_PROFILE; }
    static boolean historyAllowed(SharedPreferences prefs, org.json.JSONObject state) {
        String packageName=state.optString("package","");
        if(state.optBoolean("generic_media_provider",false) ||
           (!packageName.isEmpty() && MediaListener.app(packageName)==null))
            return GenericMediaPolicy.historyEnabled(prefs,packageName);
        if("plex_companion_timeline".equals(state.optString("playback_evidence")))
            return enabled(prefs,"plex_companion_enabled",false)&&enabled(prefs,"plex_reader_enabled",false)
                &&prefs.getBoolean("monitor",true)&&prefs.getBoolean("monitor_plex",true);
        if("AntennaPod".equals(state.optString("app")))return enabled(prefs,"monitor_antennapod",false)&&enabled(prefs,"antennapod_history_enabled",false);
        if("Smart AudioBook Player".equals(state.optString("app")))return enabled(prefs,"monitor_audiobook",false)&&enabled(prefs,"audiobook_history_enabled",false);
        return !"Spotify".equals(state.optString("app")) ||
            (legacyProfile() ||
             (enabled(prefs,"monitor_spotify",false)&&enabled(prefs,"spotify_history_enabled",false)));
    }
    static int revision() { return REVISION; }
    static boolean managed(String key) {
        switch (key) {
            case "metadata_enabled": case "tvmaze_enabled": case "plex_enabled": case "smarttube_history_artwork": case "smarttube_session_thumbnail": case "smarttube_id_thumbnail":
            case "monitor_spotify": case "spotify_history_enabled":
            case "monitor_antennapod": case "antennapod_history_enabled": case "monitor_audiobook": case "audiobook_history_enabled":
            case "tivimate_public_catalogue_enabled": case "tivimate_reader_enabled": case "plex_reader_enabled": case "plex_companion_enabled":
                return true;
            default: return false;
        }
    }
    static String disclosure(String key) {
        String detail;
        switch (key) {
            case "smarttube_id_thumbnail":
                detail="Fetches a public HTTPS YouTube thumbnail using the exact video ID exposed by SmartTube. No API key or title search is used. YouTube receives your device IP and video ID. The image is sent to your configured MQTT broker; retained messages and backups may keep it. Enable only if authorised. External images are not stored in the History thumbnail database.\nhttps://www.youtube.com/t/terms\nhttps://policies.google.com/privacy"; break;
            case "smarttube_session_thumbnail":
                detail="Fetches only the HTTPS thumbnail URL provided by the currently playing SmartTube session and matched to its video ID. YouTube receives your device IP and video ID. The image is displayed and sent to your configured MQTT broker; retained messages and backups may keep it. External artwork is not added to the History thumbnail database. No API key or title search is used. Enable only if authorised.\nhttps://www.youtube.com/t/terms\nhttps://policies.google.com/privacy"; break;
            case "smarttube_history_artwork":
                detail="Keeps small thumbnails from the local SmartTube media session in your Home Assistant viewing history. Your MQTT broker, Home Assistant Recorder and backups may retain these images. No external lookup or title search is performed. Enable only for artwork you are authorised to retain."; break;
            case "metadata_enabled":
                detail="TMDB receives media matching details and your API credential; returned metadata and artwork may be cached, displayed and sent through MQTT. Non-commercial API terms and attribution apply.\nhttps://www.themoviedb.org/terms-of-use\nhttps://www.themoviedb.org/privacy-policy"; break;
            case "tvmaze_enabled":
                detail="TVmaze receives television matching details. Returned metadata and artwork may be cached, displayed and sent through MQTT. API data is CC BY-SA; artwork rights are separate.\nhttps://www.tvmaze.com/api\nhttps://www.tvmaze.com/site/privacy"; break;
            case "plex_enabled":
                detail="Your configured HTTPS Plex server receives matching media IDs and your access token. Returned metadata and artwork may be cached and sent through MQTT. Use only an authorised server.\nhttps://www.plex.tv/about/privacy-legal/"; break;
            case "monitor_antennapod": case "monitor_audiobook":
                detail="Reads locally exposed Android audio-session titles, creator or album, timings and available artwork. Your configured MQTT broker and Home Assistant may retain these details. No external lookup or account is required."; break;
            case "antennapod_history_enabled": case "audiobook_history_enabled":
                detail="Records listening activity and duration locally and may synchronise it to Home Assistant. This is separate from live monitoring."; break;
            case "monitor_spotify":
                detail="Reads locally exposed Android media-session details including track, artist and artwork. MQTT and Home Assistant may retain these details. No Spotify Web API request is required.\nhttps://www.spotify.com/legal/\nhttps://www.spotify.com/legal/privacy-policy/"; break;
            case "spotify_history_enabled":
                detail="Records listening activity and duration locally and may synchronise it to Home Assistant. This is separate from live monitoring.\nhttps://www.spotify.com/legal/\nhttps://www.spotify.com/legal/privacy-policy/"; break;
            case "tivimate_public_catalogue_enabled":
                detail="Downloads external channel catalogue data and matched artwork. Channel information and artwork may be displayed or sent through MQTT. Catalogue licensing does not grant all logo rights.\nhttps://github.com/iptv-org/api\nhttps://github.com/iptv-org/database"; break;
            case "plex_companion_enabled":
                detail="Experimental read-only Plex player timeline on this device only (loopback HTTP, no credentials). Requires the local Plex accessibility reader to confirm foreground. Verified video details may enter local history and MQTT. No remote requests or playback commands.\nhttps://www.plex.tv/about/privacy-legal/"; break;
            case "plex_reader_enabled":
                detail="Optional local Plex playback controls reader. Android accessibility permission is required separately. Only visible Plex episode labels and playback timings are inspected; verified observations may be recorded locally and sent through MQTT. No server credentials, screenshots or remote actions.\nhttps://www.plex.tv/about/privacy-legal/"; break;
            case "tivimate_reader_enabled":
                detail="Uses Android accessibility permission to observe visible TiviMate playback labels. Observations may be sent to Home Assistant through MQTT. Enable only for content you are authorised to access.\nhttps://tivimate.com/terms-of-use\nhttps://tivimate.com/privacy-policy"; break;
            default: throw new IllegalArgumentException("Unknown provider");
        }
        return detail+"\n\nYou can disable this feature later. Previously stored data, retained MQTT messages and backups are not automatically deleted. Acknowledgement does not override provider terms.";
    }
    static String revisionKey(String key) { return "provider_consent_revision_" + key; }
    static boolean acknowledged(SharedPreferences prefs, String key) {
        return managed(key) && prefs.getInt(revisionKey(key), 0) == REVISION;
    }
    static boolean enabled(SharedPreferences prefs, String key, boolean legacyDefault) {
        if (!managed(key)) throw new IllegalArgumentException("Unknown provider");
        if (legacyProfile()) return prefs.getBoolean(key, legacyDefault);
        return acknowledged(prefs, key) && prefs.getBoolean(key, false);
    }
    static boolean accept(SharedPreferences prefs, String key) {
        if (!managed(key)) throw new IllegalArgumentException("Unknown provider");
        return prefs.edit().putInt(revisionKey(key), REVISION).putBoolean(key, true).commit();
    }
    static boolean revoke(SharedPreferences prefs, String key) {
        if (!managed(key)) throw new IllegalArgumentException("Unknown provider");
        boolean saved=prefs.edit().remove(revisionKey(key)).putBoolean(key, false).commit();
        if(saved&&"smarttube_id_thumbnail".equals(key))HistoryThumbnailCache.shared.clear();
        return saved;
    }
    static void invalidateRestored(SharedPreferences.Editor editor, String key) {
        if (!managed(key)) return;
        editor.remove(revisionKey(key)).putBoolean(key, false);
    }
}
