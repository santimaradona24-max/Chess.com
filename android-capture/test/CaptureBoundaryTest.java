package org.arena.capture;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class CaptureBoundaryTest {
    private static void need(boolean v,String why){if(!v)throw new AssertionError(why);}
    public static void main(String[] args){
        List<String> events=new ArrayList<>();
        CaptureBoundary.poll(()->{events.add("sample");throw new IllegalStateException("frame");},
            ()->events.add("next"),error->events.add("recover"));
        CaptureBoundary.poll(()->events.add("usable"),()->events.add("next"),error->events.add("unexpected"));
        need(events.equals(Arrays.asList("sample","recover","next","usable","next")),"schedule survives bad frame");
        events.clear();
        try{
            CaptureBoundary.poll(()->{throw new IllegalArgumentException();},
                ()->events.add("next"),error->{throw new IllegalStateException();});
            throw new AssertionError("expected failure to propagate");
        }catch(IllegalStateException expected){}
        need(events.equals(Arrays.asList("next")),"schedule from finally");
        events.clear();
        Runnable[] closes={
            ()->events.add("aro"),
            ()->{throw new SecurityException();},
            ()->events.add("reader"),
            ()->{throw new IllegalStateException();},
            ()->events.add("notification")
        };
        for(Runnable close:closes)CaptureBoundary.run(close,error->events.add("failed"));
        need(events.equals(Arrays.asList("aro","failed","reader","failed","notification")),"cleanup continues");
        try{
            CaptureBoundary.run(()->{throw new AssertionError("fatal");},error->{throw new IllegalStateException();});
            throw new IllegalStateException("must not suppress Error");
        }catch(AssertionError expected){need("fatal".equals(expected.getMessage()),"fatal error propagated");}
        int cases=0,accepted=0;
        for(int round=0;round<4;round++)for(int expectedRound=0;expectedRound<4;expectedRound++)
            for(int epoch=0;epoch<4;epoch++)for(int expectedEpoch=0;expectedEpoch<4;expectedEpoch++)
                for(int flags=0;flags<8;flags++){
                    boolean got=CaptureBoundary.current(round,expectedRound,epoch,expectedEpoch,
                        (flags&1)!=0,(flags&2)!=0,(flags&4)!=0);
                    need(got==(round==expectedRound&&epoch==expectedEpoch&&flags==5),"stale recovery callback");
                    if(got)accepted++;
                    cases++;
                }
        int ageCases=0,ageAccepts=0;
        for(long age:new long[]{-1,0,120,1499,1500,1501,9738})
            for(int caseMask=0;caseMask<32;caseMask++){
                boolean got=CaptureBoundary.analyze(10000,10000+age,2,(caseMask&1)==0?2:3,
                    4,(caseMask&2)==0?4:5,(caseMask&4)!=0,(caseMask&8)!=0,(caseMask&16)!=0);
                boolean want=caseMask==20&&age>=0&&age<=1500;
                need(got==want,"expired frame entered a model: "+caseMask+" / "+age);
                ageCases++;if(got)ageAccepts++;
            }
        need(ageCases==224&&ageAccepts==4,"wrong freshness test coverage");
        System.out.println("PASS recoverable frame, next valid frame, independent cleanup, fatal error propagation; "
            +cases+" session/epoch/visibility combinations ("+accepted+" accepted); "+ageCases+" worker-deadline cases");
    }
}

