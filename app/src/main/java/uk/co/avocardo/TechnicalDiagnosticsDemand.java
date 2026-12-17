package uk.co.avocardo;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Main-looper-only demand for private raw session data. A view has an opaque
 * owner token (not an Activity); a full report is one-shot and cancellable.
 * Neither ownership nor pending work creates a timer, thread or service.
 */
final class TechnicalDiagnosticsDemand {
    private Object viewer,reportOwner;
    private Consumer<String> report;
    boolean setVisible(Object owner,boolean visible){
        Objects.requireNonNull(owner);
        if(visible){
            if(viewer==owner)return false;
            viewer=owner;return true;
        }
        if(viewer!=owner)return false;
        viewer=null;return true;
    }
    boolean viewing(){return viewer!=null;}
    boolean viewing(Object owner){return owner!=null&&viewer==owner;}
    boolean needsRaw(){return viewing()||report!=null;}
    boolean request(Object owner,Consumer<String> completion){
        Objects.requireNonNull(owner);Objects.requireNonNull(completion);
        if(report!=null)return false;
        reportOwner=owner;report=completion;return true;
    }
    Consumer<String> takeReport(){
        Consumer<String> callback=report;
        report=null;reportOwner=null;
        return callback;
    }
    // True only when the visible result belonging to this owner must be dropped.
    boolean cancel(Object owner){
        boolean hidden=setVisible(owner,false);
        if(reportOwner==owner){report=null;reportOwner=null;}
        return hidden;
    }
}
