package org.arena.capture;

/** Screen-coordinate check before a frame may paint an actionable marker. */
final class MarkerAlignment {
    static final int ALIGNED=0, CORRECT=1, REJECT=2;
    private static final float TOLERANCE=3f;
    private MarkerAlignment(){}
    static int check(float wantX,float wantY,float actualX,float actualY,int width,boolean alreadyCorrected){
        if(width<=0||!Float.isFinite(wantX)||!Float.isFinite(wantY)
                ||!Float.isFinite(actualX)||!Float.isFinite(actualY))return REJECT;
        float dx=wantX-actualX,dy=wantY-actualY;
        if(Math.abs(dx)<=TOLERANCE&&Math.abs(dy)<=TOLERANCE)return ALIGNED;
        int limit=width/6;
        if(alreadyCorrected||Math.abs(dx)>limit||Math.abs(dy)>limit)return REJECT;
        return CORRECT;
    }
}
