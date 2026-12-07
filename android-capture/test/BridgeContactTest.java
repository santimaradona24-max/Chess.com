package org.arena.capture;

import java.util.Arrays;

final class BridgeContactTest {
    static void ok(boolean value){if(!value)throw new AssertionError();}
    static int[] plaque(int center,int y,int color){
        int[] pixels=new int[384*806];
        Arrays.fill(pixels,0x759c2a);
        for(int j=0;j<11;j++)for(int i=-5;i<6;i++)pixels[(j+y)*384+center+i]=color;
        for(int j=3;j<8;j++)pixels[(j+y)*384+center]=0xf4f4ff;
        return pixels;
    }
    public static void main(String[] args){
        final int red=0xb62148, blue=0x2645d7;
        BridgeContact m=new BridgeContact();
        ok(m.observe(plaque(88,326,red),0,0,1,500)==0);
        ok(m.observe(plaque(88,331,red),0,0,1,800)==0);
        ok(m.observe(plaque(88,340,red),0,0,1,1100)==BridgeContact.LEFT);
        ok(m.observe(plaque(88,340,red),0,0,1,1400)==0); // freeze is not advancing
        ok(m.observe(plaque(88,344,red),0,0,1,1700)==0);
        ok(m.observe(plaque(88,346,red),0,0,2,2000)==0); // geometry changed
        ok(m.observe(plaque(88,349,red),0,0,2,2300)==0);
        ok(m.observe(plaque(88,355,red),0,0,2,3100)==0); // capture was discontinuous
        m.reset();
        for(int i=0;i<6;i++){
            ok(m.observe(plaque(85,320+i*5,blue),0,0,3,300*i)==0);
            ok(m.observe(plaque(192,320+i*5,red),0,0,3,300*i+1)==0);
        }
        m.reset();
        ok(m.observe(plaque(293,325,red),0,0,4,300)==0);
        ok(m.observe(plaque(293,330,red),0,0,4,600)==0);
        ok(m.observe(plaque(293,335,red),0,0,4,900)==BridgeContact.RIGHT);
        FreePlay.Plan p=FreePlay.noteForBridge(BridgeContact.RIGHT);
        ok(p!=null&&!p.ring()&&p.card==null&&p.place.endsWith("→"));
        System.out.println("Bridge direction, freeze, gap, scene, allies, central effect and no-placement checks passed");
    }
}
