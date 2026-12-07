package org.arena.capture;

/** The calculation completing does not make its frame current. */
final class Freshness {
    private Freshness(){}
    static final long OBSERVATION_MAX_AGE_MS=1500L;
    static boolean accept(long frameAt,long now,int frameGeometry,int currentGeometry,boolean visible,long limit){
        return visible&&frameAt>=0&&now>=frameAt&&limit>0&&now-frameAt<=limit
            &&frameGeometry==currentGeometry;
    }
}

