package org.arena.capture;

final class MarkerAlignmentTest {
    static void eq(int want,int got){if(want!=got)throw new AssertionError(want+" != "+got);}
    public static void main(String[] args){
        int count=0;
        for(int width:new int[]{480,720,1080}){
            for(int height:new int[]{1093,1640,2460}){
                float x=width*.42f,y=height*.59f;
                eq(MarkerAlignment.ALIGNED,MarkerAlignment.check(x,y,Math.round(x),Math.round(y),width,false));
                eq(MarkerAlignment.ALIGNED,MarkerAlignment.check(x,y,x+2,y-3,width,true));
                eq(MarkerAlignment.CORRECT,MarkerAlignment.check(x,y,x,y-24,width,false));
                eq(MarkerAlignment.CORRECT,MarkerAlignment.check(x,y,x+11,y+36,width,false));
                eq(MarkerAlignment.REJECT,MarkerAlignment.check(x,y,x,y-24,width,true));
                eq(MarkerAlignment.REJECT,MarkerAlignment.check(x,y,x-width/6f-1,y,width,false));
                eq(MarkerAlignment.REJECT,MarkerAlignment.check(x,y,x,y+width/6f+1,width,false));
                eq(MarkerAlignment.REJECT,MarkerAlignment.check(x,y,Float.NaN,y,width,false));
                count+=8;
            }
        }
        eq(MarkerAlignment.REJECT,MarkerAlignment.check(8,9,8,9,0,false));
        eq(MarkerAlignment.REJECT,MarkerAlignment.check(Float.POSITIVE_INFINITY,9,8,9,480,false));
        System.out.println((count+2)+" marker screens: aligned, one correction, persistent mismatch, invalid geometry");
    }
}
