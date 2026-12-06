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
        System.out.println("12 advice continuity checks passed");
    }
}
