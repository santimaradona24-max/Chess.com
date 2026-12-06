package org.arena.capture;
import java.nio.ByteBuffer;
public final class FrameStampTest {
    static final int W=383,H=767,STRIDE=1560,BASE=16;
    static void color(ByteBuffer b,double u,double v,int r,int g,int blue){
        int i=BASE+(int)(H*v)*STRIDE+(int)(W*u)*4;
        b.put(i,(byte)r);b.put(i+1,(byte)g);b.put(i+2,(byte)blue);
    }
    static void check(boolean pass,String label){if(!pass)throw new AssertionError(label);}
    public static void main(String[] args){
        ByteBuffer b=ByteBuffer.allocate(BASE+STRIDE*H);
        b.position(BASE);
        color(b,.20,.20,245,35,55); color(b,.80,.20,35,220,235);
        color(b,.20,.76,240,211,45); color(b,.80,.76,168,65,240);
        check(FrameStamp.fixture(b,W,H,STRIDE,4),"preserve row padding and buffer offset");
        b.limit(STRIDE*400);
        check(!FrameStamp.fixture(b,W,H,STRIDE,4),"reject truncated lower half");
        b.limit(b.capacity());
        check(!FrameStamp.fixture(b,H,W,STRIDE,4),"reject landscape");
        check(!FrameStamp.fixture(b,W,H,W*3,4),"reject overlapping rows");
        color(b,.80,.76,215,65,240);
        check(!FrameStamp.fixture(b,W,H,STRIDE,4),"reject one missing witness");
        int[] normalized=new int[384*806];
        check(FrameStamp.unpack(b,W,H,STRIDE,4,normalized),"unpack padded ImageReader plane");
        check(normalized[(int)(.2*806)*384+(int)(.2*384)]==0xf52337,"unpack preserves RGB order");
        b.limit(STRIDE*400);
        check(!FrameStamp.unpack(b,W,H,STRIDE,4,normalized),"unpack rejects incomplete data");

        int cw=384,ch=806,top=34,total=ch+top*2;
        ByteBuffer boxed=ByteBuffer.allocate(cw*total*4);
        for(int y=top;y<top+ch;y++)for(int x=0;x<cw;x++)boxed.put(4*(y*cw+x),(byte)87);
        PlayerHud.Viewport box=PlayerHud.viewport(boxed,cw,total,cw*4,4);
        check(box!=null&&box.x==0&&box.y==top&&box.h==ch,"shared viewport removes symmetric bars");
        check(FrameStamp.unpack(boxed,cw,total,cw*4,4,normalized,box.x,box.y,box.w,box.h),"crop terrain");
        check(normalized[0]==0x570000&&normalized[normalized.length-1]==0x570000,"exact viewport boundaries");
        check(!FrameStamp.unpack(boxed,cw,total,cw*4,4,normalized,0,top,cw+1,ch),"reject outside");
        check(FrameStamp.sameGeometry(480,960,0,480,960,0),"insets can change without geometry");
        check(!FrameStamp.sameGeometry(480,960,0,480,960,2),"reject 180-degree rotation");
        check(!FrameStamp.sameGeometry(480,960,0,960,480,1),"reject changed orientation");
        check(!FrameStamp.sameGeometry(480,960,0,480,900,0),"reject changed bounds");
        System.out.println("16 JVM capture sampler checks passed");
    }
}
