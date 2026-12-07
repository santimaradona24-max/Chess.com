package org.arena.capture;

/** A captured sample may include pixels from our own bounded-lived overlay. */
final class OwnMark {
    private OwnMark(){}
    static final class Window {
        static final Window NONE=new Window(-1,-1);
        private final long drawn,removed;
        Window(long drawn,long removed){this.drawn=drawn;this.removed=removed;}
        boolean includes(long sampled){
            // The sampled image may predate acquireLatestImage slightly. Ignore
            // negatives only up to the old advice deadline; do not extend it.
            return drawn>=0&&sampled>=drawn&&(removed<0||sampled-removed<=50);
        }
        Window closedAt(long at){return drawn<0||removed>=0?this:new Window(drawn,at);}
    }
    static boolean mayKeep(long sampled,long now,long anchor,long deadline,long painted){
        return painted>=0&&anchor>=0&&sampled>anchor&&sampled>=painted
            &&sampled<=now&&now<deadline;
    }
}
