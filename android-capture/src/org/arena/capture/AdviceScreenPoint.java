package org.arena.capture;

/** Same viewport used for map decoding, projected back to physical full-screen pixels. */
final class AdviceScreenPoint {
    final float x,y,worldScaleX,worldScaleY;
    private AdviceScreenPoint(float x,float y,float sx,float sy){
        this.x=x;this.y=y;worldScaleX=sx;worldScaleY=sy;
    }
    // Measured Starter cells are about 20–20.5 x 15 world pixels.
    // Draw short brackets near the x edges, leaving the central 17 px
    // terrain witness unobstructed without spanning the adjacent row.
    float starterHalfW(){return 9.8f*worldScaleX;}
    float starterHalfH(){return 7.0f*worldScaleY;}
    float starterStroke(float density){
        return Math.min(2f*density,1.55f*Math.min(worldScaleX,worldScaleY));
    }
    static AdviceScreenPoint of(float x,float y,PlayerHud.Viewport b,int frameW,int frameH,int physicalW,int physicalH){
        if(b==null||!Float.isFinite(x)||!Float.isFinite(y)||x<0||y<0||x>=384||y>=806
                ||frameW<=0||frameH<=0||physicalW<=0||physicalH<=0||b.x<0||b.y<0||b.w<=0||b.h<=0
                ||(long)b.x+b.w>frameW||(long)b.y+b.h>frameH)return null;
        return new AdviceScreenPoint((b.x+(x+.5f)*b.w/384f)*physicalW/frameW,
            (b.y+(y+.5f)*b.h/806f)*physicalH/frameH,
            (b.w/384f)*physicalW/frameW,(b.h/806f)*physicalH/frameH);
    }
}

