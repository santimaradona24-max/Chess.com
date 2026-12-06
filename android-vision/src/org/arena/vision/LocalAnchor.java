package org.arena.vision;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/** Camera translation on one known scene. Never enables a game recommendation. */
public final class LocalAnchor {
    private static final int W=384,H=806,S=7,N=2*S+1,COUNT=8;
    private static final int PW=22,PH=20,K=PW*PH;
    private static final double LIMIT=.85;
    private static final int STRIDE=PW+2*S+1, ROWS=PH+2*S+1;
    private final int[] xs=new int[COUNT],ys=new int[COUNT];
    private final float[][] bank=new float[COUNT][K];
    private final double[] norms=new double[COUNT];

    public LocalAnchor(InputStream stream)throws IOException{
        DataInputStream d=new DataInputStream(stream);
        if(d.readInt()!=0x41524C31)throw new IOException("Invalid arena anchor bank");
        for(int patch=0;patch<COUNT;patch++){
            int x=xs[patch]=d.readUnsignedShort(),y=ys[patch]=d.readUnsignedShort();
            if(x<S||y<S||x+PW+S>W||y+PH+S>H)throw new IOException("Bank outside frame");
            float sum=0;
            for(int i=0;i<K;i++)sum+=(bank[patch][i]=d.readUnsignedByte());
            float mean=sum/K;
            double ss=0;
            for(int i=0;i<K;i++){
                float adjusted=(bank[patch][i]-=mean);ss+=adjusted*adjusted;
            }
            if(ss<64*K)throw new IOException("Flat bank");
            norms[patch]=Math.sqrt(ss);
        }
        if(d.read()!=-1)throw new IOException("Bank trailing data");
    }
    public int[] register(int[] rgb){
        if(rgb==null||rgb.length!=W*H)return null;
        byte[][] lum=new byte[COUNT][(STRIDE-1)*(ROWS-1)];
        int[][] integral=new int[COUNT][STRIDE*ROWS],squares=new int[COUNT][STRIDE*ROWS];
        // Sum and squared sum of any candidate window are then exact O(1) queries.
        for(int p=0;p<COUNT;p++){
            int[] s=integral[p],q=squares[p];
            byte[] pixels=lum[p];
            for(int y=0;y<ROWS-1;y++){
                int run=0,runSquared=0;
                for(int x=0;x<STRIDE-1;x++){
                    int c=rgb[(ys[p]-S+y)*W+xs[p]-S+x];
                    int r=(c>>16)&255,g=(c>>8)&255,b=c&255;
                    int v=(r*299+g*587+b*114+500)/1000,i=(y+1)*STRIDE+x+1;
                    pixels[y*(STRIDE-1)+x]=(byte)v;
                    run+=v;runSquared+=v*v;
                    s[i]=s[i-STRIDE]+run;q[i]=q[i-STRIDE]+runSquared;
                }
            }
        }
        int best=-1;
        int[] ballots=new int[N*N];
        double[] merit=new double[N*N];
        for(int pos=0;pos<N*N;pos++){
            int dx=pos%N-S,dy=pos/N-S;
            for(int p=0;p<COUNT-1;p++){
                double confidence=correlation(lum[p],integral[p],squares[p],p,dx,dy);
                if(confidence>=LIMIT){ballots[pos]++;merit[pos]+=1+confidence-LIMIT;}
                // Even if every remaining patch agrees, this offset cannot win.
                if(ballots[pos]+(COUNT-2-p)<4)break;
            }
            if(ballots[pos]>=4&&(best<0||merit[pos]>merit[best]))best=pos;
        }
        if(best<0)return null;
        int bx=best%N,by=best/N;
        for(int pos=0;pos<N*N;pos++){
            int dx=pos%N-bx,dy=pos/N-by;
            if(ballots[pos]>=4&&dx*dx+dy*dy>9&&merit[pos]>=merit[best]-.20)return null;
        }
        int independent=COUNT-1;
        if(correlation(lum[independent],integral[independent],squares[independent],independent,bx-S,by-S)<LIMIT)
            return null;
        return new int[]{bx-S,by-S};
    }
    private static int window(int[] integral,int x,int y){
        int start=y*STRIDE+x,bottom=start+PH*STRIDE;
        return integral[bottom+PW]-integral[bottom]-integral[start+PW]+integral[start];
    }
    private double correlation(byte[] pixels,int[] integral,int[] squares,int p,int dx,int dy){
        int x=dx+S,y=dy+S,k=0;
        float[] reference=bank[p];
        double dot=0;
        for(int j=0;j<PH;j++){
            int start=(y+j)*(STRIDE-1)+x,end=start+PW;
            for(int i=start;i<end;i++)dot+=(pixels[i]&255)*reference[k++];
        }
        double sum=window(integral,x,y),ss=window(squares,x,y);
        return dot/(norms[p]*Math.sqrt(Math.max(1.,ss-sum*sum/K)));
    }
}
