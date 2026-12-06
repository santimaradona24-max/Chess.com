package org.arena.vision;
import java.util.Arrays;

/** Partial 384x806 field landmarks; never an exact placement or legality verdict. */
public final class FieldCheck {
    private static final int W=384,H=806;
    public static int[] landmarks(int[] rgb){
        if(rgb==null||rgb.length!=W*H)return null;
        int clock=0;
        for(int y=32;y<76;y++)for(int x=310;x<382;x++){
            int c=rgb[y*W+x], r=(c>>16)&255,g=(c>>8)&255,b=c&255;
            int lo=Math.min(r,Math.min(g,b)),hi=Math.max(r,Math.max(g,b));
            if(lo>212&&hi-lo<44)clock++;
        }
        if(clock<100)return null;
        int[] edges={0,128,255,382};
        for(int s=0;s<3;s++){
            int blue=0;
            for(int y=694;y<793;y++)for(int x=edges[s];x<edges[s+1];x++){
                int c=rgb[y*W+x],r=(c>>16)&255,g=(c>>8)&255,b=c&255;
                if(b>70&&b-r>27&&b-g>10)blue++;
            }
            if(blue<.15*99*(edges[s+1]-edges[s]))return null;
        }
        double[] scores=new double[95],q=new double[136];
        double[] prefix=new double[W*(H+1)];
        for(int y=286;y<419;y++)for(int x=0;x<W;x++){
            int c=rgb[y*W+x],r=(c>>16)&255,g=(c>>8)&255,b=c&255;
            prefix[(y+1)*W+x]=prefix[y*W+x]+.299*r+.587*g+.114*b;
        }
        int best=-1;
        for(int y=305;y<400;y++){
            for(int x=124;x<260;x++){
                double bar=avg(prefix,x,y-3,y+4);
                q[x-124]=Math.min(avg(prefix,x,y-18,y-12)-bar,avg(prefix,x,y+12,y+18)-bar);
            }
            Arrays.sort(q);
            double k=.36*(q.length-1);int i=(int)k;
            scores[y-305]=q[i]+(k-i)*(q[i+1]-q[i]);
            if(best<0||scores[y-305]>=scores[best-305])best=y;
        }
        double top=scores[best-305],runner=-Double.MAX_VALUE;
        for(int y=305;y<400;y++)if(Math.abs(y-best)>9)runner=Math.max(runner,scores[y-305]);
        if(top<22||top-runner<12)return null;
        for(int x=124;x<260;x++)q[x-124]=avg(prefix,x,best-3,best+4);
        Arrays.sort(q);
        double ref=(q[67]+q[68])*.5;
        int left=crossing(prefix,best,48,113,ref),right=crossing(prefix,best,269,336,ref);
        if(left<0||right<0||Math.abs(left+right-383)>10||right-left<190||right-left>240)return null;
        return new int[]{best,left,right};
    }
    private static double avg(double[] p,int x,int lo,int hi){return(p[hi*W+x]-p[lo*W+x])/(hi-lo);}
    private static int crossing(double[] p,int best,int lo,int hi,double ref){
        int n=hi-lo;
        double[] contrast=new double[n];
        boolean[] m=new boolean[n];
        for(int i=0;i<n;i++)contrast[i]=avg(p,lo+i,best-3,best+4)-ref;
        for(int i=0;i<n;i++){
            double score=0;
            for(int j=Math.max(0,i-3);j<=Math.min(i+3,n-1);j++)score+=contrast[j];
            m[i]=score/7>18;
        }
        int previous=-10;
        for(int i=0;i<n;i++)if(m[i]){
            if(i-previous<=5)for(int j=previous;j<i;j++)m[j]=true;
            previous=i;
        }
        int bestStart=-1,bestEnd=-1,width=0;
        for(int start=0;start<n;){
            if(!m[start]){start++;continue;}
            int end=start+1;while(end<n&&m[end])end++;
            int len=end-start;
            if(start>0&&end<n&&len>=22&&len<=46&&len>=width){bestStart=start;bestEnd=end;width=len;}
            start=end;
        }
        if(bestStart<0)return -1;
        int bright=0;for(int i=bestStart;i<bestEnd;i++)if(contrast[i]>26)bright++;
        return bright<12?-1:lo+(bestStart+bestEnd-1)/2;
    }
}
