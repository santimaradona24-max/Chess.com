package org.arena.capture;

import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import org.arena.capture.DeckDecision.Card;

/** Seven of the annotated in-match art classes; not a generic card recognizer. */
final class StarterDeckHand {
    private static final int W=480,H=175,PW=40,PH=56,TOP=50,C=10,R=14,K=C*R;
    private static final int[] CENTERS={149,240,330,421};
    private static final Card[] CARDS=Card.values();
    private final float[][][] refs=new float[CARDS.length][][];
    StarterDeckHand(InputStream stream)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(stream)))){
            if(in.readInt()!=0x41524831)throw new IOException("unknown starter hand bank");
            int cards=in.readUnsignedByte();if(cards<4||cards>refs.length)throw new IOException("invalid card count");
            int[] patch=new int[PW*PH];
            for(int r=0;r<cards;r++){
                int card=in.readUnsignedByte(),count=in.readUnsignedByte();
                if(card>=refs.length||refs[card]!=null||count<1||count>8)throw new IOException("invalid references");
                refs[card]=new float[count][3*K];
                for(int s=0;s<count;s++){
                    for(int i=0;i<patch.length;i++)patch[i]=in.readUnsignedByte()<<16|in.readUnsignedByte()<<8|in.readUnsignedByte();
                    if(!feature(patch,PW,0,0,refs[card][s]))throw new IOException("flat art");
                }
            }
            if(in.read()!=-1)throw new IOException("extra hand bank data");
        }
    }
    Card[] read(int[] hud,SpendEvidence price){return read(hud,price,true);}
    Card[] readLoose(int[] hud,SpendEvidence price){return read(hud,price,false);}
    /** A rejection-only read for a marker's own slot. A blank or a price
     * mismatch is not evidence of a replacement card. */
    Card confirmedSlot(int[] hud,int slot,int visibleCost){
        if(hud==null||hud.length!=W*H||slot<0||slot>=4||visibleCost<1)return null;
        Card art=slotArt(hud,slot,new float[K*3],new double[refs.length]);
        return art!=null&&art.cost==visibleCost?art:null;
    }
    static final class Snapshot {
        final Card[] strict,loose,independent;
        final int[] printed;
        Snapshot(Card[] strict,Card[] loose,Card[] independent,int[] printed){
            this.strict=strict;this.loose=loose;this.independent=independent;this.printed=printed;
        }
    }
    /** One art scan and one digit scan per slot when all three receipts are requested. */
    Snapshot observeBoth(int[] hud,SpendEvidence price) {
        if(hud==null||hud.length!=W*H||price==null)return null;
        float[] f=new float[K*3];
        double[] best=new double[refs.length];
        Card[] visual=new Card[4],independent=new Card[4];
        int[] costs=new int[4];
        for(int slot=0;slot<4;slot++){
            Card c=slotArt(hud,slot,f,best);
            costs[slot]=price.cost(hud,slot);
            visual[slot]=c;
            if(c!=null&&costs[slot]==c.cost)independent[slot]=c;
        }
        return new Snapshot(HandEvidence.settle(visual,costs,true),
            HandEvidence.settle(visual,costs,false),independent,costs);
    }
    private Card[] read(int[] hud,SpendEvidence price,boolean strict){
        if(hud==null||hud.length!=W*H||price==null)return null;
        float[] f=new float[K*3];
        double[] best=new double[refs.length];
        Card[] visual=new Card[4];
        int[] costs={-1,-1,-1,-1};
        for(int slot=0;slot<4;slot++){
            visual[slot]=slotArt(hud,slot,f,best);
            if(visual[slot]!=null)costs[slot]=price.cost(hud,slot);
        }
        return HandEvidence.settle(visual,costs,strict);
    }
    private Card slotArt(int[] hud,int slot,float[] f,double[] best){
        Arrays.fill(best,-1);
        for(int dx=-2;dx<=2;dx+=2)for(int dy=-24;dy<=24;dy+=4){
            if(!feature(hud,W,CENTERS[slot]-20+dx,TOP+dy,f))continue;
            for(int k=0;k<refs.length;k++)if(refs[k]!=null)for(float[] ref:refs[k]){
                double sum=0.;for(int m=0;m<f.length;m++)sum+=f[m]*ref[m];
                if(sum>best[k])best[k]=sum;
            }
        }
        int winner=-1;double top=-1,runner=-1;
        for(int k=0;k<refs.length;k++){
            if(best[k]>top){runner=top;top=best[k];winner=k;}
            else if(best[k]>runner)runner=best[k];
        }
        return winner<0||top<.91||top-runner<.12?null:CARDS[winner];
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

