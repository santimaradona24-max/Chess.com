package org.arena.capture;
import java.nio.ByteBuffer;

/** Diagnostic fixture witness only; not a Clash model or a position estimator. */
final class FrameStamp {
    private FrameStamp(){}
    static boolean sameGeometry(int w,int h,int rotation,int nw,int nh,int nr){
        return w>=220&&h>w&&w==nw&&h==nh&&rotation>=0&&rotation<=3&&rotation==nr;
    }
    static boolean fixture(ByteBuffer b,int width,int height,int rowStride,int pixelStride){
        if(b==null||width<220||height<=width||pixelStride<3||rowStride<(long)width*pixelStride)
            return false;
        return near(b,width,height,rowStride,pixelStride,.20,.20,245,35,55)
            &&near(b,width,height,rowStride,pixelStride,.80,.20,35,220,235)
            &&near(b,width,height,rowStride,pixelStride,.20,.76,240,211,45)
            &&near(b,width,height,rowStride,pixelStride,.80,.76,168,65,240);
    }
    static boolean unpack(ByteBuffer b,int width,int height,int rowStride,int pixelStride,int[] rgb){
        return unpack(b,width,height,rowStride,pixelStride,rgb,0,0,width,height);
    }
    static boolean unpack(ByteBuffer b,int width,int height,int rowStride,int pixelStride,int[] rgb,
                          int x0,int y0,int contentWidth,int contentHeight){
        if(x0<0||y0<0||contentWidth<1||contentHeight<1||(long)x0+contentWidth>width
                ||(long)y0+contentHeight>height)return false;
        if(b==null||width<220||height<(long)width*1.8||height>(long)width*2.45||
           pixelStride<3||rowStride<(long)width*pixelStride||rgb.length!=384*806)return false;
        int base=b.position();
        if(base+(long)(height-1)*rowStride+(long)(width-1)*pixelStride+2>=b.limit())return false;
        for(int y=0;y<806;y++){
            int sourceY=y0+Math.min(contentHeight-1,(int)((y+.5)*contentHeight/806));
            int line=base+sourceY*rowStride;
            for(int x=0;x<384;x++){
                int sourceX=x0+Math.min(contentWidth-1,(int)((x+.5)*contentWidth/384));
                int i=line+sourceX*pixelStride;
                rgb[y*384+x]=((b.get(i)&255)<<16)|((b.get(i+1)&255)<<8)|(b.get(i+2)&255);
            }
        }
        return true;
    }
    private static boolean near(ByteBuffer b,int w,int h,int stride,int pixel,
                                double u,double v,int r,int g,int blue){
        long offset=b.position()+(long)(int)(v*h)*stride+(long)(int)(u*w)*pixel;
        if(offset<0||offset+2>=b.limit())return false;
        int i=(int)offset;
        return Math.abs((b.get(i)&255)-r)<=22&&Math.abs((b.get(i+1)&255)-g)<=22
            &&Math.abs((b.get(i+2)&255)-blue)<=22;
    }
}
