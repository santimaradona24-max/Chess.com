package org.arena.capture;

import java.io.*;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;
import org.arena.vision.ArenaAtlas;

/** Two tightly checked openings on the registered metal arena; no generic fallback. */
final class MetalTactics {
    private static final int W=384,H=806,HW=480,BOX=40*56,FEATURES=10*14*3;
    private static final int[] X={149,240,330,421};
    private final int[] clear=new int[W*H];
    private final int[] registered=new int[W*H];
    private final float[][][] portraits=new float[4][4][FEATURES];
    private final double[] barrel=new double[23*16];
    private final double barrelNorm;
    private int previousEpoch=Integer.MIN_VALUE;
    private long previousAt=-1;
    private long lastOutwardAt=-1;
    private double[] previousBody;
    MetalTactics(InputStream stream)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(stream)))){
            if(in.readInt()!=0x414d5431)throw new IOException("invalid metal tactics");
            for(int i=0;i<clear.length;i++)clear[i]=pixel(in);
            int[] crop=new int[BOX];
            for(int card=0;card<4;card++)for(int ref=0;ref<4;ref++){
                for(int i=0;i<crop.length;i++)crop[i]=pixel(in);
                if(!feature(crop,40,0,0,portraits[card][ref]))throw new IOException("flat metal portrait");
            }
            double mean=0,squares=0;
            for(int i=0;i<barrel.length;i++){barrel[i]=in.readUnsignedByte()/3.0+in.readUnsignedByte()/3.0+in.readUnsignedByte()/3.0;mean+=barrel[i];}
            mean/=barrel.length;
            for(int i=0;i<barrel.length;i++){barrel[i]-=mean;squares+=barrel[i]*barrel[i];}
            if(squares<100||in.read()!=-1)throw new IOException("bad metal model");
            barrelNorm=Math.sqrt(squares);
        }
    }
    private static int pixel(DataInputStream in)throws IOException{return in.readUnsignedByte()<<16|in.readUnsignedByte()<<8|in.readUnsignedByte();}
    private static int r(int p){return p>>>16&255;}private static int g(int p){return p>>>8&255;}private static int b(int p){return p&255;}
    private static boolean feature(int[] a,int stride,int x,int y,float[] out){
        int at=0;
        double sl=0,sr=0,sg=0,sql=0;
        for(int j=0;j<14;j++)for(int i=0;i<10;i++){
            int p=(y+1+j*4)*stride+x+1+i*4;
            int aa=a[p],ab=a[p+1],ac=a[p+stride],ad=a[p+stride+1];
            int r=r(aa)+r(ab)+r(ac)+r(ad),g=g(aa)+g(ab)+g(ac)+g(ad),b=b(aa)+b(ab)+b(ac)+b(ad);
            float l=(299*r+587*g+114*b)*.00025f,rc=(r-b)*.15f,gc=(g-b)*.15f;
            out[at++]=l;out[at++]=rc;out[at++]=gc;sl+=l;sr+=rc;sg+=gc;sql+=l*l;
        }
        if(sql-sl*sl/140<15000)return false;
        float ml=(float)(sl/140),mr=(float)(sr/140),mg=(float)(sg/140);double q=0;
        for(int i=0;i<out.length;i+=3){
            float l=out[i]-=ml,r=out[i+1]-=mr,g=out[i+2]-=mg;q+=l*l+r*r+g*g;
        }
        float inverse=(float)(1/Math.sqrt(q));
        for(int i=0;i<out.length;i++)out[i]*=inverse;
        return true;
    }
    private int card(int[] hud,int slot){
        float[] work=new float[FEATURES];
        double[] max={-1,-1,-1,-1};
        for(int dx=-2;dx<=2;dx+=2)for(int dy=-24;dy<=24;dy+=4){
            if(!feature(hud,HW,X[slot]+dx-20,50+dy,work))continue;
            for(int k=0;k<4;k++)for(float[] ref:portraits[k]){
                double dot=0;
                for(int i=0;i<FEATURES;i++)dot+=work[i]*ref[i];
                if(dot>max[k])max[k]=dot;
            }
        }
        int who=-1;double peak=-1,runner=-1;
        for(int c=0;c<4;c++){
            if(max[c]>peak){runner=peak;peak=max[c];who=c;}
            else runner=Math.max(runner,max[c]);
        }
        return peak>=.90&&peak-runner>=.083?who:-1;
    }
    static boolean selectedCard(int[] hud){
        if(hud==null||hud.length!=PlayerHud.WIDTH*PlayerHud.HEIGHT)return false;
        for(int center:X){
            int left=0,right=0;
            for(int side=0;side<2;side++){
                int start=center+(side==0?-51:30),end=center+(side==0?-30:51),best=0;
                for(int x=start;x<end;x++){
                    int count=0;
                    for(int y=24;y<126;y++){
                        int p=hud[HW*y+x];int hi=Math.max(r(p),Math.max(g(p),b(p)));
                        int lo=Math.min(r(p),Math.min(g(p),b(p)));
                        if(lo>195&&hi-lo<55)count++;
                    }
                    best=Math.max(best,count);
                }
                if(side==0)left=best;else right=best;
            }
            if(left>=50&&right>=50)return true;
        }
        return false;
    }
    private static int delta(int a,int b){
        return Math.max(Math.abs(r(a)-r(b)),Math.max(Math.abs(g(a)-g(b)),Math.abs(b(a)-b(b))));
    }
    private boolean quiet(int[] a){
        if(changed(a,107,277,373,463)>65||changed(a,280,364,372,459)>125)return false;
        int[] xs=new int[54],ys=new int[58];
        int count=0,lo=76,hi=21;
        for(int y=377;y<435;y++)for(int x=22;x<76;x++){
            int p=a[y*W+x];if(b(p)>160&&g(p)>125&&r(p)<130&&b(p)-r(p)>80&&g(p)-r(p)>55){
                count++;xs[x-22]++;ys[y-377]++;lo=Math.min(lo,x);hi=Math.max(hi,x);
            }
        }
        int x=median(xs,count)+22,y=median(ys,count)+377;
        boolean allied=count>=50&&count<=155&&hi-lo<=30;
        int threat=0,left=0;
        for(int j=366;j<480;j++)for(int i=1;i<115;i++){
            int at=j*W+i;if(delta(a[at],clear[at])<=42)continue;
            boolean near=allied&&j>=y-11&&j<Math.min(y+62,480)&&i>=x-18&&i<x+34;
            if(near){int p=a[at];if(r(p)>226&&r(p)-g(p)>103&&r(p)-b(p)>75)threat++;}
            else if(j>=372&&j<459&&i>=19&&i<98)left++;
        }
        return threat<=12&&left<=90;
    }
    private int changed(int[] rgb,int x0,int x1,int y0,int y1){
        int n=0;
        for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++){int at=y*W+x;if(delta(rgb[at],clear[at])>42)n++;}
        return n;
    }
    private static int median(int[] hist,int count){
        int q=0;
        for(int i=0;i<hist.length;i++){q+=hist[i];if(q>count/2)return i;}
        return 0;
    }
    private static double[] rightBody(int[] rgb){
        int[] xs=new int[31],ys=new int[93];int count=0;
        for(int y=246;y<339;y++)for(int x=287;x<318;x++){
            int p=rgb[y*W+x];if(r(p)>195&&g(p)>83&&b(p)<105&&r(p)-g(p)>37&&g(p)-b(p)>29){
                count++;xs[x-287]++;ys[y-246]++;
            }
        }
        return count>=120&&count<=620?new double[]{median(xs,count)+287,median(ys,count)+246}:null;
    }
    private static boolean standing(int[] rgb,boolean enemy){
        int n=0;
        for(int y=enemy?153:488;y<(enemy?163:510);y++)for(int x=enemy?62:58;x<(enemy?105:104);x++){
            int p=rgb[y*W+x];
            if(enemy?(r(p)>180&&r(p)-g(p)>66&&r(p)-b(p)>41):(b(p)>149&&g(p)-r(p)>31&&b(p)-r(p)>52))n++;
        }
        return n>=(enemy?28:34);
    }
    private boolean clearPoint(int[] rgb,int x,int y){
        int n=0;
        for(int j=y-5;j<=y+5;j++)for(int i=x-5;i<=x+5;i++){int p=j*W+i;if(delta(rgb[p],clear[p])<=34)n++;}
        return n>=85;
    }
    private static int balloonPixels(int[] rgb){
        int reds=0;
        for(int y=254;y<299;y++)for(int x=20;x<63;x++){
            int p=rgb[y*W+x];if(r(p)>169&&r(p)-g(p)>54&&r(p)-b(p)>49)reds++;
        }
        return reds;
    }
    private boolean barrelSeen(int[] rgb,int reds){
        if(reds<180)return false;
        for(int y=291;y<=332-16;y++)for(int x=16;x<=63-23;x++){
            double q=0,s=0,dot=0;int index=0;
            for(int j=0;j<16;j++)for(int i=0;i<23;i++){
                int p=rgb[(y+j)*W+x+i];double c=(r(p)+g(p)+b(p))/3.0;
                q+=c*c;s+=c;dot+=c*barrel[index++];
            }
            if(dot/(barrelNorm*Math.sqrt(Math.max(0,q-s*s/barrel.length))+.01)>=.78)return true;
        }
        return false;
    }
    CastleCoach.Advice evaluate(ArenaAtlas.Vote pose,int[] pitch,int[] hud,SpendEvidence spend,
                                int elixir,int epoch,long at,boolean fullMetalField){
        if(epoch!=previousEpoch){previousEpoch=epoch;previousBody=null;previousAt=-1;lastOutwardAt=-1;}
        if(!fullMetalField||pose==null||!"metal".equals(pose.arena)||Math.abs(pose.dx)>6||Math.abs(pose.dy)>6
                ||pitch==null||pitch.length!=W*H||at<=previousAt){
            previousBody=null;previousAt=-1;lastOutwardAt=-1;return null;
        }
        if(pose.dx!=0||pose.dy!=0){
            // Atlas offsets describe where the reference appears on this
            // screenshot. Apply the unchanged guards in reference space and
            // translate the approved tile back into actual capture coordinates.
            int x0=Math.max(0,-pose.dx), x1=Math.min(W,W-pose.dx);
            for(int y=150;y<511;y++){
                Arrays.fill(registered,y*W,y*W+x0,0);
                System.arraycopy(pitch,(y+pose.dy)*W+x0+pose.dx,registered,y*W+x0,x1-x0);
                Arrays.fill(registered,y*W+x1,(y+1)*W,0);
            }
            pitch=registered;
        }
        double[] body=rightBody(pitch);long gap=at-previousAt;
        boolean movedOutward=body!=null&&previousBody!=null&&gap<=700&&Math.abs(body[0]-previousBody[0])<=5
            &&previousBody[1]-body[1]>=Math.max(2,gap*.010)&&previousBody[1]-body[1]<=Math.max(6,gap*.050);
        boolean sameBody=body!=null&&previousBody!=null&&gap<=400
            &&Math.abs(body[0]-previousBody[0])<=3&&Math.abs(body[1]-previousBody[1])<=2;
        if(movedOutward)lastOutwardAt=at;
        else if(!sameBody)lastOutwardAt=-1;
        boolean outward=lastOutwardAt>=0&&at-lastOutwardAt<=360;
        previousBody=body;previousAt=at;
        if(hud==null||spend==null||elixir<2||elixir>10||selectedCard(hud)||!quiet(pitch))return null;
        int balloons=balloonPixels(pitch);
        if(barrelSeen(pitch,balloons)){
            if(!standing(pitch,false)||!clearPoint(pitch,57,383))return null;
            for(int s=0;s<4;s++)if(card(hud,s)==2&&spend.cost(hud,s)==2)
                return new CastleCoach.Advice(s,57+pose.dx,383+pose.dy,"Murciélagos",false,CastleCoach.Threat.SKELETON_BARREL);
            return null;
        }
        if(balloons>=100||!outward||elixir<7||!standing(pitch,true)||!clearPoint(pitch,77,244))return null;
        for(int s=0;s<4;s++)if(card(hud,s)==0&&spend.cost(hud,s)==3)
            return new CastleCoach.Advice(s,77+pose.dx,244+pose.dy,"Minero",true);
        return null;
    }
}
