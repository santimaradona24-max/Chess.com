final class StarterMatchScopeTest {
    private static final StarterMatchScope.Checkpoint E = new StarterMatchScope.Checkpoint("clip","match",2,50);
    private static final StarterMatchScope.Checkpoint S = new StarterMatchScope.Checkpoint("clip","match",2,1700);
    private static final StarterMatchScope.Checkpoint F = new StarterMatchScope.Checkpoint("clip","match",2,3740);
    private static int checks,passes;
    private static void expect(StarterMatchScope.Trace t, StarterMatchScope.Result wanted){
        var got=StarterMatchScope.check(t);checks++;if(got==StarterMatchScope.Result.QUALIFIED)passes++;
        if(got!=wanted)throw new AssertionError(checks+" wanted="+wanted+" actual="+got+" "+t);
    }
    private static StarterMatchScope.Trace valid(StarterMatchScope.Checkpoint entry,StarterMatchScope.Checkpoint start,StarterMatchScope.Checkpoint frame,boolean known){
        return new StarterMatchScope.Trace(entry,start,frame,StarterMatchScope.Entry.TROPHY_ROAD_MATCH,
            StarterMatchScope.Screen.OWN_PLAYABLE_HAND,1,true,known,false,false,false,false,true,true,true);
    }
    public static void main(String[] args){
        for(var mode:StarterMatchScope.Entry.values())for(var screen:StarterMatchScope.Screen.values())
            for(int arena:new int[]{-1,1,2,3,10})for(int m=0;m<512;m++){
                boolean label=(m&1)!=0,id=(m&2)!=0,replay=(m&4)!=0,rival=(m&8)!=0,
                    modifier=(m&16)!=0,special=(m&32)!=0,one=(m&64)!=0,normal=(m&128)!=0,active=(m&256)!=0;
                var t=new StarterMatchScope.Trace(E,S,F,mode,screen,arena,label,id,replay,rival,modifier,special,one,normal,active);
                var r=switch(mode){
                    case TROPHY_ROAD_MATCH -> !one||!normal||modifier||special?StarterMatchScope.Result.WRONG_RULES:
                        arena==1&&label?StarterMatchScope.Result.QUALIFIED:StarterMatchScope.Result.INCOMPLETE_MODE;
                    case UNKNOWN -> StarterMatchScope.Result.INCOMPLETE_MODE;
                    default -> StarterMatchScope.Result.WRONG_RULES;
                };
                if(!active||rival||replay||screen!=StarterMatchScope.Screen.OWN_PLAYABLE_HAND)r=StarterMatchScope.Result.NOT_ACTIVE;
                if(!id)r=StarterMatchScope.Result.WRONG_SESSION;
                expect(t,r);
            }
        expect(null,StarterMatchScope.Result.MISSING);
        expect(valid(null,S,F,true),StarterMatchScope.Result.MISSING);
        expect(valid(E,S,null,true),StarterMatchScope.Result.MISSING);
        expect(valid(E,S,new StarterMatchScope.Checkpoint("clip","match",2,-1),true),StarterMatchScope.Result.MISSING);
        expect(valid(S,E,F,true),StarterMatchScope.Result.BAD_ORDER);
        expect(valid(E,E,F,true),StarterMatchScope.Result.BAD_ORDER);
        expect(valid(E,S,E,true),StarterMatchScope.Result.BAD_ORDER);
        expect(valid(E,S,new StarterMatchScope.Checkpoint("clip","match",3,F.atMs()),true),StarterMatchScope.Result.WRONG_SESSION);
        expect(valid(E,S,new StarterMatchScope.Checkpoint("clip","different",2,F.atMs()),true),StarterMatchScope.Result.WRONG_SESSION);
        expect(valid(E,S,new StarterMatchScope.Checkpoint("edited","match",2,F.atMs()),true),StarterMatchScope.Result.WRONG_SESSION);
        expect(valid(E,S,S,true),StarterMatchScope.Result.QUALIFIED);
        if(passes!=2)throw new AssertionError("Unexpected accepted cases: "+passes);
        System.out.println(checks+" synthetic scope cases; "+passes+" accepted boundary cases; no actual match validated.");
    }
}
