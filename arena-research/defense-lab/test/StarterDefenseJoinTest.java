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
    private static int verifyBoundaries(){
        int checked=0;
        for(int gap:new int[]{109,110,111,599,600,601})
        for(int arrivalAge:new int[]{479,480,481})
        for(int elixir:new int[]{3,4,10,11})
        for(int sideways:new int[]{14,15})
        for(int forward:new int[]{1,2,29,30})
        for(int changed:new int[]{99,100})
        for(float floorDx:new float[]{0f,1.5f,1.51f}){
            StarterDefenseJoin join=new StarterDefenseJoin();
            Key first=TrialSequence.key(2000,1);
            Key next=TrialSequence.key(2000+gap,2);
            Answer warm=join.observe(new Frame(first,Mode.STARTER_CONFIRMED,Source.LOCAL_LAB,true,true,false,0,0),
                new Hand(first,1,4,10,true),new Rival(first,true,true,true,false,90,407,999),
                new Floor(first,101,391,true,true,true),2000);
            need(warm.result==Result.NEED_SECOND_OBSERVATION,"warming up cannot show");
            Answer a=join.observe(new Frame(next,Mode.STARTER_CONFIRMED,Source.LOCAL_LAB,true,true,false,0,0),
                new Hand(next,1,4,elixir,true),new Rival(next,true,true,true,false,90+sideways,407+forward,changed),
                new Floor(next,101+floorDx,391,true,true,true),2000+gap+arrivalAge);
            Result want=arrivalAge>480?Result.OUT_OF_TIME:
                elixir<4||elixir>10?Result.HAND_UNKNOWN:
                gap<110||gap>600?Result.NEED_SECOND_OBSERVATION:
                sideways>14||forward<2||forward>29||changed<100?Result.IMPLAUSIBLE_MOTION:
                floorDx>1.5f?Result.TILE_UNPROVEN:Result.LAB_MARKER;
            need(a.result==want,"boundary expected "+want+" but got "+a.result);
            checked++;
        }
        StarterDefenseJoin a=new StarterDefenseJoin();
        Key before=TrialSequence.key(1000,1);
        Key after=new Key(4,1240,TrialSequence.key(1240,2).fingerprint,398000);
        a.observe(new Frame(before,Mode.STARTER_CONFIRMED,Source.LOCAL_LAB,true,true,false,0,0),
            new Hand(before,1,4,7,true),new Rival(before,true,true,true,false,90,407,500),
            new Floor(before,101,391,true,true,true),1000);
        Answer switchMode=a.observe(new Frame(after,Mode.STARTER_CONFIRMED,Source.LOCAL_LAB,true,true,false,1,0),
            new Hand(after,1,4,7,true),new Rival(after,true,true,true,false,90,412,500),
            new Floor(after,101,391,true,true,true),1240);
        need(switchMode.result==Result.NEED_SECOND_OBSERVATION,"new source epoch cannot inherit the old rival");
        return checked+1;
    }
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
        int edges=verifyBoundaries();
        System.out.printf("%d fixture cases, %d boundary cases, %d lab-only paint scenarios; defects, replays and outdated rows withheld.%n",trials,edges,paint);
    }
}
