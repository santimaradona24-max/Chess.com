package org.arena.capture;

public final class AdviceLatchTest {
    static void yes(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args){
        AdviceLatch a=new AdviceLatch();
        CastleCoach.Advice good=new CastleCoach.Advice(2,283,418),near=new CastleCoach.Advice(2,282,417);
        yes(a.observe(good,1,100)==null);
        yes(a.observe(near,1,330)==near);
        yes(a.observe(null,1,570)==null);
        yes(a.observe(good,1,790)==null);
        yes(a.observe(good,1,900)==good);
        yes(a.observe(good,2,1000)==null);
        yes(a.observe(good,2,950)==null);
        yes(a.observe(near,2,1260)==null);
        yes(a.observe(good,2,2010)==null);
        yes(a.observe(good,2,2300)==good);
        yes(a.observe(new CastleCoach.Advice(2,275,416),2,2400)==null);
        yes(a.observe(new CastleCoach.Advice(0,275,416),2,2600)==null);
        for(boolean ownMark:new boolean[]{false,true}){
            AdviceLatch selected=new AdviceLatch();
            yes(selected.forFrame(good,5,100,false,false,null,-1)==null);
            yes(selected.forFrame(near,5,270,true,ownMark,good,100)==null);
            yes(selected.forFrame(good,5,420,false,false,null,-1)==null);
            yes(selected.forFrame(near,5,610,false,false,null,-1)==near);
        }
        AdviceLatch own=new AdviceLatch();
        yes(own.forFrame(good,6,100,false,true,near,100)==null);
        yes(own.forFrame(near,6,115,false,true,good,100)==near);
        yes(own.forFrame(new CastleCoach.Advice(1,283,418),6,125,false,true,good,100)==null);
        yes(own.forFrame(good,6,145,false,true,null,-1)==null);
        System.out.println("24 advice continuity checks passed (including selection and own overlay)");
    }
}
