package org.arena.capture;

/** Same viewport used for map decoding, projected back to physical full-screen pixels. */
final class AdviceScreenPoint {
    final float x,y;
    private AdviceScreenPoint(float x,float y){this.x=x;this.y=y;}
    static AdviceScreenPoint of(float x,float y,PlayerHud.Viewport b,int frameW,int frameH,int physicalW,int physicalH){
        if(b==null||!Float.isFinite(x)||!Float.isFinite(y)||x<0||y<0||x>=384||y>=806
                ||frameW<=0||frameH<=0||physicalW<=0||physicalH<=0||b.x<0||b.y<0||b.w<=0||b.h<=0
                ||(long)b.x+b.w>frameW||(long)b.y+b.h>frameH)return null;
        // The last accepted fractional sample must stay within its source crop.
        return new AdviceScreenPoint((float)((b.x+Math.min(x+.5d,383.5d)*b.w/384d)*physicalW/frameW),
            (float)((b.y+Math.min(y+.5d,805.5d)*b.h/806d)*physicalH/frameH));
    }
    static boolean aligned(float seenX,float seenY,float expectedX,float expectedY){
        return Math.abs(seenX-expectedX)<=3f&&Math.abs(seenY-expectedY)<=3f;
    }
}
