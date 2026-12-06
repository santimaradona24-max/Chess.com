package org.arena.capture;

import java.io.*;
import java.util.Arrays;

/** Compact four-card classifier for the supported defense. Unrecognized is always no advice. */
final class CastleQuickHand {
    private static final int W=480,H=175,PW=40,PH=56,TOP=50;
    private static final int C=10,R=14,K=C*R;
    private static final int[] XC={149,240,330,421};
    private final String[] names;
    private final int positiveIndex;
    private final float[][][] refs;
    CastleQuickHand(InputStream src)throws IOException{
        this(src,new String[]{"I","K","E","Y"},2);
    }
    CastleQuickHand(InputStream src,String[] names,int positiveIndex)throws IOException{
        if(names.length!=4||positiveIndex<0||positiveIndex>=4)throw new IllegalArgumentException();
        this.names=names.clone();this.positiveIndex=positiveIndex;
        DataInputStream in=new DataInputStream(new BufferedInputStream(src));
        if(in.readInt()!=0x43514831)throw new IOException("not a Castle quick-hand bank");
        int count=in.readUnsignedByte();
        if(count<3||count>12)throw new IOException("invalid Castle references");
        refs=new float[names.length][count][];
        int[] px=new int[PW*PH];
        for(int round=0;round<count;round++)for(int card=0;card<4;card++){
            for(int j=0;j<px.length;j++)px[j]=(in.readUnsignedByte()<<16)|(in.readUnsignedByte()<<8)|in.readUnsignedByte();
            refs[card][round]=new float[K*3];
            if(!feature(px,PW,0,0,refs[card][round]))throw new IOException("flat card reference");
        }
        if(in.read()!=-1)throw new IOException("trailing Castle reference data");
    }
    String[] observe(int[] hud){
        return observe(hud,null);
    }
    String[] observe(int[] hud,int[] uniqueVerifiedWizard){
        if(uniqueVerifiedWizard!=null)uniqueVerifiedWizard[0]=-1;
        if(hud==null||hud.length!=W*H)return null;
        String[] hand={"?","?","?","?","?"};
        float[] f=new float[K*3];
        double[] maxima=new double[4];
        int wizardCount=0, strongWizard=-1;
        for(int slot=0;slot<4;slot++){
            Arrays.fill(maxima,-1.);
            for(int dx=-2;dx<=2;dx+=2)for(int dy=-24;dy<=24;dy+=4){
                if(!feature(hud,W,XC[slot]-20+dx,TOP+dy,f))continue;
                for(int c=0;c<4;c++)for(float[] ref:refs[c]){
                    double sum=0.;
                    for(int i=0;i<f.length;i++)sum+=f[i]*ref[i];
                    if(sum>maxima[c])maxima[c]=sum;
                }
            }
            int choice=-1;double peak=-1,runner=-1;
            for(int c=0;c<maxima.length;c++){
                double value=maxima[c];
                if(value>peak){runner=peak;peak=value;choice=c;}
                else runner=Math.max(runner,value);
            }
            if(choice>=0&&peak>=.87&&peak-runner>=.073){
                hand[slot+1]=names[choice];
                if(choice==positiveIndex){
                    wizardCount++;
                    if(peak>=.93&&peak-runner>=.11)strongWizard=slot;
                }
            }
        }
        if(uniqueVerifiedWizard!=null&&wizardCount==1)uniqueVerifiedWizard[0]=strongWizard;
        return hand;
    }
    private static boolean feature(int[] rgb,int stride,int left,int top,float[] out){
        int k=0;
        double lsum=0,rsum=0,gsum=0,variance=0;
        for(int y=0;y<R;y++)for(int x=0;x<C;x++){
            int i=(top+y*4+1)*stride+left+x*4+1;
            int p0=rgb[i],p1=rgb[i+1],p2=rgb[i+stride],p3=rgb[i+stride+1];
            int r=((p0>>16)&255)+((p1>>16)&255)+((p2>>16)&255)+((p3>>16)&255);
            int g=((p0>>8)&255)+((p1>>8)&255)+((p2>>8)&255)+((p3>>8)&255);
            int b=(p0&255)+(p1&255)+(p2&255)+(p3&255);
            float l=(r*299+g*587+b*114)/4000f,red=(r-b)*.15f,green=(g-b)*.15f;
            out[k++]=l;out[k++]=red;out[k++]=green;
            lsum+=l;rsum+=red;gsum+=green;variance+=l*l;
        }
        if(variance-lsum*lsum/K<15000)return false;
        float lm=(float)(lsum/K),rm=(float)(rsum/K),gm=(float)(gsum/K);
        double norm=0;
        for(int i=0;i<out.length;i+=3){
            float l=(out[i]-=lm),red=(out[i+1]-=rm),green=(out[i+2]-=gm);
            norm+=l*l+red*red+green*green;
        }
        float scale=(float)(1/Math.sqrt(norm));
        for(int i=0;i<out.length;i++)out[i]*=scale;
        return true;
    }
}
