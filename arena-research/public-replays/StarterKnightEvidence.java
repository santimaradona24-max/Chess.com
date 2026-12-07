import java.io.*;
import java.util.*;

/** Research JVM only. Coordinates are 384x854 replay pixels, never touch or Android output. */
public final class StarterKnightEvidence {
    static final int W=384,H=854,FEATURES=360;
    record Box(int left,int top,int right,int bottom,int count) {
        int w(){return right-left+1;}
        int h(){return bottom-top+1;}
    }
    record Plaque(int x,int y) {}
    record Detection(int x,int y,double positive,double negative,boolean clock) {
        boolean knight(){return positive>=.78&&positive-negative>=.08;}
        boolean clear(){return knight()&&!clock;}
    }
    record Pair(Detection now,Detection before) {}
    private record Weighted(int[] source,double[] weight) {}
    final byte[] rgb;
    StarterKnightEvidence(byte[] rgb){
        if(rgb.length!=W*H*3)throw new IllegalArgumentException("Frame size");
        this.rgb=rgb;
    }
    private int c(int x,int y,int k){return rgb[(y*W+x)*3+k]&255;}
    private interface Mask {boolean red(int r,int g,int b);}
    private List<Box> components(int x0,int y0,int width,int height,Mask rule) {
        byte[] pending=new byte[width*height];
        int[] fifo=new int[pending.length];
        for(int y=0;y<height;y++) for(int x=0;x<width;x++) {
            int r=c(x+x0,y+y0,0),g=c(x+x0,y+y0,1),b=c(x+x0,y+y0,2);
            if(rule.red(r,g,b)) pending[y*width+x]=1;
        }
        List<Box> out=new ArrayList<>();
        for(int i=0;i<pending.length;i++) {
            if(pending[i]==0)continue;
            int end=1,minx=width,miny=height,maxx=-1,maxy=-1;
            fifo[0]=i;pending[i]=0;
            for(int j=0;j<end;j++) {
                int k=fifo[j], x=k%width,y=k/width;
                minx=Math.min(minx,x);miny=Math.min(miny,y);
                maxx=Math.max(maxx,x);maxy=Math.max(maxy,y);
                if(x>0&&pending[k-1]!=0){pending[k-1]=0;fifo[end++]=k-1;}
                if(x<width-1&&pending[k+1]!=0){pending[k+1]=0;fifo[end++]=k+1;}
                if(y>0&&pending[k-width]!=0){pending[k-width]=0;fifo[end++]=k-width;}
                if(y<height-1&&pending[k+width]!=0){pending[k+width]=0;fifo[end++]=k+width;}
            }
            out.add(new Box(x0+minx,y0+miny,x0+maxx,y0+maxy,end));
        }
        return out;
    }
    List<Plaque> badges() {
        List<Plaque> out=new ArrayList<>();
        for(Box box:components(31,365,322,168,(r,g,b)->r>115&&g<72&&r-g>70&&b>15&&b<125&&r-b>53)) {
            if(box.count<28||box.count>265||box.w()<7||box.w()>20||box.h()<7||box.h()>22||
                    box.count*100<box.w()*box.h()*35)continue;
            int x=(box.left+box.right)/2,y=(box.top+box.bottom)/2;
            if(!((x>=33&&x<=140)||(x>=244&&x<=350)))continue;
            int white=0;
            for(int yy=box.top+1;yy<box.bottom;yy++) for(int xx=box.left+1;xx<box.right;xx++){
                int r=c(xx,yy,0),g=c(xx,yy,1),b=c(xx,yy,2);
                int min=Math.min(r,Math.min(g,b)),max=Math.max(r,Math.max(g,b));
                if(min>156&&max-min<63)white++;
            }
            if(white>=3&&white<=63)out.add(new Plaque(x,y));
        }
        return out;
    }
    boolean clock(int x,int y) {
        for(Box box:components(x-19,y+12,39,36,(r,g,b)->r>170&&g<119&&r-g>85&&b<90)) {
            int w=box.w(),h=box.h();
            if(box.count>=120&&w>=14&&w<=29&&h>=13&&h<=27&&w>=.7*h&&w<=1.4*h&&
               Math.abs((box.left+box.right)*.5-x)<=11&&box.count>=.48*w*h) return true;
        }
        return false;
    }
    private static double cubic(double x) {
        x=Math.abs(x);
        if(x<1)return ((1.5*x-2.5)*x)*x+1;
        if(x<2)return ((-.5*x+2.5)*x-4)*x+2;
        return 0;
    }
    private static Weighted[] weights(int size) {
        Weighted[] out=new Weighted[36];double scale=size/36.0;
        for(int i=0;i<36;i++){
            double center=(i+.5)*scale;
            int lo=Math.max(0,(int)(center-2+.5)),hi=Math.min(size,(int)(center+2+.5));
            int[] idx=new int[hi-lo];double[] w=new double[hi-lo];double sum=0;
            for(int j=lo;j<hi;j++) {idx[j-lo]=j;sum+=(w[j-lo]=cubic(j+.5-center));}
            for(int j=0;j<w.length;j++)w[j]/=sum;
            out[i]=new Weighted(idx,w);
        }
        return out;
    }
    private static final Weighted[] WX=weights(31),WY=weights(29);
    private static int roundClip(double x){return (int)Math.min(255,Math.max(0,Math.floor(x+.5)));}
    private static double unit(double x){return Math.min(1,Math.max(0,x));}
    double[] features(int x,int y,int dx,int dy,boolean flip) {
        int startX=x-15+dx,startY=y+4+dy;
        if(startX<0||startX+31>W||startY<0||startY+29>H)throw new IllegalArgumentException("Crop");
        int[] horizontal=new int[29*36*3];
        for(int j=0;j<29;j++)for(int i=0;i<36;i++)for(int k=0;k<3;k++) {
            Weighted w=WX[i];double p=0;
            for(int z=0;z<w.source.length;z++)p+=c(startX+w.source[z],startY+j,k)*w.weight[z];
            horizontal[(j*36+i)*3+k]=roundClip(p);
        }
        double[] sums=new double[36*5],squares=new double[sums.length],u=new double[5];
        int[] p=new int[3];
        for(int j=0;j<36;j++)for(int i=0;i<36;i++) {
            int sx=flip?35-i:i;
            Weighted w=WY[j];
            for(int k=0;k<3;k++) {
                double b=0;
                for(int z=0;z<w.source.length;z++)b+=horizontal[(w.source[z]*36+sx)*3+k]*w.weight[z];
                p[k]=roundClip(b);
            }
            int max=Math.max(p[0],Math.max(p[1],p[2])),min=Math.min(p[0],Math.min(p[1],p[2]));
            double rr=p[0]/255.0,gg=p[1]/255.0,bb=p[2]/255.0;
            int s=max==0 ? 0:(int)(255.0f*((float)(max-min)/max));
            u[0]=max/255.0;
            u[1]=unit((s-40)/195.0);
            u[2]=unit((bb-rr)*4)*unit(bb*4);
            u[3]=unit((rr+gg-2*bb)*2)*unit((rr-gg)*5);
            u[4]=unit((rr-gg)*4)*unit(rr-bb);
            int at=(j/6*6+i/6)*5;
            for(int k=0;k<5;k++){
                sums[at+k]+=u[k];squares[at+k]+=u[k]*u[k];
            }
        }
        double[] result=new double[FEATURES];int out=0;
        for(int first=0;first<5;){
            int last=first==0?2:5;
            for(int patch=0;patch<36;patch++)for(int moment=0;moment<2;moment++)
                for(int k=first;k<last;k++){
                    int at=patch*5+k;double mean=sums[at]/36;
                    result[out++]=moment==0?mean:Math.sqrt(Math.max(0,squares[at]/36-mean*mean));
                }
            first=last;
        }
        double m=0,n=0;
        for(double value:result)m+=value;
        m/=result.length;
        for(int i=0;i<result.length;i++){result[i]-=m;n+=result[i]*result[i];}
        if(n==0)return result;  // no appearance support for a flat crop
        n=Math.sqrt(n);
        for(int i=0;i<result.length;i++)result[i]/=n;
        return result;
    }
    static double dot(double[] a,double[] b){
        double score=0;
        for(int i=0;i<FEATURES;i++)score+=a[i]*b[i];
        return score;
    }
    List<Detection> detect(double[][] positive,double[][] negative){
        if(positive.length<6||negative.length<10)throw new IllegalArgumentException("Incomplete references");
        List<Detection> out=new ArrayList<>();
        for(Plaque q:badges()){
            double pos=-1,neg=-1;
            for(int dx=-2;dx<=2;dx+=2)for(int dy=-2;dy<=2;dy+=2)for(int flip=0;flip<=1;flip++){
                double[] f=features(q.x,q.y,dx,dy,flip==1);
                for(double[] ref:positive)pos=Math.max(pos,dot(f,ref));
                for(double[] ref:negative)neg=Math.max(neg,dot(f,ref));
            }
            Detection d=new Detection(q.x,q.y,pos,neg,false);
            if(d.knight()&&clock(q.x,q.y))d=new Detection(q.x,q.y,pos,neg,true);
            out.add(d);
        }
        return out;
    }
    static final class Track {
        List<Detection> before=List.of();long at=Long.MIN_VALUE;
        void reset(){before=List.of();at=Long.MIN_VALUE;}
        List<Pair> observe(long t,double speed,List<Detection> now,boolean clear) {
            List<Pair> out=new ArrayList<>();
            if(!Double.isFinite(speed)||speed<=0)throw new IllegalArgumentException("Playback speed");
            double gap=(t-(double)at)*speed;
            if(gap>=100&&gap<=720) {
                int[] links=new int[now.size()],reverse=new int[before.size()],index=new int[now.size()];
                for(int i=0;i<now.size();i++)for(int j=0;j<before.size();j++){
                    Detection a=now.get(i),b=before.get(j);
                    int dy=a.y-b.y;
                    if(Math.abs(a.x-b.x)<=14&&dy>=2&&dy<=29){index[i]=j;links[i]++;reverse[j]++;}
                }
                for(int i=0;i<links.length;i++)if(links[i]==1&&reverse[index[i]]==1) {
                    Detection a=now.get(i),b=before.get(index[i]);
                    if((clear?a.clear():a.knight())&&(clear?b.clear():b.knight()))out.add(new Pair(a,b));
                }
            }
            before=List.copyOf(now);at=t;
            return out;
        }
    }
    static double[][] vectors(DataInputStream in,int count)throws IOException {
        if(count<0||count>1024) throw new IOException("Invalid vector count");
        double[][] out=new double[count][FEATURES];
        for(double[] row:out)for(int j=0;j<row.length;j++){
            row[j]=in.readDouble();
            if(!Double.isFinite(row[j]))throw new IOException("Invalid reference");
        }
        return out;
    }
    public static void main(String[] args) throws Exception {
        if(args.length!=1)throw new IllegalArgumentException("Reference-file path required; binary frames from stdin");
        Locale.setDefault(Locale.ROOT);
        double[][] p,n;
        try(DataInputStream bank=new DataInputStream(new BufferedInputStream(new FileInputStream(args[0])))){
            int pn=bank.readInt(),nn=bank.readInt();
            p=vectors(bank,pn);n=vectors(bank,nn);
            if(bank.read()!=-1)throw new IOException("Unexpected reference tail");
        }
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        Track[] track=new Track[4], clock=new Track[4];
        for(int i=0;i<4;i++){track[i]=new Track();clock[i]=new Track();}
        byte[] frame=new byte[W*H*3],player=new byte[W*StarterPlayerProjection.CROP_H*3];
        byte[] previousPlayer=new byte[player.length];
        byte[] threatBand=new byte[frame.length];
        long previousPlayerAt=-1;
        while(true){
            long t=in.readLong();
            if(t==-1)break;
            double speed=in.readDouble();
            int phase=in.readInt();
            int kind=in.readUnsignedByte();
            if(phase<0||phase>=track.length)throw new IOException("Invalid phase");
            if(t<0){
                for(int i=0;i<4;i++){track[i].reset();clock[i].reset();}
                previousPlayerAt=-1;
                System.out.println("RESET");
                continue;
            }
            int left=-1,right=-1;
            byte[] pixels;
            if(kind==0){in.readFully(frame);pixels=frame;previousPlayerAt=-1;}
            else if(kind==1){
                in.readFully(player);
                StarterPlayerProjection.projectThreatBand(player,threatBand);
                pixels=threatBand;
                if(previousPlayerAt>=0&&t-previousPlayerAt>=70&&t-previousPlayerAt<=100){
                    left=StarterPlayerProjection.changed(previousPlayer,player,false);
                    right=StarterPlayerProjection.changed(previousPlayer,player,true);
                }
                previousPlayerAt=t;
                byte[] recycled=previousPlayer;previousPlayer=player;player=recycled;
            }else throw new IOException("Invalid frame kind");
            var detected=new StarterKnightEvidence(pixels).detect(p,n);
            System.out.println("FRAME "+t+" "+detected.size()+" "+left+" "+right);
            for(Detection d:detected)System.out.printf("BADGE %d %d %.7f %.7f %b%n",d.x,d.y,d.positive,d.negative,d.clock);
            for(Pair d:track[phase].observe(t,speed,detected,false))
                System.out.printf("PAIR %d %d %d %d%n",d.now.x,d.now.y,d.before.x,d.before.y);
            for(Pair d:clock[phase].observe(t,speed,detected,true))
                System.out.printf("CLEAR %d %d %d %d%n",d.now.x,d.now.y,d.before.x,d.before.y);
            System.out.println("END");
        }
    }
}
