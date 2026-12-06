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
        System.out.println("Seven capture and recognition states distinctly worded");
    }
    private static void test(String arena,boolean hud,int elixir,boolean c,boolean perm,String word){
        if(!Readiness.caption(arena,hud,elixir,c,perm).contains(word))throw new AssertionError(word);
    }
}
