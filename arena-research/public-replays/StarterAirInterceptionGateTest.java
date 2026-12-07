final class StarterAirInterceptionGateTest {
    private static final OwnCardActionWitness.Frame OLD=new OwnCardActionWitness.Frame("synthetic",5,800,"0".repeat(64));
    private static final OwnCardActionWitness.Frame NOW=new OwnCardActionWitness.Frame("synthetic",5,1000,"1".repeat(64));
    private static final OwnCardActionWitness.Cell TILE=new OwnCardActionWitness.Cell(68.5f,369,88.5f,385);
    private static final StarterAirInterceptionGate.Threat KNIGHT=StarterAirInterceptionGate.Threat.BASE_KNIGHT;
    private static final StarterAirInterceptionGate.Lane LEFT=StarterAirInterceptionGate.Lane.LEFT;
    private static final StarterAirInterceptionGate.State MOVING=StarterAirInterceptionGate.State.CROSSES_TOWARD_PLAYER;
    private static final OwnCardActionWitness.Source RECORDING=OwnCardActionWitness.Source.ORIGINAL_PHONE_RECORDING;
    private static int checks;
    static void expect(StarterAirInterceptionGate.Verdict wanted,StarterAirInterceptionGate.Trial t){
        var got=StarterAirInterceptionGate.check(t);checks++;
        if(got!=wanted)throw new AssertionError("input "+checks+": "+got+" wanted "+wanted);
    }
    public static void main(String[] args){
        for(var type:StarterAirInterceptionGate.Threat.values()) 
            for(var lane:StarterAirInterceptionGate.Lane.values())
                for(var phase:StarterAirInterceptionGate.State.values())
                    for(int e=0;e<=10;e++)
                        for(int mask=0;mask<16;mask++){
                            boolean art=(mask&1)!=0, support=(mask&2)!=0, rivalBusy=(mask&4)!=0, mixed=(mask&8)!=0;
                            var a=new StarterAirInterceptionGate.Contact(OLD,type,lane,phase,true,true,true);
                            var b=new StarterAirInterceptionGate.Contact(NOW,type,lane,phase,true,true,true);
                            var caseA=new StarterAirInterceptionGate.Trial(NOW,a,b,1220,true,true,false,art,2,3,e,
                                support,mixed,rivalBusy,TILE,78.5f,377.5f,true,RECORDING,false);
                            var want=!art||e<4?StarterAirInterceptionGate.Verdict.OWN_CARD_UNPROVEN:
                                type!=KNIGHT||lane!=LEFT||phase!=MOVING?StarterAirInterceptionGate.Verdict.THREAT_UNPROVEN:
                                !support||mixed||rivalBusy?StarterAirInterceptionGate.Verdict.MULTI_LANE_OR_SPELL:
                                StarterAirInterceptionGate.Verdict.REHEARSAL_ONLY;
                            expect(want,caseA);
                        }
        var a=new StarterAirInterceptionGate.Contact(OLD,KNIGHT,LEFT,MOVING,true,true,true);
        var b=new StarterAirInterceptionGate.Contact(NOW,KNIGHT,LEFT,MOVING,true,true,true);
        expect(StarterAirInterceptionGate.Verdict.FOOTPRINT_UNPROVEN,new StarterAirInterceptionGate.Trial(NOW,a,b,
            1220,true,true,false,true,2,3,4,true,false,false,new OwnCardActionWitness.Cell(295,369,315,385),
            305.5f,377.5f,true,RECORDING,false));
        expect(StarterAirInterceptionGate.Verdict.THREAT_UNPROVEN,new StarterAirInterceptionGate.Trial(NOW,a,
            new StarterAirInterceptionGate.Contact(NOW,KNIGHT,LEFT,MOVING,false,true,true),
            1220,true,true,false,true,2,3,4,true,false,false,TILE,78.5f,377.5f,true,RECORDING,false));
        expect(StarterAirInterceptionGate.Verdict.NO_TIMELY_PAINT,new StarterAirInterceptionGate.Trial(NOW,a,b,
            1331,true,true,false,true,2,3,4,true,false,false,TILE,78.5f,377.5f,true,RECORDING,false));
        expect(StarterAirInterceptionGate.Verdict.REHEARSAL_ONLY,new StarterAirInterceptionGate.Trial(NOW,a,b,
            1220,true,true,false,true,2,3,4,true,false,false,TILE,78.5f,377.5f,true,OwnCardActionWitness.Source.ISOLATED_ANDROID,true));
        expect(StarterAirInterceptionGate.Verdict.REAL_PHONE_RECEIPT_REQUIRES_REVIEW,new StarterAirInterceptionGate.Trial(NOW,a,b,
            1220,true,true,false,true,2,3,4,true,false,false,TILE,78.5f,377.5f,true,RECORDING,true));
        System.out.println(checks+" air-defense gate cases, synthetic only; no Arena defense certified.");
    }
}
