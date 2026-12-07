final class StarterDefenseEvidenceGateTest {
    static final StarterDefenseEvidenceGate.Frame NOW=new StarterDefenseEvidenceGate.Frame("synthetic-session",4,1200,"a".repeat(64));
    static final StarterDefenseEvidenceGate.Frame PREV=new StarterDefenseEvidenceGate.Frame("synthetic-session",4,1040,"b".repeat(64));
    static final StarterDefenseEvidenceGate.Frame PAINT=new StarterDefenseEvidenceGate.Frame("synthetic-session",4,1360,"c".repeat(64));
    static final StarterDefenseEvidenceGate.Frame ACT=new StarterDefenseEvidenceGate.Frame("synthetic-session",4,2470,"d".repeat(64));
    static final StarterDefenseEvidenceGate.Point POINT=new StarterDefenseEvidenceGate.Point(101,391);
    static final StarterDefenseEvidenceGate.Hand HAND=new StarterDefenseEvidenceGate.Hand(NOW,2,4,10,true,true);
    static final StarterDefenseEvidenceGate.Field FIELD=new StarterDefenseEvidenceGate.Field(NOW,true,true,true,true,true);
    static final StarterDefenseEvidenceGate.Threat THREAT=new StarterDefenseEvidenceGate.Threat(PREV,NOW,true,true,true,false);
    static final StarterDefenseEvidenceGate.Tile TILE=new StarterDefenseEvidenceGate.Tile(NOW,POINT, StarterDefenseEvidenceGate.Evidence.CURRENT_PHONE,true);
    static final StarterDefenseEvidenceGate.Action ACTION=new StarterDefenseEvidenceGate.Action(PAINT,ACT,1790,POINT,POINT,StarterDefenseEvidenceGate.Evidence.CURRENT_PHONE,"MINI",4,true,true);
    static StarterMatchScope.Trace scope(String game,int epoch,long at,StarterMatchScope.Entry mode){
        var e=new StarterMatchScope.Checkpoint("fixture-scope",game,epoch,10);
        var s=new StarterMatchScope.Checkpoint("fixture-scope",game,epoch,510);
        var f=new StarterMatchScope.Checkpoint("fixture-scope",game,epoch,at);
        return new StarterMatchScope.Trace(e,s,f,mode,StarterMatchScope.Screen.OWN_PLAYABLE_HAND,
            1,true,true,false,false,false,false,true,true,true);
    }
    static final StarterMatchScope.Trace SCOPE=scope(NOW.sceneId(),NOW.epoch(),NOW.at(),StarterMatchScope.Entry.TROPHY_ROAD_MATCH);
    static int count;
    static void expect(StarterDefenseEvidenceGate.Result r,StarterDefenseEvidenceGate.Trial t){
        var actual=StarterDefenseEvidenceGate.verify(t);count++;
        if(actual!=r)throw new AssertionError("case "+count+" "+actual+" != "+r);
    }
    static StarterDefenseEvidenceGate.Trial caseOf(StarterDefenseEvidenceGate.Hand h,StarterDefenseEvidenceGate.Threat a,
        StarterDefenseEvidenceGate.Field f,StarterDefenseEvidenceGate.Tile p,StarterDefenseEvidenceGate.Action z){
        return new StarterDefenseEvidenceGate.Trial(true,true,false,SCOPE,NOW,1310,h,a,f,p,z);
    }
    public static void main(String[] args) {
        // A PASS is synthetic protocol validation, not an assertion this event exists on a phone.
        expect(StarterDefenseEvidenceGate.Result.CURRENT_PHONE_VERIFIED,caseOf(HAND,THREAT,FIELD,TILE,ACTION));
        expect(StarterDefenseEvidenceGate.Result.ACTION_UNPROVEN,caseOf(HAND,THREAT,FIELD,TILE,null));
        expect(StarterDefenseEvidenceGate.Result.MISSING,null);
        for(var source:StarterDefenseEvidenceGate.Evidence.values()){
            var expected=source==StarterDefenseEvidenceGate.Evidence.CURRENT_PHONE?
              StarterDefenseEvidenceGate.Result.CURRENT_PHONE_VERIFIED:source==StarterDefenseEvidenceGate.Evidence.SIMULATED?
              StarterDefenseEvidenceGate.Result.TILE_UNPROVEN:StarterDefenseEvidenceGate.Result.LAB_REHEARSAL;
            expect(expected,caseOf(HAND,THREAT,FIELD,new StarterDefenseEvidenceGate.Tile(NOW,POINT,source,true),ACTION));
        }
        expect(StarterDefenseEvidenceGate.Result.ACTION_UNPROVEN,caseOf(HAND,THREAT,FIELD,TILE,
            new StarterDefenseEvidenceGate.Action(PAINT,ACT,1790,POINT,POINT,StarterDefenseEvidenceGate.Evidence.NATIVE_FIXTURE,"MINI",4,true,true)));
        expect(StarterDefenseEvidenceGate.Result.INACTIVE,new StarterDefenseEvidenceGate.Trial(false,true,false,SCOPE,NOW,1310,HAND,THREAT,FIELD,TILE,ACTION));
        expect(StarterDefenseEvidenceGate.Result.INACTIVE,new StarterDefenseEvidenceGate.Trial(true,true,true,SCOPE,NOW,1310,HAND,THREAT,FIELD,TILE,ACTION));
        expect(StarterDefenseEvidenceGate.Result.WRONG_SCOPE,new StarterDefenseEvidenceGate.Trial(true,true,false,null,NOW,1310,HAND,THREAT,FIELD,TILE,ACTION));
        expect(StarterDefenseEvidenceGate.Result.WRONG_SCOPE,caseOf(HAND,THREAT,
            new StarterDefenseEvidenceGate.Field(NOW,true,false,true,true,true),TILE,ACTION));
        expect(StarterDefenseEvidenceGate.Result.OPPONENT_UNPROVEN,caseOf(HAND,
            new StarterDefenseEvidenceGate.Threat(PREV,NOW,true,true,true,true),FIELD,TILE,ACTION));
        var duplicate=new StarterDefenseEvidenceGate.Frame("synthetic-session",4,1000,NOW.sampleId());
        expect(StarterDefenseEvidenceGate.Result.OPPONENT_UNPROVEN,caseOf(HAND,
            new StarterDefenseEvidenceGate.Threat(duplicate,NOW,true,true,true,false),FIELD,TILE,ACTION));
        expect(StarterDefenseEvidenceGate.Result.HAND_UNPROVEN,caseOf(
            new StarterDefenseEvidenceGate.Hand(NOW,2,-1,10,true,true),THREAT,FIELD,TILE,ACTION));
        expect(StarterDefenseEvidenceGate.Result.HAND_UNPROVEN,caseOf(
            new StarterDefenseEvidenceGate.Hand(NOW,2,4,3,true,true),THREAT,FIELD,TILE,ACTION));
        expect(StarterDefenseEvidenceGate.Result.HAND_UNPROVEN,caseOf(
            new StarterDefenseEvidenceGate.Hand(PREV,2,4,10,true,true),THREAT,FIELD,TILE,ACTION));
        expect(StarterDefenseEvidenceGate.Result.TILE_UNPROVEN,caseOf(HAND,THREAT,FIELD,
            new StarterDefenseEvidenceGate.Tile(PREV,POINT,StarterDefenseEvidenceGate.Evidence.CURRENT_PHONE,true),ACTION));
        expect(StarterDefenseEvidenceGate.Result.EXPIRED,new StarterDefenseEvidenceGate.Trial(true,true,false,SCOPE,NOW,1531,HAND,THREAT,FIELD,TILE,ACTION));
        expect(StarterDefenseEvidenceGate.Result.ACTION_UNPROVEN,caseOf(HAND,THREAT,FIELD,TILE,
            new StarterDefenseEvidenceGate.Action(PAINT,ACT,1790,POINT,new StarterDefenseEvidenceGate.Point(80,391),StarterDefenseEvidenceGate.Evidence.CURRENT_PHONE,"MINI",4,true,true)));
        expect(StarterDefenseEvidenceGate.Result.ACTION_UNPROVEN,caseOf(HAND,THREAT,FIELD,TILE,
            new StarterDefenseEvidenceGate.Action(PAINT,ACT,1790,POINT,POINT,StarterDefenseEvidenceGate.Evidence.CURRENT_PHONE,"MINI",4,false,true)));
        expect(StarterDefenseEvidenceGate.Result.ACTION_UNPROVEN,caseOf(HAND,THREAT,FIELD,TILE,
            new StarterDefenseEvidenceGate.Action(PAINT,ACT,1790,POINT,POINT,StarterDefenseEvidenceGate.Evidence.CURRENT_PHONE,"MINI",4,true,false)));
        expect(StarterDefenseEvidenceGate.Result.ACTION_UNPROVEN,caseOf(HAND,THREAT,FIELD,TILE,
            new StarterDefenseEvidenceGate.Action(PAINT,ACT,1881,POINT,POINT,StarterDefenseEvidenceGate.Evidence.CURRENT_PHONE,"MINI",4,true,true)));
        expect(StarterDefenseEvidenceGate.Result.ACTION_UNPROVEN,caseOf(HAND,THREAT,FIELD,TILE,
            new StarterDefenseEvidenceGate.Action(NOW,ACT,1790,POINT,POINT,StarterDefenseEvidenceGate.Evidence.CURRENT_PHONE,"MINI",4,true,true)));
        expect(StarterDefenseEvidenceGate.Result.ACTION_UNPROVEN,caseOf(HAND,THREAT,FIELD,TILE,
            new StarterDefenseEvidenceGate.Action(PAINT,PAINT,1790,POINT,POINT,StarterDefenseEvidenceGate.Evidence.CURRENT_PHONE,"MINI",4,true,true)));
        for(var candidate:new StarterMatchScope.Trace[]{
                scope("wrong-scene",NOW.epoch(),NOW.at(),StarterMatchScope.Entry.TROPHY_ROAD_MATCH),
                scope(NOW.sceneId(),NOW.epoch()+1,NOW.at(),StarterMatchScope.Entry.TROPHY_ROAD_MATCH),
                scope(NOW.sceneId(),NOW.epoch(),NOW.at()+1,StarterMatchScope.Entry.TROPHY_ROAD_MATCH)}) {
            expect(StarterDefenseEvidenceGate.Result.BAD_FRAME,new StarterDefenseEvidenceGate.Trial(true,true,false,candidate,NOW,1310,HAND,THREAT,FIELD,TILE,ACTION));
        }
        expect(StarterDefenseEvidenceGate.Result.WRONG_SCOPE,new StarterDefenseEvidenceGate.Trial(true,true,false,
            scope(NOW.sceneId(),NOW.epoch(),NOW.at(),StarterMatchScope.Entry.PRACTICE_FROM_BATTLE_LOG),NOW,1310,HAND,THREAT,FIELD,TILE,ACTION));
        System.out.println(count+" synthetic proof combinations; not a physical QA result.");
    }
}
