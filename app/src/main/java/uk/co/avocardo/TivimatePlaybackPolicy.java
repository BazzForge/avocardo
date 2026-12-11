package uk.co.avocardo;

/** Conservative, independently testable fallback policy; no raw accessibility text. */
final class TivimatePlaybackPolicy {
    static final long LIVE_DEFAULT_MAX_AGE = 60000L;
    static boolean sameFreshPackage(String observed, String current, long observedAt, long now, long limit) {
        return ("ar.tvplayer.tv".equals(observed) || "ar.tvplayer.mobile".equals(observed))
            && observed.equals(current) && observedAt > 0 && now >= observedAt
            && now - observedAt <= limit;
    }
    static boolean hiddenLive(boolean foregroundFresh, boolean emptyCompleteScan, String observed,
                              String current, long observedAt, long now, long limit) {
        return foregroundFresh && emptyCompleteScan &&
            sameFreshPackage(observed,current,observedAt,now,limit);
    }
    static boolean rejectSuspectLive(boolean vodShapedTitle, boolean verifiedSchedule) {
        return vodShapedTitle && !verifiedSchedule;
    }
    // Only narrowly recognised, explicit transport action labels. Never return arbitrary node text.
    static String transportLabel(CharSequence label){
        if(label==null||label.length()>40)return "none";
        String s=label.toString().trim().toLowerCase(java.util.Locale.ROOT);
        if(s.equals("play")||s.equals("resume")||s.equals("resume playback")||s.equals("play video"))return "play";
        if(s.equals("pause")||s.equals("pause playback")||s.equals("pause video"))return "pause";
        return "none";
    }
    static String mergeTransport(String a,String b){
        if("none".equals(a))return b;
        if("none".equals(b)||a.equals(b))return a;
        return "ambiguous";
    }
    static String vodState(boolean controlsVisible, boolean advancing, boolean stationary, String action,
                           long position, long duration) {
        // Observed progression is evidence; hidden extrapolation is not.
        if (!controlsVisible || duration <= 0 || position < 0 || position >= duration) return "unknown";
        if (advancing && !stationary && !"play".equals(action) && !"ambiguous".equals(action)) return "playing";
        // A stationary clock alone can be buffering. Require a uniquely aligned Play action.
        if (!advancing && stationary && position > 0 && "play".equals(action)) return "paused";
        return "unknown";
    }
    static String vodEvidence(boolean visible, boolean estimating, String fallbackState) {
        if ("playing".equals(fallbackState)) return "observed_advancing";
        if ("paused".equals(fallbackState)) return "observed_stationary_play_action";
        return visible ? "unconfirmed_visible_controls" : estimating ? "estimated_from_last_advancing" : "last_observation_only";
    }
    // No external state, wall-clock dependence, raw labels, or native-session fabrication.
    static final long PAUSE_MIN_STATIONARY_MS=15000L, PAUSE_MAX_SAMPLE_GAP_MS=12000L;
    static final long PAUSE_MIN_SAMPLE_SPACING_MS=750L;
    static final int PAUSE_MIN_STATIONARY_SAMPLES=4;
    static boolean bufferingLabel(CharSequence label){
        if(label==null||label.length()>40)return false;
        String s=label.toString().trim().toLowerCase(java.util.Locale.ROOT).replaceFirst("[.…]+$","").trim();
        return s.equals("buffering")||s.equals("loading")||s.equals("loading video")||s.equals("loading stream")
            ||s.equals("connecting")||s.equals("reconnecting")||s.equals("please wait");
    }
    // Compare actual scan intervals as well as the quantized displayed clock.
    // After a stationary period use the last scan, not the entire time since the clock changed.
    static boolean actualVodAdvance(long delta,long scanGap,long sinceChange,boolean previouslyStationary){
        if(delta<1000L||scanGap<0||scanGap>PAUSE_MAX_SAMPLE_GAP_MS)return false;
        long interval=previouslyStationary?scanGap:sinceChange;
        return interval>=500L&&interval<=15000L&&Math.abs(delta-interval)<=2000L&&delta<=interval*1.5+1000L;
    }
    static final class PauseEvidence {
        final long lastSample,stationarySince,lastCounted,intervalMs;
        final int stationarySamples;
        final boolean armed;
        final String reason,lastReset;
        private PauseEvidence(long lastSample,boolean armed,long since,long counted,int samples,long interval,String reason,String reset){
            this.lastSample=lastSample;this.armed=armed;stationarySince=since;lastCounted=counted;stationarySamples=samples;
            intervalMs=interval;this.reason=reason;lastReset=reset;
        }
        private static PauseEvidence reset(long now,long gap,String why){
            return new PauseEvidence(now,false,-1,-1,0,gap,why,why);
        }
        // Preserve the existing fixture API. The reader supplies specific allowlisted reset reasons.
        static PauseEvidence next(PauseEvidence prior,boolean continuous,long position,long previousPosition,
                                  long duration,long now,boolean actualAdvancing,String action,boolean blocked){
            return next(prior,continuous?"none":"continuity_lost",position,previousPosition,duration,now,actualAdvancing,action,blocked?"blocked":"none");
        }
        static PauseEvidence next(PauseEvidence prior,String interruption,long position,long previousPosition,
                                  long duration,long now,boolean actualAdvancing,String action,String blocker){
            long gap=prior==null?-1:now-prior.lastSample;
            if(!"none".equals(blocker))return reset(now,gap,blocker);
            if(duration<=0||position<5000L||position>duration-5000L)return reset(now,gap,"position_boundary");
            if(!"none".equals(interruption))return reset(now,gap,interruption);
            if(prior==null)return reset(now,gap,"first_observation");
            if(gap<=0)return reset(now,gap,"nonmonotonic_sample");
            if(gap>PAUSE_MAX_SAMPLE_GAP_MS)return reset(now,gap,"sample_gap");
            if(!"none".equals(action)&&!"pause".equals(action))return reset(now,gap,"transport_conflict");
            if(actualAdvancing&&position>previousPosition)
                return new PauseEvidence(now,true,-1,-1,0,gap,"armed_by_motion",prior.lastReset);
            if(position!=previousPosition)return reset(now,gap,"seek_or_unverified_motion");
            if(!"none".equals(action))return reset(now,gap,"transport_conflict");
            // Count qualified stationary scans even when the prior-motion gate is unarmed.
            // The counter is diagnostic, not permission to infer pause without prior advancement.
            long since=prior.stationarySince<0?now:prior.stationarySince;
            boolean count=prior.lastCounted<0||now-prior.lastCounted>=PAUSE_MIN_SAMPLE_SPACING_MS;
            int samples=count?Math.min(1000000,prior.stationarySamples+1):prior.stationarySamples;
            return new PauseEvidence(now,prior.armed,since,count?now:prior.lastCounted,samples,gap,
                prior.armed?"stationary_armed":"stationary_unarmed",prior.lastReset);
        }
        long stationaryMillis(){return stationarySince<0?0:Math.max(0,lastSample-stationarySince);}
        boolean inferred(){return armed&&stationarySamples>=PAUSE_MIN_STATIONARY_SAMPLES&&stationaryMillis()>=PAUSE_MIN_STATIONARY_MS;}
    }
    static String vodState(boolean visible,boolean advancing,boolean stationary,String action,long position,long duration,
                           boolean blocked,boolean inferredPause){
        if(blocked)return "unknown";
        String observed=vodState(visible,advancing,stationary,action,position,duration);
        if("unknown".equals(observed)&&visible&&!advancing&&stationary&&"none".equals(action)
            &&position>=5000L&&duration-position>=5000L&&inferredPause)return "paused";
        return observed;
    }
    static String vodEvidence(boolean visible,boolean estimating,String playback,boolean buffering,boolean incomplete,boolean inferredPause){
        if(visible&&buffering)return "visible_buffering_indicator";
        if(visible&&incomplete)return "incomplete_visible_scan";
        if(visible&&inferredPause&&"paused".equals(playback))return "inferred_stationary_after_advancing";
        return vodEvidence(visible,estimating,playback);
    }
    static String vodConfidence(String evidence){
        if("inferred_stationary_after_advancing".equals(evidence))return "inferred";
        if("observed_advancing".equals(evidence)||"observed_stationary_play_action".equals(evidence))return "observed";
        if("android_media_session".equals(evidence))return "native_session";
        return "unconfirmed";
    }
    static boolean competingSession(int count, String app) {return count > 0 && !"TiviMate".equals(app);}
    static String epgSchedule(boolean pending, boolean monitor, boolean guide, boolean auto,
                              boolean busy, long success, long now, int hours) {
        if (pending) return "restore_review_required";
        if (!monitor) return "monitoring_disabled";
        if (!guide) return "guide_disabled";
        if (!auto) return "auto_disabled";
        if (busy) return "refreshing";
        return success <= 0 || now < success || now-success >= hours*3600000L ? "due" : "within_interval";
    }
}
