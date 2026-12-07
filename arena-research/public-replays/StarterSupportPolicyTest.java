import java.util.Locale;

final class StarterSupportPolicyTest {
    static OwnCardActionWitness.Frame f(int ms,int n){
        return new OwnCardActionWitness.Frame("synthetic",4,ms,String.format(Locale.ROOT,"%064x",n));
    }
    static final OwnCardActionWitness.Card KNIGHT=OwnCardActionWitness.Card.KNIGHT;
    static final OwnCardActionWitness.Card MUSK=OwnCardActionWitness.Card.MUSKETEER;
    static final OwnCardActionWitness.Cell CELL=new OwnCardActionWitness.Cell(151.5f,442.5f,170.5f,458.5f);
    static int checks;
    static void need(StarterSupportPolicy.Result expected,StarterSupportPolicy.Trial t){
        var got=StarterSupportPolicy.check(t);checks++;
        if(got!=expected)throw new AssertionError(expected+" vs "+got);
    }
    public static void main(String[] args){
        var active=StarterSupportPolicy.Motion.ADVANCING;
        var own=StarterSupportPolicy.Team.OWN;
        var later=f(2000,2);
        var early=f(1800,1);
        for(var firstTeam:StarterSupportPolicy.Team.values())
            for(var nextTeam:StarterSupportPolicy.Team.values())
                for(var firstMotion:StarterSupportPolicy.Motion.values())
                    for(var nextMotion:StarterSupportPolicy.Motion.values())
                        for(int e=0;e<=10;e++){
                            var a=new StarterSupportPolicy.Ally(early,firstTeam,KNIGHT,firstMotion,154,416,true,true);
                            var b=new StarterSupportPolicy.Ally(later,nextTeam,KNIGHT,nextMotion,155,410,true,true);
                            var t=new StarterSupportPolicy.Trial(later,a,b,2220,true,true,false,true,MUSK,2,4,e,true,CELL,162,452,true,false);
                            var expected=e<7?StarterSupportPolicy.Result.HAND_UNPROVEN:
                                firstTeam!=own||nextTeam!=own?StarterSupportPolicy.Result.NOT_ALLIED:
                                firstMotion!=active||nextMotion!=active?StarterSupportPolicy.Result.ALLY_NOT_MOVING:
                                StarterSupportPolicy.Result.LAB_SUPPORT_CANDIDATE;
                            need(expected,t);
                        }
        var a=new StarterSupportPolicy.Ally(early,own,KNIGHT,active,154,416,true,true);
        var b=new StarterSupportPolicy.Ally(later,own,KNIGHT,active,155,410,true,true);
        need(StarterSupportPolicy.Result.MIXED_FIELD,new StarterSupportPolicy.Trial(later,a,b,2220,true,true,false,true,MUSK,2,4,8,true,CELL,162,452,true,true));
        need(StarterSupportPolicy.Result.CELL_UNPROVEN,new StarterSupportPolicy.Trial(later,a,b,2220,true,true,false,true,MUSK,2,4,8,true,CELL,245,549,true,false));
        need(StarterSupportPolicy.Result.LATE,new StarterSupportPolicy.Trial(later,a,b,2331,true,true,false,true,MUSK,2,4,8,true,CELL,162,452,true,false));
        need(StarterSupportPolicy.Result.INACTIVE,new StarterSupportPolicy.Trial(later,a,b,2220,true,true,true,true,MUSK,2,4,8,true,CELL,162,452,true,false));
        need(StarterSupportPolicy.Result.INACTIVE,new StarterSupportPolicy.Trial(later,a,b,2220,true,false,false,true,MUSK,2,4,8,true,CELL,162,452,true,false));
        need(StarterSupportPolicy.Result.WRONG_MODE,new StarterSupportPolicy.Trial(later,a,b,2220,false,true,false,true,MUSK,2,4,8,true,CELL,162,452,true,false));
        // This shape mirrors the annotated human action: the circular clock
        // has not yet cleared when this player decides to queue the support.
        var waiting=new StarterSupportPolicy.Ally(later,own,KNIGHT,StarterSupportPolicy.Motion.SPAWNING,155,410,true,false);
        need(StarterSupportPolicy.Result.ALLY_NOT_MOVING,new StarterSupportPolicy.Trial(later,a,waiting,2220,true,true,false,true,MUSK,2,4,7,true,CELL,162,452,true,false));
        System.out.println(checks+" support scenarios; no release recommendations or certified live plays.");
    }
}
