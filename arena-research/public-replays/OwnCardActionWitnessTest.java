import java.util.Locale;

final class OwnCardActionWitnessTest {
    private static OwnCardActionWitness.Frame f(long ms,int n){
        return new OwnCardActionWitness.Frame("synthetic",7,ms,String.format(Locale.ROOT,"%064x",n));
    }
    private static final OwnCardActionWitness.Cell TILE=new OwnCardActionWitness.Cell(151.5f,442.5f,170.5f,458.5f);
    private static int cases;
    private static void run(OwnCardActionWitness.Verdict expected,OwnCardActionWitness.Trial t){
        var v=OwnCardActionWitness.verify(t);
        cases++;
        if(v!=expected)throw new AssertionError("case "+cases+": "+v+" != "+expected);
    }
    public static void main(String[] args){
        for(var card:OwnCardActionWitness.Card.values()){
            var next=card==OwnCardActionWitness.Card.KNIGHT?OwnCardActionWitness.Card.MINIONS:OwnCardActionWitness.Card.KNIGHT;
            for(int slot=0;slot<4;slot++)for(int e=0;e<=10;e++){
                var pre=new OwnCardActionWitness.Start(f(100,1),card,slot,card.cost,e,true,true);
                var drag=new OwnCardActionWitness.Drag(f(183,2),card,slot,e,true);
                var clock=new OwnCardActionWitness.Field(f(1100,3),card,card.expected,true,TILE,161,452.5f,1);
                var debit=new OwnCardActionWitness.Debit(f(1267,4),e-card.cost,true,true);
                var fill=new OwnCardActionWitness.Refill(f(2517,5),slot,next,next.cost,true);
                for(var source:OwnCardActionWitness.Source.values()){
                    var wanted=e<card.cost?OwnCardActionWitness.Verdict.SPEND_UNPROVEN:
                        source==OwnCardActionWitness.Source.ORIGINAL_PHONE_RECORDING?OwnCardActionWitness.Verdict.OWN_ACTION_OBSERVED:
                        OwnCardActionWitness.Verdict.REHEARSAL_ONLY;
                    run(wanted,new OwnCardActionWitness.Trial(source,pre,drag,debit,fill,clock));
                }
            }
        }
        var src=OwnCardActionWitness.Source.ORIGINAL_PHONE_RECORDING;
        var m=OwnCardActionWitness.Card.MUSKETEER;
        var n=OwnCardActionWitness.Card.MINIONS;
        var pre=new OwnCardActionWitness.Start(f(54500,1),m,2,4,7,true,true);
        var drag=new OwnCardActionWitness.Drag(f(54583,2),m,2,7,true);
        var clock=new OwnCardActionWitness.Field(f(55500,3),m,m.expected,true,TILE,161,452.5f,1.5f);
        var debit=new OwnCardActionWitness.Debit(f(55667,4),3,true,true);
        var fill=new OwnCardActionWitness.Refill(f(56917,5),2,n,3,true);
        run(OwnCardActionWitness.Verdict.OWN_ACTION_OBSERVED,new OwnCardActionWitness.Trial(src,pre,drag,debit,fill,clock));
        run(OwnCardActionWitness.Verdict.MISSING,null);
        run(OwnCardActionWitness.Verdict.WRONG_SESSION,new OwnCardActionWitness.Trial(src,pre,drag,debit,fill,
            new OwnCardActionWitness.Field(new OwnCardActionWitness.Frame("different",7,55500,f(0,3).fingerprint()),m,m.expected,true,TILE,161,452.5f,1)));
        run(OwnCardActionWitness.Verdict.REUSED_FRAME,new OwnCardActionWitness.Trial(src,pre,drag,debit,fill,
            new OwnCardActionWitness.Field(f(55500,2),m,m.expected,true,TILE,161,452.5f,1)));
        run(OwnCardActionWitness.Verdict.UNORDERED,new OwnCardActionWitness.Trial(src,pre,drag,debit,fill,
            new OwnCardActionWitness.Field(f(54583,3),m,m.expected,true,TILE,161,452.5f,1)));
        run(OwnCardActionWitness.Verdict.NOT_OWN_CARD,new OwnCardActionWitness.Trial(src,pre,
            new OwnCardActionWitness.Drag(f(54583,2),m,3,7,true),debit,fill,clock));
        run(OwnCardActionWitness.Verdict.SPEND_UNPROVEN,new OwnCardActionWitness.Trial(src,pre,drag,
            new OwnCardActionWitness.Debit(f(55667,4),2,true,true),fill,clock));
        run(OwnCardActionWitness.Verdict.SPEND_UNPROVEN,new OwnCardActionWitness.Trial(src,pre,drag,
            new OwnCardActionWitness.Debit(f(55667,4),3,false,true),fill,clock));
        run(OwnCardActionWitness.Verdict.EFFECT_UNPROVEN,new OwnCardActionWitness.Trial(src,pre,drag,debit,fill,
            new OwnCardActionWitness.Field(f(55500,3),m,OwnCardActionWitness.Effect.SPELL_IMPACT,true,TILE,161,452.5f,1)));
        run(OwnCardActionWitness.Verdict.CELL_UNPROVEN,new OwnCardActionWitness.Trial(src,pre,drag,debit,fill,
            new OwnCardActionWitness.Field(f(55500,3),m,m.expected,true,new OwnCardActionWitness.Cell(232,534.5f,252,549.5f),245,549.5f,1)));
        run(OwnCardActionWitness.Verdict.ROTATION_UNPROVEN,new OwnCardActionWitness.Trial(src,pre,drag,debit,
            new OwnCardActionWitness.Refill(f(56917,5),2,m,4,true),clock));
        System.out.println(cases+" protocol cases. Positive synthetic/annotated cases do not verify Arena's recommendations.");
    }
}
