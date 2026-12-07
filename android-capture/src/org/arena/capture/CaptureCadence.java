package org.arena.capture;

/** Reserve refresh time while showing a verified tile without stretching its validity. */
final class CaptureCadence {
    private static final long IDLE_SCAN_MS=900, COACH_SCAN_MS=300, PAINTED_SCAN_MS=140;
    private static final long QA_POLL_MS=150, PROD_POLL_MS=170, MIN_REST_MS=40;
    private CaptureCadence(){}

    static long scanInterval(boolean coaching,long now,long deadline){
        if(!coaching)return IDLE_SCAN_MS;
        return deadline>now?PAINTED_SCAN_MS:COACH_SCAN_MS;
    }

    static long pollDelay(boolean fixture,boolean renewing,long elapsed){
        long interval=fixture?QA_POLL_MS:PROD_POLL_MS;
        if(!renewing||elapsed<=0)return interval;
        // Sample start-to-start while an advice lease is live. If a camera read
        // is slow, deliberately leave time for Clash rather than spinning.
        return Math.max(MIN_REST_MS,interval-elapsed);
    }
}
