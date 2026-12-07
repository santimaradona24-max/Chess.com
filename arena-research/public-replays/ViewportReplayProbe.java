package org.arena.capture;
import java.io.*;
import java.nio.ByteBuffer;
final class ViewportReplayProbe {
    public static void main(String[] args)throws Exception{
        int w=Integer.parseInt(args[0]),h=Integer.parseInt(args[1]);
        byte[] pixels=new byte[w*h*4];var raw=ByteBuffer.wrap(pixels);
        var in=new BufferedInputStream(System.in);
        for(int i=0;in.readNBytes(pixels,0,pixels.length)==pixels.length;i++){
            var view=PlayerHud.viewport(raw,w,h,w*4,4);
            if(view==null){System.out.println(i+" no viewport");continue;}
            for(int[] xy:new int[][]{{101,394},{101,391},{79,377},{162,452}}){
                var p=AdviceScreenPoint.of(xy[0],xy[1],view,w,h,w,h);
                if(p==null)throw new IllegalStateException("point");
                System.out.printf(java.util.Locale.ROOT,
                    "%d viewport=%d,%d,%d,%d px %d,%d -> %.2f,%.2f rect half %.2f,%.2f%n",
                    i,view.x,view.y,view.w,view.h,xy[0],xy[1],p.x,p.y,p.starterHalfW(),p.starterHalfH());
            }
        }
    }
}
