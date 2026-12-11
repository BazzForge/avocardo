package uk.co.avocardo;

/** Distinguish a verified visible live channel from a remembered channel or actual playback state. */
final class LiveTvPolicy {
    static boolean foregroundFresh(boolean foreground,long checked,long now){
        return foreground&&checked>0&&now>=checked&&now-checked<=12000L;
    }
    static boolean visibleLive(boolean foreground,long checked,long now,boolean infoBar,boolean hasChannel){
        return hasChannel&&infoBar&&foregroundFresh(foreground,checked,now);
    }
    static boolean promote(boolean visible,int sessions,String app,String state){
        // Never override another Android session, or any actual playing/paused/buffering state.
        return visible&&sessions==0&&(app==null||app.isEmpty())&&"idle".equals(state);
    }
}
