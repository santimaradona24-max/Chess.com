package org.arena.vision;

import java.io.*;
import java.util.*;

public final class AtlasSpeedParity {
    /** Reference implementation with direct per-candidate window statistics. */
    private static final class Reference {
        static final int W=384,PW=22,PH=20,K=PW*PH,S=7,N=15;
        final int[] xs=new int[8],ys=new int[8];
        final float[][] learned=new float[8][K];
        final double[] norm=new double[8];
        Reference(InputStream bytes)throws IOException{
            DataInputStream d=new DataInputStream(bytes);
            if(d.readInt()!=0x41524C31)throw new IOException();
            for(int p=0;p<8;p++){
                xs[p]=d.readUnsignedShort();ys[p]=d.readUnsignedShort();
                float s=0;for(int i=0;i<K;i++)s+=(learned[p][i]=d.readUnsignedByte());
                float mean=s/K;double square=0;
                for(int i=0;i<K;i++){float v=(learned[p][i]-=mean);square+=v*v;}
                norm[p]=Math.sqrt(square);
            }
        }
        int[] read(int[] rgb){
            byte[] l=new byte[384*806];
            for(int p=0;p<8;p++)for(int y=ys[p]-7;y<ys[p]+PH+7;y++)for(int x=xs[p]-7;x<xs[p]+PW+7;x++){
                int v=rgb[y*W+x],r=(v>>16)&255,g=(v>>8)&255,b=v&255;
                l[y*W+x]=(byte)((299*r+587*g+114*b+500)/1000);
            }
            int best=-1;int[] count=new int[225];double[] rank=new double[225];
            for(int i=0;i<225;i++){
                for(int p=0;p<7;p++){
                    double v=score(l,p,i%N-S,i/N-S);
                    if(v>=.85){count[i]++;rank[i]+=1+v-.85;}
                }
                if(count[i]>=4&&(best<0||rank[i]>rank[best]))best=i;
            }
            if(best<0)return null;
            int x=best%N,y=best/N;
            for(int i=0;i<225;i++){
                int dx=i%N-x,dy=i/N-y;
                if(count[i]>=4&&dx*dx+dy*dy>9&&rank[i]>=rank[best]-.20)return null;
            }
            return score(l,7,x-S,y-S)<.85?null:new int[]{x-S,y-S};
        }
        double score(byte[] l,int p,int dx,int dy){
            double dot=0,ss=0,sum=0;int k=0;
            for(int j=0;j<PH;j++){
                int offset=(ys[p]+dy+j)*W+xs[p]+dx;
                for(int i=0;i<PW;i++){
                    int c=l[offset+i]&255;dot+=c*learned[p][k++];ss+=c*c;sum+=c;
                }
            }
            return dot/(norm[p]*Math.sqrt(Math.max(1.,ss-sum*sum/K)));
        }
    }
    public static void main(String[] args)throws Exception{
        String[] names={"castle","dungeon","metal"};
        LocalAnchor[] fast=new LocalAnchor[3];Reference[] slow=new Reference[3];
        for(int i=0;i<3;i++){
            try(InputStream f=new FileInputStream(args[0]+"/"+names[i]+".bin")){fast[i]=new LocalAnchor(f);}
            try(InputStream f=new FileInputStream(args[0]+"/"+names[i]+".bin")){slow[i]=new Reference(f);}
        }
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        int n=in.readInt(),positive=0;
        int[] frame=new int[384*806];
        byte[] bytes=new byte[frame.length*3];
        long ta=0,tb=0;
        for(int r=0;r<n;r++){
            in.readFully(bytes);
            for(int i=0,j=0;i<frame.length;i++,j+=3)frame[i]=(bytes[j]&255)<<16|(bytes[j+1]&255)<<8|bytes[j+2]&255;
            for(int i=0;i<3;i++){
                long begin=System.nanoTime();int[] old=slow[i].read(frame);
                long midpoint=System.nanoTime();int[] updated=fast[i].register(frame);
                long end=System.nanoTime();
                if(r>=8){ta+=midpoint-begin;tb+=end-midpoint;}
                if(!Arrays.equals(old,updated))
                    throw new AssertionError("Parity break "+r+" "+names[i]+" "+Arrays.toString(old)+" vs "+Arrays.toString(updated));
                if(updated!=null)positive++;
            }
        }
        System.out.printf(Locale.US,"%d exact comparisons on %d frames, %d accepted; host mean %.2f -> %.2f ms/profile\n",
            n*3,n,positive,ta/(3e6*(n-8)),tb/(3e6*(n-8)));
        if(positive<25||n<70)throw new AssertionError("Incomplete evaluation");
    }
}
