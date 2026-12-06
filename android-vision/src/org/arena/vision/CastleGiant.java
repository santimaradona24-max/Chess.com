package org.arena.vision;

import java.io.*;

/** Audit-limited right-lane Royal Giant detector. Requires color, an HP strip and body art. */
public final class CastleGiant {
    private static final int W=384,H=806,PW=26,PH=24,N=PW*PH;
    private final float[][] refs;
    public static final class Seen {
        public final int x,y;
        public final double score;
        Seen(int x,int y,double score){this.x=x;this.y=y;this.score=score;}
    }
    public CastleGiant(InputStream src)throws IOException{
        DataInputStream in=new DataInputStream(src);
        if(in.readInt()!=0x43524731)throw new IOException("not a Royal Giant bank");
        int count=in.readUnsignedByte();
        if(count<2||count>8)throw new IOException("invalid bank size");
        refs=new float[count][];
        int[] colors=new int[N];
        for(int i=0;i<count;i++){
            for(int j=0;j<N;j++)colors[j]=(in.readUnsignedByte()<<16)|(in.readUnsignedByte()<<8)|in.readUnsignedByte();
            refs[i]=feature(colors,PW,0,0);
            if(refs[i]==null)throw new IOException("flat bank");
        }
        if(in.read()!=-1)throw new IOException("trailing bank data");
    }
    public Seen read(int[] frame,int dx,int dy){
        if(frame==null||frame.length!=W*H||Math.abs(dx)>7||Math.abs(dy)>7)return null;
        Seen best=null,other=null;
        for(int y=330+dy;y<=365+dy;y++)for(int x=286+dx;x<=322+dx;x++){
            if(!hasStrip(frame,x,y))continue;
            float[] candidate=feature(frame,W,x-13,y+6);
            if(candidate==null)continue;
            double peak=-1;
            for(float[] ref:refs){
                double score=0;
                for(int k=0;k<candidate.length;k++)score+=candidate[k]*ref[k];
                peak=Math.max(peak,score);
            }
            if(peak<.83)continue;
            Seen next=new Seen(x,y,peak);
            if(best==null){best=next;continue;}
            if(Math.abs(best.x-x)<=6&&Math.abs(best.y-y)<=6){
                if(peak>best.score)best=next;
            }else if(peak>best.score){other=best;best=next;}
            else if(other==null||peak>other.score)other=next;
        }
        if(best!=null&&other!=null&&best.score-other.score<.07)return null;
        return best;
    }
    public static boolean rightTowerStanding(int[] rgb,int dx,int dy){
        // Both blue shoulders of the right friendly Crown Tower must be present.
        // The purple rubble does not carry either shoulder after the tower falls.
        return rgb!=null&&rgb.length==W*H&&Math.abs(dx)<=7&&Math.abs(dy)<=7
            &&shoulder(rgb,274+dx,460+dy)>=45&&shoulder(rgb,313+dx,460+dy)>=45;
    }
    private static int shoulder(int[] rgb,int left,int top){
        int count=0;
        for(int y=top;y<top+20;y++)for(int x=left;x<left+19;x++){
            int p=rgb[y*W+x],r=(p>>16)&255,g=(p>>8)&255,b=p&255;
            if(r<100&&b>=140&&g>70&&b-r>=65&&b-g>=12)count++;
        }
        return count;
    }
    private static boolean hasStrip(int[] rgb,int x,int y){
        if(red(rgb[y*W+x-1])||red(rgb[(y-1)*W+x+4]))return false;
        for(int row=0;row<3;row++){
            int n=0;
            for(int step=0;step<12;step++)if(red(rgb[(y+row)*W+x+step]))n++;
            if(n<10)return false;
        }
        return true;
    }
    private static boolean red(int p){
        int r=(p>>16)&255,g=(p>>8)&255,b=p&255;
        return r>=136&&r-g>=81&&b-g>=20&&r-b>=24;
    }
    private static float[] feature(int[] rgb,int stride,int x,int y){
        float[] a=new float[N*3];
        int k=0,gold=0;
        for(int j=0;j<PH;j++)for(int i=0;i<PW;i++){
            int p=rgb[(y+j)*stride+x+i],r=(p>>16)&255,g=(p>>8)&255,b=p&255;
            if(r>140&&g>90&&r>=g&&g-b>=26)gold++;
            a[k++]=(r*299+g*587+b*114)/1000f;
            a[k++]=.65f*(r-b);
            a[k++]=.65f*(g-b);
        }
        // Beard and blonde hair must actually be visible. A white hit-flash is not evidence.
        if(gold<N/15||gold>N*3/4)return null;
        double sq=0;
        for(int axis=0;axis<3;axis++){
            double mean=0;
            for(int j=axis;j<a.length;j+=3)mean+=a[j];
            mean/=N;
            for(int j=axis;j<a.length;j+=3){
                a[j]-=(float)mean;sq+=a[j]*a[j];
            }
        }
        if(sq<1e4)return null;
        double norm=Math.sqrt(sq);
        for(int j=0;j<a.length;j++)a[j]/=norm;
        return a;
    }
}
