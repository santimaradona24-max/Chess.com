package org.arena.capture;
/** Host probe of the compile-time split; Android package remains built only in CI. */
public final class StarterSeamPolicyTest {
    public static void main(String[] args) {
        boolean fixture=Boolean.parseBoolean(args[0]);
        int cases=0;
        for (int dx=-6;dx<=6;dx++)for(int dy=-6;dy<=6;dy++) {
            check(GuidanceFrame.play("starter",dx,dy,new CastleCoach.Advice(1,162+dx,452+dy,"Caballero",true),680)!=null,"front rejected");
            for(String c:new String[]{"Gigante","Mosquetera"}) {
                CastleCoach.Advice old=new CastleCoach.Advice(1,245+dx,549+dy,c,true);
                check((GuidanceFrame.play("starter",dx,dy,old,680)!=null)==fixture,"back marker mismatch: "+c);
                check((!Readiness.placement("starter",old).isEmpty())==fixture,"back text mismatch: "+c);
                cases+=2;
            }
            cases++;
        }
        System.out.println((fixture?"laboratory":"distribution")+": "+cases+" shifted registered points passed");
    }
    private static void check(boolean condition,String error){if(!condition)throw new AssertionError(error);}
}
