package org.arena.capture;

import java.util.Arrays;

final class BridgeContactTest {
    static void ok(boolean value){if(!value)throw new AssertionError();}
    static int[] plaque(int center,int y,int color){
        int[] pixels=new int[384*806];
        Arrays.fill(pixels,0x759c2a);
        put(pixels,center,y,color);
        return pixels;
    }
    static void put(int[] pixels,int center,int y,int color){
        for(int j=0;j<11;j++)for(int i=-5;i<6;i++)pixels[(j+y)*384+center+i]=color;
        for(int j=3;j<8;j++)pixels[(j+y)*384+center]=0xf4f4ff;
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
        m.reset();
        for(int i=0;i<3;i++){
            int[] crowded=plaque(65,315+5*i,red);
            put(crowded,110,315,red); // static plaque on the same lane cannot suppress the tracked one
            ok(m.observe(crowded,0,0,6,300L*i)==(i==2?BridgeContact.LEFT:0));
        }
        m.reset();
        for(int i=0;i<3;i++){
            int[] two=plaque(63,316+6*i,red);
            put(two,105,319+4*i,red); // independently moving, well separated
            put(two,301,321+5*i,red);
            ok(m.observe(two,0,0,7,300L*i)==(i==2?(BridgeContact.LEFT|BridgeContact.RIGHT):0));
        }
        m.reset();
        ok(m.observe(plaque(80,315,red),0,0,8,300)==0);
        ok(m.observe(plaque(80,320,red),0,0,8,600)==0);
        int[] split=plaque(70,327,red);put(split,90,327,red);
        ok(m.observe(split,0,0,8,900)==0); // one possible predecessor, two successors
        ok(m.observe(plaque(80,333,red),0,0,8,1200)==0); // ambiguous merge
        ok(m.observe(plaque(80,339,red),0,0,8,1500)==0);
        ok(m.observe(plaque(80,345,red),0,0,8,1800)==BridgeContact.LEFT);
        ok(m.observe(plaque(80,347,red),Integer.MIN_VALUE,0,8,2000)==0);
        ok(m.observe(plaque(80,350,red),0,Integer.MIN_VALUE,8,2300)==0);
        m.reset();
        for(int i=0;i<4;i++){
            int[] saturation=plaque(52,280+6*i,red);
            for(int j=1;j<9;j++)put(saturation,52+(j%3)*30,280+6*i+(j/3)*32,red);
            ok(m.observe(saturation,0,0,9,300L*i)==0);
        }
        m.reset();
        ok(m.observe(plaque(80,330,red),0,0,10,300)==0);
        ok(m.observe(plaque(80,336,red),0,0,10,345)==0);
        ok(m.observe(plaque(80,342,red),0,0,10,390)==0);
        FreePlay.Plan p=FreePlay.noteForBridge(BridgeContact.RIGHT);
        ok(p!=null&&!p.ring()&&p.card==null&&p.place.endsWith("→"));
        System.out.println("Bridge direction, freeze, gap, scene, allies, crowded lanes, splits, merges, invalid offsets, central effect and no-placement checks passed");
    }
}
