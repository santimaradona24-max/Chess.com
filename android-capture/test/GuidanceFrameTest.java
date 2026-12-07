package org.arena.capture;

final class GuidanceFrameTest {
    private static int checks;
    private static void check(boolean condition){
        checks++;if(!condition)throw new AssertionError("guidance check "+checks);
    }
    public static void main(String[] args){
        long until=1680;
        CastleCoach.Advice knight=new CastleCoach.Advice(0,164,450,"Caballero",true);
        GuidanceFrame opening=GuidanceFrame.play("starter",2,-2,knight,until);
        check(opening.action.equals("Jugá Caballero"));
        check(opening.place.contains("6 filas")&&opening.place.contains("←"));
        check(opening.at(until-1)==opening);
        check(opening.at(until).place.isEmpty());
        check(!opening.at(until).action.contains("Caballero"));
        check(GuidanceFrame.play("starter",0,0,knight,until)==null); // wrong transform
        check(GuidanceFrame.play("starter",0,0,new CastleCoach.Advice(0,162,452,"Mini P.E.K.K.A.",false),until)==null);
        check(GuidanceFrame.play("castle",0,0,new CastleCoach.Advice(0,284,418),until)==null); // no threat
        CastleCoach.Advice wizard=new CastleCoach.Advice(0,284,418,"Mago eléctrico",false,CastleCoach.Threat.ROYAL_GIANT);
        GuidanceFrame defense=GuidanceFrame.play("castle",0,0,wizard,until);
        check(defense.action.equals("Jugá Mago eléctrico"));
        check(defense.context.equals("Contra Gigante Noble")&&defense.place.endsWith("→"));
        check(GuidanceFrame.play("metal",0,0,wizard,until)==null); // wrong arena
        CastleCoach.Advice bats=new CastleCoach.Advice(3,57,383,"Murciélagos",false,CastleCoach.Threat.SKELETON_BARREL);
        check(GuidanceFrame.play("metal",0,0,bats,until).context.equals("Contra Barril de esqueletos"));
        check(GuidanceFrame.play("metal",0,0,new CastleCoach.Advice(3,57,383,"Murciélagos",false,CastleCoach.Threat.ROYAL_GIANT),until)==null);
        check(GuidanceFrame.play("starter",0,0,new CastleCoach.Advice(4,162,452,"Caballero",true),until)==null);
        check(GuidanceFrame.play("starter",0,0,new CastleCoach.Advice(0,Float.NaN,452,"Caballero",true),until)==null);
        GuidanceFrame unknown=GuidanceFrame.note("Amenaza sin confirmar","Carril →",until);
        check(unknown.context.equals("Carril →")&&unknown.place.isEmpty());
        check(unknown.at(until).context.isEmpty());
        AdviceLatch latch=new AdviceLatch();
        check(latch.observe(wizard,1,400)==null);
        check(latch.observe(new CastleCoach.Advice(0,284,418,"Mago eléctrico",false,CastleCoach.Threat.SKELETON_BARREL),1,560)==null);
        check(latch.observe(wizard,1,680)==null);
        check(latch.observe(wizard,2,780)==null); // new geometry
        check(latch.observe(wizard,2,1080)==wizard);
        long now=1100;
        GuidanceFrame renewal=GuidanceFrame.play("starter",2,-2,knight,1980);
        check(GuidanceFrame.keepPainted(opening,renewal,now,until,true,true,100,200,100.5f,199.5f));
        check(opening.until==until&&opening.at(until).place.isEmpty()); // no extra lease
        check(!GuidanceFrame.keepPainted(opening,renewal,until,until,true,true,100,200,100,200));
        check(!GuidanceFrame.keepPainted(opening,renewal,now,until+1,true,true,100,200,100,200));
        check(!GuidanceFrame.keepPainted(opening,renewal,now,until,false,true,100,200,100,200));
        check(!GuidanceFrame.keepPainted(opening,renewal,now,until,true,false,100,200,100,200));
        check(!GuidanceFrame.keepPainted(opening,renewal,now,until,true,true,100,200,101,200));
        check(!GuidanceFrame.keepPainted(opening,renewal,now,until,true,true,100,200,100,201));
        check(!GuidanceFrame.keepPainted(opening,renewal,now,until,true,true,100,200,Float.NaN,200));
        check(!GuidanceFrame.keepPainted(opening,opening,now,until,true,true,100,200,100,200));
        check(!GuidanceFrame.keepPainted(opening,null,now,until,true,true,100,200,100,200));
        check(!GuidanceFrame.keepPainted(unknown,renewal,now,until,true,true,100,200,100,200));
        check(!GuidanceFrame.keepPainted(defense,renewal,now,until,true,true,100,200,100,200));
        System.out.println(checks+" guidance contract checks passed");
    }
}
