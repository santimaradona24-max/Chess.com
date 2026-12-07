import org.arena.defenselab.StarterDefenseJoin;
import org.arena.defenselab.TrialSequence;
import static org.arena.defenselab.StarterDefenseJoin.*;
import static org.arena.defenselab.TrialSequence.Example;

public final class StarterDefenseJoinTest {
    private static void need(boolean x,String why){if(!x)throw new AssertionError(why);}
    private static final Result[] WANT={
        Result.LAB_MARKER,Result.HAND_UNKNOWN,Result.EVIDENCE_MISMATCH,Result.HOLDING_CARD,Result.COMPETING_THREAT,
        Result.IMPLAUSIBLE_MOTION,Result.WRONG_SCENE,Result.WRONG_THREAT,Result.WRONG_THREAT,Result.TILE_UNPROVEN,
        Result.OUT_OF_TIME,Result.OBSERVED_BUT_NOT_LIVE,Result.CAPTURE_INACTIVE
    };
    public static void main(String[] args) {
        int trials=0,paint=0;
        for(Example e:Example.values()){
            for(int dx=-6;dx<=6;dx++)for(int dy=-6;dy<=6;dy++){
                long at=8000;
                Answer a=TrialSequence.run(new StarterDefenseJoin(),e,at,dx,dy);
                trials++;
                need(a.result==WANT[e.ordinal()],e+": "+a.result);
                if(e==Example.POSITIVE){
                    paint++;
                    need(a.slot==2&&a.x==101+dx&&a.y==391+dy,"registration");
                    need(!a.paintableAt(at-1)&&a.paintableAt(at)&&a.paintableAt(at+679)&&!a.paintableAt(at+680),"lease boundary");
                    need(a.action().contains("Mini")&&a.target().endsWith("rival")&&a.place().endsWith("←"),"separate action/target/place");
                }else need(!a.paintableAt(at+5)&&a.action().isEmpty()&&a.target().isEmpty()&&Float.isNaN(a.x),"negative drawing");
            }
        }
        StarterDefenseJoin same=new StarterDefenseJoin();
        need(TrialSequence.run(same,Example.POSITIVE,10000,0,0).result==Result.LAB_MARKER,"first positive");
        need(TrialSequence.run(same,Example.POSITIVE,10000,0,0).result==Result.CLOCK_UNCERTAIN,"duplicate sequence");
        need(TrialSequence.run(same,Example.POSITIVE,9000,0,0).result==Result.CLOCK_UNCERTAIN,"rewound sequence");
        Key future=TrialSequence.key(500000,18);
        Answer bad=same.observe(new Frame(future,Mode.STARTER_CONFIRMED,Source.SYNTHETIC_FIXTURE,true,true,false,0,0),
            null,null,null,10021);
        need(bad.result==Result.OUT_OF_TIME,"future frame rejected");
        need(TrialSequence.run(same,Example.POSITIVE,11000,0,0).result==Result.LAB_MARKER,"future frame did not freeze later work");
        System.out.printf("%d cases; %d lab-only paints; defects, replays and outdated rows withheld.%n",trials,paint);
    }
}
