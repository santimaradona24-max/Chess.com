package org.arena.capture;

import java.util.Arrays;

final class StarterSelectionTest {
    private static final int W=384,H=806,TOP=230,END=575,GRASS=0x8fb94c,ORANGE=0xc79444;
    private static int tests;
    public static void main(String[] args) {
        int[] clear=new int[(END-TOP)*W], pitch=new int[W*H];
        Arrays.fill(clear,GRASS);
        Arrays.fill(pitch,GRASS);
        check(!StarterSelection.tinted(clear,TOP,pitch,0,0),"quiet turf");
        rectangle(pitch,0,220,W,345,ORANGE);
        check(StarterSelection.tinted(clear,TOP,pitch,0,0),"both restricted sides with neutral own field");
        check(StarterSelection.tinted(clear,TOP,pitch,6,-6),"legal scaled view offset");
        check(!StarterSelection.tinted(clear,TOP,pitch,7,0),"unexpected alignment");
        check(!StarterSelection.tinted(clear,TOP,pitch,Integer.MIN_VALUE,0),"overflow alignment");
        check(!StarterSelection.tinted(clear,TOP,pitch,0,Integer.MAX_VALUE),"vertical alignment");
        check(!StarterSelection.tinted(new int[(435-TOP)*W],TOP,pitch,0,0),"short reference");
        check(StarterSelection.tinted(clear,TOP,pitch,0,0),"repeat stable");
        rectangle(pitch,192,220,W,345,GRASS);
        check(!StarterSelection.tinted(clear,TOP,pitch,0,0),"single lane colored by action");
        Arrays.fill(pitch,ORANGE);
        check(!StarterSelection.tinted(clear,TOP,pitch,0,0),"global warm effect is not drag");
        Arrays.fill(pitch,GRASS);
        rectangle(pitch,74,250,97,278,ORANGE);
        check(!StarterSelection.tinted(clear,TOP,pitch,0,0),"single actor or fireball");
        rectangle(pitch,0,220,W,345,ORANGE);
        rectangle(pitch,94,419,108,431,ORANGE);
        check(!StarterSelection.tinted(clear,TOP,pitch,0,0),"own lane also warms");
        Arrays.fill(pitch,GRASS);
        rectangle(pitch,0,220,W,345,ORANGE);
        rectangle(pitch,151,442,175,468,0x888888);
        check(StarterSelection.tinted(clear,TOP,pitch,0,0),"center ring outside control patches");
        check(!StarterSelection.tinted(clear,-1,pitch,0,0),"invalid top");
        check(!StarterSelection.tinted(clear,TOP,new int[1],0,0),"invalid world dimensions");
        check(!StarterSelection.tinted(null,TOP,pitch,0,0),"missing reference");
        System.out.println(tests+" asymmetric terrain selection checks passed");
    }
    private static void rectangle(int[] p,int x,int y,int endX,int endY,int color){
        for(int j=y;j<endY;j++)Arrays.fill(p,j*W+x,j*W+endX,color);
    }
    private static void check(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
        tests++;
    }
}
