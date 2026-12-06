package org.arena.capture;

public final class FreshnessTest{
    static void yes(boolean v){if(!v)throw new AssertionError();}
    public static void main(String[] args){
        yes(Freshness.accept(200,200,1,1,true,700));
        yes(Freshness.accept(200,900,1,1,true,700));
        yes(!Freshness.accept(200,901,1,1,true,700));
        yes(!Freshness.accept(200,199,1,1,true,700));
        yes(!Freshness.accept(200,250,1,2,true,700));
        yes(!Freshness.accept(200,250,2,2,false,700));
        yes(!Freshness.accept(-1,0,2,2,true,700));
        yes(!Freshness.accept(0,0,2,2,true,0));
        yes(Freshness.accept(500,2000,5,5,true,1500));
        yes(!Freshness.accept(500,2001,5,5,true,1500));
        yes(!Freshness.accept(200,9015,5,5,true,1500));
        System.out.println("11 freshness checks: age limits, screen changes, and hidden capture.");
    }
}
