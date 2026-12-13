package uk.co.avocardo;

/** Most informative result of one fallback scan. Never holds a controller, token or label. */
final class PlexNoticeCheck {
    private int stage;
    private String result = "no_plex_notice";
    private void record(int next, String value) {
        if (next > stage) {
            stage = next;
            result = value;
        }
    }
    void noToken() { record(1, "no_session_token"); }
    void wrongOwner() { record(2, "owner_mismatch"); }
    void noState() { record(3, "no_playback_state"); }
    void fail(String reason) { record(9, reason); }
    String result() { return result; }

    boolean accept(boolean titled, boolean playing, long position, float speed, long updated, long age) {
        if (!titled) record(4, "no_title");
        else if (!playing) record(5, "not_playing");
        else if (!PlexOverlayPolicy.notificationPlaybackFresh(true, position, speed, updated, age)) {
            if (updated<=0 || age<0 || age>30000) record(6, "invalid_or_stale_time");
            else record(7, "invalid_position_or_speed");
        } else {
            record(8, "fresh_controller");
            return true;
        }
        return false;
    }
}
