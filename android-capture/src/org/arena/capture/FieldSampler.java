package org.arena.capture;

import java.nio.ByteBuffer;
import java.util.Arrays;

/** Area-aware linear resampling of the ground plane; matches the frozen replay's smoothing. */
final class FieldSampler {
    private static final int W=384,H=806,Q=4096;
    private Axis horizontal,vertical;
    private int[] rows;
    private static final class Axis {
        final int size;
        final int[][] weights;
        final int[] left;
        Axis(int size,int target){
            this.size=size;weights=new int[target][];left=new int[target];
            double step=size/(double)target,r=Math.max(1.,step);
            for(int i=0;i<target;i++){
                double center=(i+.5)*step-.5;
                int first=Math.max(0,(int)Math.floor(center-r+1.));
                int last=Math.min(size-1,(int)Math.ceil(center+r-1.));
                // Preserve border behavior: normalize using only pixels inside the crop.
                first=Math.min(first,last);
                left[i]=first;
                double[] raw=new double[last-first+1];
                double total=0;
                for(int j=first;j<=last;j++){
                    double value=Math.max(0.,1-Math.abs(j-center)/r);
                    raw[j-first]=value;total+=value;
                }
                if(total<=0){
                    left[i]=Math.max(0,Math.min(size-1,(int)Math.round(center)));
                    weights[i]=new int[]{Q};
                    continue;
                }
                int[] result=new int[raw.length];
                int rounded=0,dominant=0;
                for(int q=0;q<raw.length;q++){
                    result[q]=(int)Math.round(raw[q]/total*Q);rounded+=result[q];
                    if(raw[q]>raw[dominant])dominant=q;
                }
                result[dominant]+=Q-rounded;
                weights[i]=result;
            }
        }
    }
    boolean sample(ByteBuffer raw,int frameW,int frameH,int stride,int pixel,PlayerHud.Viewport v,int[] target){
        return sample(raw,frameW,frameH,stride,pixel,v,target,0,H);
    }
    boolean sample(ByteBuffer raw,int frameW,int frameH,int stride,int pixel,PlayerHud.Viewport v,int[] target,
                   int firstRenderRow,int endRenderRow){
        if(firstRenderRow<0||firstRenderRow>=endRenderRow||endRenderRow>H)return false;
        if(raw==null||v==null||target==null||target.length!=W*H||frameW<=0||frameH<=0||pixel<3
                ||stride<(long)frameW*pixel||v.x<0||v.y<0||v.w<220||v.h<=0||v.w>1000||v.h>2200
                ||(long)v.x+v.w>frameW||(long)v.y+v.h>frameH)return false;
        int base=raw.position();
        if(base+(long)(frameH-1)*stride+(long)(frameW-1)*pixel+2>=raw.limit())return false;
        if(horizontal==null||horizontal.size!=v.w)horizontal=new Axis(v.w,W);
        if(vertical==null||vertical.size!=v.h)vertical=new Axis(v.h,H);
        if(rows==null||rows.length!=v.h*W)rows=new int[v.h*W];
        byte[] pixels=raw.hasArray()?raw.array():null;
        int arrayBase=pixels==null?0:raw.arrayOffset();
        int sourceStart=vertical.left[firstRenderRow],lastY=endRenderRow-1;
        int sourceEnd=vertical.left[lastY]+vertical.weights[lastY].length;
        for(int y=sourceStart;y<sourceEnd;y++){
            int row=base+(v.y+y)*stride+v.x*pixel,output=y*W;
            for(int x=0;x<W;x++){
                int i=row+horizontal.left[x]*pixel,r=0,g=0,b=0;
                if(pixels==null){
                    for(int weight:horizontal.weights[x]){
                        r+=(raw.get(i)&255)*weight;g+=(raw.get(i+1)&255)*weight;b+=(raw.get(i+2)&255)*weight;
                        i+=pixel;
                    }
                }else{
                    i+=arrayBase;
                    for(int weight:horizontal.weights[x]){
                        r+=(pixels[i]&255)*weight;g+=(pixels[i+1]&255)*weight;b+=(pixels[i+2]&255)*weight;
                        i+=pixel;
                    }
                }
                rows[output+x]=pack(r,g,b);
            }
        }
        Arrays.fill(target,0,firstRenderRow*W,0);
        Arrays.fill(target,endRenderRow*W,target.length,0);
        for(int y=firstRenderRow;y<endRenderRow;y++){
            int i=vertical.left[y]*W;
            int[] weights=vertical.weights[y];
            for(int x=0;x<W;x++){
                int offset=i+x,r=0,g=0,b=0;
                for(int weight:weights){
                    int c=rows[offset];r+=((c>>16)&255)*weight;g+=((c>>8)&255)*weight;b+=(c&255)*weight;
                    offset+=W;
                }
                target[y*W+x]=pack(r,g,b);
            }
        }
        return true;
    }
    private static int pack(int r,int g,int b){
        return (((r+Q/2)/Q)<<16)|(((g+Q/2)/Q)<<8)|((b+Q/2)/Q);
    }
}
