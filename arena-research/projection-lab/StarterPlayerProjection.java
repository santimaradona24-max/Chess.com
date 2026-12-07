/** Research-only port of the measured camera transform. Input is a registered 384×345 board crop. */
final class StarterPlayerProjection {
    static final int W=384,CROP_H=345,TV_H=854,TOP=230;
    static final double MX=1.00689756,BX=-1.569158,MY=1.085526,BY=82.638;
    private StarterPlayerProjection(){}
    static byte[] toReplay(byte[] crop) {
        byte[] out=new byte[W*TV_H*3];
        project(crop,out,0,TV_H);
        return out;
    }
    /** All plaque, descriptor and spawn-clock accesses stay in this interval. */
    static void projectThreatBand(byte[] crop,byte[] out){
        project(crop,out,365,580);
    }
    private static final int[] XL=new int[W],XR=new int[W];
    private static final double[] XF=new double[W];
    private static final int[] Y0=new int[TV_H],Y1=new int[TV_H];
    private static final double[] YF=new double[TV_H];
    static {
        for(int x=0;x<W;x++){
            double c=(x+.5)/MX-BX/MX;
            if(c<0||c>=W){ XL[x]=-1;continue; }
            double p=c-.5;int raw=(int)Math.floor(p);
            XL[x]=clamp(raw,W)*3;XR[x]=clamp(raw+1,W)*3;XF[x]=p-raw;
        }
        for(int y=0;y<TV_H;y++){
            double c=(y+.5)/MY-BY/MY-TOP;
            if(c<0||c>=CROP_H){ Y0[y]=-1;continue; }
            double p=c-.5;int raw=(int)Math.floor(p);
            Y0[y]=clamp(raw,CROP_H)*W*3;Y1[y]=clamp(raw+1,CROP_H)*W*3;YF[y]=p-raw;
        }
    }
    private static void project(byte[] crop,byte[] out,int from,int end) {
        require(crop);
        if(out==null||out.length!=W*TV_H*3)throw new IllegalArgumentException("Replay field shape");
        // The same interpolation and byte truncation, with fixed transform
        // offsets precomputed rather than dividing 82,560 times each scan.
        for(int y=from;y<end;y++) {
            int lo=Y0[y],hi=Y1[y];
            if(lo<0)continue;
            double fy=YF[y];
            for(int x=0,at=y*W*3;x<W;x++,at+=3){
                int l=XL[x],r=XR[x];
                if(l<0)continue;
                double fx=XF[x];
                for(int k=0;k<3;k++){
                    int a=crop[lo+l+k]&255,b=crop[lo+r+k]&255;
                    int c=crop[hi+l+k]&255,d=crop[hi+r+k]&255;
                    double low=a+(b-a)*fx,high=c+(d-c)*fx;
                    out[at+k]=(byte)(low+(high-low)*fy);
                }
            }
        }
    }
    static int changed(byte[] old,byte[] now,boolean right) {
        require(old);require(now);
        int left=right?249:42,end=right?340:133,count=0;
        for(int y=50;y<155;y++)for(int x=left;x<end;x++){
            int offset=(y*W+x)*3;
            int sum=0;
            for(int c=0;c<3;c++)
                sum+=Math.abs((old[offset+c]&255)-(now[offset+c]&255));
            if(sum>32)count++;
        }
        return count;
    }
    private static int clamp(int p,int length){return Math.min(length-1,Math.max(0,p));}
    private static void require(byte[] a){
        if(a==null||a.length!=W*CROP_H*3)throw new IllegalArgumentException("Registered field shape");
    }
}

