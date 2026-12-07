package org.arena.capture;

/** One matching consecutive prediction, on two increasing frames of the same geometry. */
final class AdviceLatch {
    private CastleCoach.Advice previous;
    private long last=-1;
    private int epoch=Integer.MIN_VALUE;
    CastleCoach.Advice forFrame(CastleCoach.Advice candidate,int frameEpoch,long at,
                               boolean selecting,boolean ownMark,CastleCoach.Advice shown,long shownAt){
        // Selection interrupts confirmation even when our own overlay means we
        // would otherwise skip this frame. Do not bridge a player's action.
        if(selecting)return observe(null,frameEpoch,at);
        if(ownMark)return at>shownAt&&PresentationLease.same(shown,candidate)?candidate:null;
        return observe(candidate,frameEpoch,at);
    }
    CastleCoach.Advice observe(CastleCoach.Advice current,int frameEpoch,long at){
        if(at<0)return null;
        if(frameEpoch!=epoch){previous=null;last=-1;epoch=frameEpoch;}
        if(at<=last){previous=null;return null;}
        if(current!=null&&(!Float.isFinite(current.x)||!Float.isFinite(current.y)))current=null;
        CastleCoach.Advice before=previous;
        long gap=at-last;
        previous=current;last=at;
        if(current==null||before==null||gap>700||current.slot!=before.slot||!current.label.equals(before.label)
                ||current.offense!=before.offense||current.threat!=before.threat
                ||Math.abs(current.x-before.x)>2.1||Math.abs(current.y-before.y)>2.1)return null;
        return current;
    }
}

