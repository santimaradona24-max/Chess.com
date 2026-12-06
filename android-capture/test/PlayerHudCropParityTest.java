package org.arena.capture;

import java.io.DataInputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;

/** Real HUD pixels must not change with buffer padding, slices, or the faster heap path. */
public final class PlayerHudCropParityTest {
    public static void main(String[] args) throws Exception {
        DataInputStream in=new DataInputStream(System.in);
        int w=in.readUnsignedShort(),h=in.readUnsignedShort(),stride=w*4+64;
        byte[] src=new byte[w*h*3]; in.readFully(src);
        ByteBuffer heap=ByteBuffer.allocate(19+stride*h+64); heap.position(19);
        ByteBuffer slice=heap.slice(); slice.position(11);
        ByteBuffer direct=ByteBuffer.allocateDirect(11+stride*h); direct.position(11);
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int q=(y*w+x)*3,d=11+y*stride+x*4;
            for(int c=0;c<3;c++){
                slice.put(d+c,src[q+c]);
                direct.put(d+c,src[q+c]);
            }
        }
        int[] a=new int[480*175],b=new int[a.length];
        if(!PlayerHud.crop(slice,w,h,stride,4,a)||!PlayerHud.crop(direct,w,h,stride,4,b))
            throw new AssertionError("the actual player HUD is not registered");
        if(!Arrays.equals(a,b))throw new AssertionError("heap crop differs from direct crop");
        int diversity=(int)Arrays.stream(a).distinct().count();
        if(diversity<500)throw new AssertionError("fixture doesn't exercise real HUD pixels");
        System.out.println("Real HUD: exact agreement across "+a.length+" pixels with strided direct and sliced heap buffers.");
    }
}
