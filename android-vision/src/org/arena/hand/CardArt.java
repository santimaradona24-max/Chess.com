package org.arena.hand;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Recognize art on a calibrated 480x175 player HUD. Does not certify value or layout. */
public final class CardArt {
    private static final int W=480,H=175,C=14,R=18;
    private static final int[][] BOX={{29,129,60,158},{121,52,156,105},{212,52,247,105},
        {302,52,337,105},{393,52,428,105}};
    private final Map<String,List<float[]>> next=new LinkedHashMap<>(), hand=new LinkedHashMap<>();
    public void add(int[] rgb,String[] labeled){add(rgb,labeled,false);}
    public void add(int[] rgb,String[] labeled,boolean crossCrop){
        if(rgb.length!=W*H||labeled.length!=5)throw new IllegalArgumentException();
        int[] gray=gray(rgb);
        for(int i=0;i<5;i++)if(!labeled[i].equals("?")){
            Map<String,List<float[]>> set=i==0?next:hand;
            set.computeIfAbsent(labeled[i],k->new ArrayList<>()).add(feature(gray,BOX[i],0,0));
            if(i==0)hand.computeIfAbsent(labeled[i],k->new ArrayList<>()).add(feature(gray,new int[]{32,129,50,151},0,0));
            if(crossCrop&&i>0){
                int x=BOX[i][0]-13;
                for(int dy:new int[]{-7,0,7})
                    next.computeIfAbsent(labeled[i],k->new ArrayList<>()).add(
                        feature(gray,new int[]{x+10,47,x+74,111},0,dy));
            }
        }
    }
    public String[] read(int[] rgb){
        if(rgb.length!=W*H)throw new IllegalArgumentException();
        int[] g=gray(rgb);
        String[] found={"?","?","?","?","?"};
        for(int i=0;i<5;i++){
            if(i==0&&countdown(rgb))continue;
            Map<String,List<float[]>> stats=i==0?next:hand;
            Map<String,Double> maxima=new LinkedHashMap<>();
            for(int dx=-2;dx<=2;dx+=2)for(int dy=-24;dy<=24;dy+=4){
                float[] f=feature(g,BOX[i],dx,dy);
                for(Map.Entry<String,List<float[]>> entry:stats.entrySet()){
                    double top=maxima.containsKey(entry.getKey())?maxima.get(entry.getKey()):-1.;
                    for(float[] ref:entry.getValue()){
                        double d=0;
                        for(int j=0;j<f.length;j++)d+=f[j]*ref[j];
                        if(d>top)top=d;
                    }
                    maxima.put(entry.getKey(),top);
                }
            }
            double best=-1,runner=-1;String card="?";
            for(Map.Entry<String,Double> e:maxima.entrySet()){
                double s=e.getValue();
                if(s>best){runner=best;best=s;card=e.getKey();}else if(s>runner)runner=s;
            }
            if(maxima.size()>=2&&best>=.78&&best-runner>=.085)found[i]=card;
        }
        return found;
    }
    private static boolean countdown(int[] rgb){
        int left=64,right=-1,wide=0;
        int[] cols=new int[64];
        for(int y=143;y<174;y++){
            int row=0;
            for(int x=13;x<77;x++){
                int p=rgb[y*W+x],a=(p>>16)&255,b=(p>>8)&255,c=p&255;
                int low=Math.min(a,Math.min(b,c)),high=Math.max(a,Math.max(b,c));
                if(low>210&&high-low<35){row++;cols[x-13]++;}
            }
            if(row>=15)wide++;
        }
        for(int i=0;i<cols.length;i++)if(cols[i]>=2){left=Math.min(left,i);right=i;}
        return wide>=11&&right-left>=43;
    }
    private static int[] gray(int[] rgb){
        int[] out=new int[rgb.length];
        for(int i=0;i<out.length;i++){
            int p=rgb[i];
            out[i]=(((p>>16)&255)*299+((p>>8)&255)*587+(p&255)*114+500)/1000;
        }
        return out;
    }
    private static float[] feature(int[] gray,int[] b,int dx,int dy){
        float[] n=new float[C*R];
        int left=b[0]+dx,top=b[1]+dy,ww=b[2]-b[0],hh=b[3]-b[1];
        double sx=ww/(double)C,sy=hh/(double)R,total=0,squares=0;
        for(int y=0;y<R;y++)for(int x=0;x<C;x++){
            double midX=(x+.5)*sx,midY=(y+.5)*sy,sum=0,weight=0;
            for(int j=Math.max(0,(int)(midY-sy));j<Math.min(hh,(int)(midY+sy+1));j++){
                int yy=top+j;
                double wy=Math.max(0,1-Math.abs(j+.5-midY)/sy);
                for(int i=Math.max(0,(int)(midX-sx));i<Math.min(ww,(int)(midX+sx+1));i++){
                    double w=wy*Math.max(0,1-Math.abs(i+.5-midX)/sx);
                    int xx=left+i,p=yy>=0&&yy<H&&xx>=0&&xx<W?gray[yy*W+xx]:0;
                    sum+=p*w;weight+=w;
                }
            }
            int value=(int)Math.round(sum/weight);
            n[y*C+x]=value;total+=value;squares+=value*value;
        }
        float[] sorted=n.clone();Arrays.sort(sorted);
        double mid=(sorted[125]+sorted[126])*.5;
        double std=Math.max(6,Math.sqrt(Math.max(0,(squares-total*total/n.length)/n.length)));
        for(int i=0;i<n.length;i++)n[i]=(float)Math.min(2,Math.max(-2,(n[i]-mid)/std));
        float[] f=new float[C*R+(C-1)*R+C*(R-1)];
        System.arraycopy(n,0,f,0,n.length);
        int k=n.length;
        for(int y=0;y<R;y++)for(int x=0;x<C-1;x++)f[k++]=.6f*(n[y*C+x+1]-n[y*C+x]);
        for(int y=0;y<R-1;y++)for(int x=0;x<C;x++)f[k++]=.6f*(n[(y+1)*C+x]-n[y*C+x]);
        double mean=0,ss=0;
        for(float v:f)mean+=v;
        mean/=f.length;
        for(int i=0;i<f.length;i++){f[i]-=(float)mean;ss+=f[i]*f[i];}
        if(ss<=25)Arrays.fill(f,0);
        else{
            float norm=(float)Math.sqrt(ss);
            for(int i=0;i<f.length;i++)f[i]/=norm;
        }
        return f;
    }
}
