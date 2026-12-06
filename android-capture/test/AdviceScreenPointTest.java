package org.arena.capture;

public final class AdviceScreenPointTest {
    static void yes(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args){
        PlayerHud.Viewport full=new PlayerHud.Viewport(0,0,480,960);
        AdviceScreenPoint p=AdviceScreenPoint.of(283,418,full,480,960,480,960);
        yes(Math.abs(p.x-354.375)<.01&&Math.abs(p.y-498.462)<.03);
        PlayerHud.Viewport letter=new PlayerHud.Viewport(24,16,432,900);
        AdviceScreenPoint q=AdviceScreenPoint.of(192,403,letter,480,960,720,1440);
        yes(Math.abs(q.x-360.84375)<.03&&Math.abs(q.y-699.8375)<.03);
        yes(AdviceScreenPoint.of(450,418,full,480,960,480,960)==null);
        yes(AdviceScreenPoint.of(283,418,new PlayerHud.Viewport(100,0,480,960),480,960,480,960)==null);
        yes(AdviceScreenPoint.of(283,Float.NaN,letter,480,960,480,960)==null);
        yes(AdviceScreenPoint.of(283,418,null,480,960,480,960)==null);
        System.out.println("6 physical viewport projection guards passed");
    }
}
