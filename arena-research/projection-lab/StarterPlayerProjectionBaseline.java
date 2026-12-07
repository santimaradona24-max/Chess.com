/** Research-only port of the measured camera transform. Input is a registered 384×345 board crop. */
final class StarterPlayerProjectionBaseline {
    static final int W=384,CROP_H=345,TV_H=854,TOP=230;
    static final double MX=1.00689756,BX=-1.569158,MY=1.085526,BY=82.638;
    private StarterPlayerProjectionBaseline(){}
    static byte[] toReplay(byte[] crop) {
        byte[] out=new byte[W*TV_H*3];
        project(crop,out,0,TV_H);
        return out;
    }
    /** All plaque, descriptor and spawn-clock accesses stay in this interval. */
    static void projectThreatBand(byte[] crop,byte[] out){
        project(crop,out,365,580);
    }
    private static void project(byte[] crop,byte[] out,int from,int end) {
        require(crop);
        if(out==null||out.length!=W*TV_H*3)throw new IllegalArgumentException("Replay field shape");
        // Evaluate pixel centers, then interpolate between source pixel centers.
        for(int y=from;y<end;y++) {
            double cy=(y+.5)/MY-BY/MY-TOP;
            if(cy<0||cy>=CROP_H)continue;
            double py=cy-.5;
            int rawY=(int)Math.floor(py),y0=clamp(rawY,CROP_H),y1=clamp(rawY+1,CROP_H);
            double fy=py-rawY;
            for(int x=0;x<W;x++){
                double cx=(x+.5)/MX-BX/MX;
                if(cx<0||cx>=W)continue;
                double px=cx-.5;
                int rawX=(int)Math.floor(px),x0=clamp(rawX,W),x1=clamp(rawX+1,W);
                double fx=px-rawX;
                int at=(y*W+x)*3,low0=(y0*W+x0)*3,low1=(y0*W+x1)*3;
                int high0=(y1*W+x0)*3,high1=(y1*W+x1)*3;
                for(int k=0;k<3;k++){
                    int a=crop[low0+k]&255,b=crop[low1+k]&255;
                    int c=crop[high0+k]&255,d=crop[high1+k]&255;
                    double lo=a+(b-a)*fx,hi=c+(d-c)*fx;
                    out[at+k]=(byte)(lo+(hi-lo)*fy);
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

