package org.arena.capture;

/** Reject a late first paint rather than flashing obsolete actionable advice. */
final class PresentationLease {
    // Budget remaining at dispatch, not a promise that the platform will draw
    // on time. Subsequent independent observations may renew the same advice.
    static final long MINIMUM_NEW_MS=350;
    private PresentationLease(){}
    static boolean same(CastleCoach.Advice a,CastleCoach.Advice b){
        return a!=null&&b!=null&&a.slot==b.slot&&a.offense==b.offense&&a.threat==b.threat
            &&a.label.equals(b.label)&&Float.isFinite(a.x)&&Float.isFinite(a.y)
            &&Float.isFinite(b.x)&&Float.isFinite(b.y)&&Math.abs(a.x-b.x)<=2.1f
            &&Math.abs(a.y-b.y)<=2.1f;
    }
    static boolean canPresent(long frameAt,long now,int frameGeometry,int currentGeometry,
                              boolean visible,long maxAge,
                              CastleCoach.Advice previous,long previousExpiry,
                              CastleCoach.Advice current){
        if(current==null||!Float.isFinite(current.x)||!Float.isFinite(current.y)
           ||!Freshness.accept(frameAt,now,frameGeometry,currentGeometry,visible,maxAge))return false;
        long remaining=maxAge-(now-frameAt);
        return remaining>=MINIMUM_NEW_MS
            ||(remaining>0&&previousExpiry>now&&same(previous,current));
    }
}
