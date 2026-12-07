package org.arena.capture;

import java.io.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import org.arena.capture.DeckDecision.Card;

/** Seven of the annotated in-match art classes; not a generic card recognizer. */
final class StarterDeckHand {
    private static final int W=480,H=175,PW=40,PH=56,TOP=50,C=10,R=14,K=C*R;
    private static final int[] CENTERS={149,240,330,421};
    private final float[][][] refs=new float[Card.values().length][][];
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
    Card[] read(int[] hud,SpendEvidence price){
        if(hud==null||hud.length!=W*H||price==null)return null;
        float[] f=new float[K*3];
        double[] best=new double[refs.length];
        Card[] answer=new Card[4];
        EnumSet<Card> seen=EnumSet.noneOf(Card.class);
        Card[] cards=Card.values();
        for(int slot=0;slot<4;slot++){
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
            if(winner<0||top<.91||top-runner<.12)return null;
            Card id=cards[winner];
            int observed=price.cost(hud,slot);
            if((observed>=0&&observed!=id.cost)||!seen.add(id))return null;
            answer[slot]=id;
        }
        return answer;
    }
    /**
     * Arena 10. Como read, pero una posición que no se reconoce queda en null en
     * lugar de anular toda la mano (por ejemplo Arqueras, que este banco no trae).
     * Dos posiciones con la misma carta, o un costo leído que la contradice, se
     * descartan; nunca se completa una carta por suposición.
     */
    Card[] readLoose(int[] hud,SpendEvidence price){
        if(hud==null||hud.length!=W*H||price==null)return null;
        float[] f=new float[K*3];
        double[] best=new double[refs.length];
        Card[] answer=new Card[4];
        EnumSet<Card> seen=EnumSet.noneOf(Card.class);
        Card[] cards=Card.values();
        int known=0;
        for(int slot=0;slot<4;slot++){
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
            if(winner<0||top<.91||top-runner<.12)continue;
            Card id=cards[winner];
            int observed=price.cost(hud,slot);
            if(observed>=0&&observed!=id.cost)continue;
            if(!seen.add(id))return null;
            answer[slot]=id;known++;
        }
        return known>=2?answer:null;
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
