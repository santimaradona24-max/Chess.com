package org.arena.capture;

final class ReadinessTest {
    public static void main(String[] a){
        test("metal",true,8,true,false,"permiso");
        test(null,true,8,false,true,"encuadre");
        test("dungeon",true,8,false,true,"todavía");
        test("castle",false,8,false,true,"barra de cartas");
        test("castle",true,-1,false,true,"elixir");
        test("metal",true,7,false,true,"jugada compatible");
        test("metal",true,7,true,true,"Confirmando la casilla");
        equal("Volvé a Clash",Readiness.captureCaption(false,3600,1000,0,0));
        equal("Volvé a Clash",Readiness.captureCaption(false,1500,1000,1470,1480));
        equal("Iniciando captura…",Readiness.captureCaption(true,3800,3600,1200,0));
        equal("No llegan imágenes",Readiness.captureCaption(true,5801,3600,1200,0));
        equal("Llegan imágenes · leyendo",Readiness.captureCaption(true,3900,3600,3840,3500));
        equal("Llegan imágenes · leyendo",Readiness.captureCaption(true,6000,3600,5900,3601));
        if(Readiness.captureCaption(true,3900,3600,3840,3850)!=null)throw new AssertionError("fresh frame should use planned guidance");
        Readiness.Stabilizer stable=new Readiness.Stabilizer();
        equal(Readiness.READING,stable.observe("Buscando partida",1,0));
        equal(Readiness.READING,stable.observe("Leyendo elixir",1,400));
        equal(Readiness.READING,stable.observe("Buscando partida",1,750));
        equal("Buscando partida",stable.observe("Buscando partida",1,1650));
        equal("Buscando partida",stable.observe("Leyendo elixir",1,1850));
        equal(Readiness.READING,stable.observe("Leyendo elixir",2,2000));
        equal("Río ↓ 6 filas · Eje de tu rey ← 2 casillas",Readiness.placement("starter",
            new CastleCoach.Advice(1,162,452,"Caballero",true)));
        equal("Detrás de tu rey · →",Readiness.placement("starter",
            new CastleCoach.Advice(1,245,549,"Gigante",true)));
        System.out.println("Brief recognition errors do not replace the on-screen state, and verified starter placements have text.");
    }
    private static void equal(String expected,String value){
        if(!expected.equals(value))throw new AssertionError(expected+" != "+value);
    }
    private static void test(String arena,boolean hud,int elixir,boolean c,boolean perm,String word){
        if(!Readiness.caption(arena,hud,elixir,c,perm).contains(word))throw new AssertionError(word);
    }
}
