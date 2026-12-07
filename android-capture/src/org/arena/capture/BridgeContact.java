package org.arena.capture;

/** A moving red level plaque near a bridge. Not a troop identity or a deployment witness. */
final class BridgeContact {
    static final int LEFT=1, RIGHT=2;
    private static final int WORLD_W=384,W=100,H=138, TOP=265, MAX_AREA=240;
    private static final int LEFT_X=36,RIGHT_X=248,MAX_BADGES=8;
    private final byte[] marks=new byte[W*H];
    private final int[] queue=new int[W*H];
    private final Track left=new Track(),right=new Track();
    private int lastEpoch=Integer.MIN_VALUE;
    private static final class Track {
        final int[] x=new int[MAX_BADGES],y=new int[MAX_BADGES],score=new int[MAX_BADGES];
        final int[] nx=new int[MAX_BADGES],ny=new int[MAX_BADGES],ns=new int[MAX_BADGES];
        final int[] predecessor=new int[MAX_BADGES],successors=new int[MAX_BADGES];
        long at=-1;
        int count;
        void reset(){at=-1;count=0;}
        boolean complete(int n,long t){
            long gap=at<0?-1:t-at;
            boolean compatible=gap>=100&&gap<=720;
            for(int p=0;p<count;p++)successors[p]=0;
            boolean moving=false;
            for(int c=0;c<n;c++){
                predecessor[c]=-1;
                ns[c]=0;
                if(!compatible)continue;
                for(int p=0;p<count;p++){
                    int step=ny[c]-y[p];
                    if(Math.abs(nx[c]-x[p])>13||step<2||step>27)continue;
                    successors[p]++;
                    predecessor[c]=predecessor[c]==-1?p:-2;
                }
            }
            for(int c=0;c<n;c++){
                int p=predecessor[c];
                // Ambiguous merge, split or crossing: no inherited history.
                if(p>=0&&successors[p]==1)ns[c]=Math.min(score[p]+1,2);
                moving|=ns[c]>=2;
            }
            System.arraycopy(nx,0,x,0,n);
            System.arraycopy(ny,0,y,0,n);
            System.arraycopy(ns,0,score,0,n);
            at=t;count=n;
            return moving;
        }
    }
    void reset(){left.reset();right.reset();lastEpoch=Integer.MIN_VALUE;}
    int observe(int[] rgb,int dx,int dy,int epoch,long now){
        if(rgb==null||rgb.length!=384*806||dx<-6||dx>6||dy<-6||dy>6||now<0){
            reset();return 0;
        }
        if(epoch!=lastEpoch){reset();lastEpoch=epoch;}
        int a=scan(rgb,LEFT_X+dx,TOP+dy,left,now)?LEFT:0;
        if(scan(rgb,RIGHT_X+dx,TOP+dy,right,now))a|=RIGHT;
        return a;
    }
    private static boolean red(int p){
        int r=p>>16&255,g=p>>8&255,b=p&255;
        return r>115&&g<72&&r-g>70&&b>15&&b<125&&r-b>53;
    }
    private void push(int i,int at){
        marks[i]=2;queue[at]=i;
    }
    private boolean scan(int[] rgb,int x0,int y0,Track track,long now){
        for(int y=0;y<H;y++)for(int x=0;x<W;x++)
            marks[y*W+x]=(byte)(red(rgb[(y+y0)*WORLD_W+x+x0])?1:0);
        int seen=0;
        for(int i=0;i<marks.length;i++)if(marks[i]==1){
            int head=0,tail=1,l=W,r=0,top=H,bottom=0;
            push(i,0);
            while(head<tail){
                int k=queue[head++],y=k/W,x=k%W;
                l=Math.min(l,x);r=Math.max(r,x);top=Math.min(top,y);bottom=Math.max(bottom,y);
                if(x>0&&marks[k-1]==1)push(k-1,tail++);
                if(x+1<W&&marks[k+1]==1)push(k+1,tail++);
                if(y>0&&marks[k-W]==1)push(k-W,tail++);
                if(y+1<H&&marks[k+W]==1)push(k+W,tail++);
            }
            int w=r-l+1,h=bottom-top+1;
            if(w<7||w>19||h<7||h>19||tail<28||tail>MAX_AREA||tail*100<w*h*35)continue;
            int white=0;
            for(int y=top+1;y<bottom;y++)for(int x=l+1;x<r;x++){
                int c=rgb[(y+y0)*WORLD_W+x+x0];
                int cr=c>>16&255,cg=c>>8&255,cb=c&255;
                if(Math.min(cr,Math.min(cg,cb))>156&&Math.max(cr,Math.max(cg,cb))-Math.min(cr,Math.min(cg,cb))<63)white++;
            }
            if(white<3||white>57)continue;
            if(seen==MAX_BADGES){track.reset();return false;}
            track.nx[seen]=(l+r)/2;
            track.ny[seen++]=(top+bottom)/2;
        }
        if(seen==0){track.reset();return false;}
        return track.complete(seen,now);
    }
}
