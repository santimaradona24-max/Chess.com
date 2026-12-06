package org.arena.capture;

import java.nio.ByteBuffer;

/** Pixel registration for the diagnostic player HUD. A crop is not evidence of a match. */
final class PlayerHud {
    static final int WIDTH=480,HEIGHT=175;
    private static final int VIEW_HEIGHT=1006, HUD_TOP=805, REF_PANEL=822;
    // SpendEvidence reads through row 167 inclusive. Padding the final
    // decorative rows does not truncate the cards or elixir on tall displays.
    private static final int REQUIRED_ROWS=168;
    private PlayerHud(){}
    static boolean crop(ByteBuffer rgba,int w,int h,int stride,int pixel,int[] out){
        return crop(rgba,w,h,stride,pixel,out,true);
    }
    static boolean crop(ByteBuffer rgba,int w,int h,int stride,int pixel,int[] out,boolean register){
        return crop(rgba,stride,pixel,out,register,viewport(rgba,w,h,stride,pixel));
    }
    static boolean crop(ByteBuffer rgba,int stride,int pixel,int[] out,boolean register,Viewport box){
        if(box==null||out==null||out.length!=WIDTH*HEIGHT)return false;
        int base=rgba.position(),l=box.x,t=box.y,vw=box.w,vh=box.h;
        int top=HUD_TOP;
        if(register){
            int origin=panel(rgba,base,l,t,vw,vh,stride,pixel);
            if(origin<0)return false;
            top+=origin-REF_PANEL;
            if(top+REQUIRED_ROWS>VIEW_HEIGHT)return false;
        }
        int[] columns=new int[WIDTH];
        for(int x=0;x<WIDTH;x++)columns[x]=(l+(int)((x+.5)*vw/WIDTH))*pixel;
        byte[] pixels=rgba.hasArray()?rgba.array():null;
        int arrayOffset=pixels==null?0:rgba.arrayOffset();
        for(int y=0;y<HEIGHT;y++){
            if(top+y>=VIEW_HEIGHT){
                java.util.Arrays.fill(out,y*WIDTH,(y+1)*WIDTH,0);
                continue;
            }
            int sy=t+(int)((top+y+.5)*vh/VIEW_HEIGHT);
            int line=base+sy*stride+arrayOffset,target=y*WIDTH;
            if(pixels==null){
                for(int x=0;x<WIDTH;x++){
                    int i=line+columns[x];
                    out[target+x]=((rgba.get(i)&255)<<16)|((rgba.get(i+1)&255)<<8)|(rgba.get(i+2)&255);
                }
            }else{
                for(int x=0;x<WIDTH;x++){
                    int i=line+columns[x];
                    out[target+x]=((pixels[i]&255)<<16)|((pixels[i+1]&255)<<8)|(pixels[i+2]&255);
                }
            }
        }
        return true;
    }
    static final class Viewport{
        final int x,y,w,h;
        Viewport(int x,int y,int w,int h){this.x=x;this.y=y;this.w=w;this.h=h;}
    }
    static Viewport viewport(ByteBuffer rgba,int w,int h,int stride,int pixel){
        if(rgba==null||w<220||w>2048||h<=w||h>5000
                ||pixel<3||stride<(long)w*pixel)return null;
        int base=rgba.position();
        if(base+(long)(h-1)*stride+(long)(w-1)*pixel+2>=rgba.limit())return null;
        // Measure only contiguous, symmetric edge bars; do not search interior for a plausible HUD.
        int l=0,r=w,t=0,b=h;
        while(l<w/5&&darkLine(rgba,base+l*pixel,stride,h))l++;
        while(w-r<w/5&&darkLine(rgba,base+(r-1)*pixel,stride,h))r--;
        while(t<h/5&&darkLine(rgba,base+t*stride,pixel,w))t++;
        while(h-b<h/5&&darkLine(rgba,base+(b-1)*stride,pixel,w))b--;
        if(l==w/5||w-r==w/5||t==h/5||h-b==h/5
                ||!centered(l,w-r,w)||!centered(t,h-b,h))return null;
        if(l<=2&&w-r<=2){l=0;r=w;}
        if(t<=2&&h-b<=2){t=0;b=h;}
        int vw=r-l,vh=b-t;
        if(vw<220||vh<1.94*vw||vh>2.32*vw)return null;
        return new Viewport(l,t,vw,vh);
    }
    private static int panel(ByteBuffer rgba,int base,int l,int t,int w,int h,int row,int px){
        int first=803,last=902;
        boolean[] filled=new boolean[last-first+1],notFilled=filled.clone(),bubble=filled.clone();
        for(int y=first;y<=last;y++){
            int line=base+(t+(int)((y+.5)*h/VIEW_HEIGHT))*row+l*px;
            int left=blueCount(rgba,line,w,px,89,102),right=blueCount(rgba,line,w,px,465,472);
            filled[y-first]=left>=9&&right>=5;
            notFilled[y-first]=left<=7||right<=3;
            if(y>=805){
                int white=0;
                for(int x=25;x<65;x++){
                    int p=line+(int)((x+.5)*w/WIDTH)*px;
                    int a=rgba.get(p)&255,b=rgba.get(p+1)&255,c=rgba.get(p+2)&255;
                    int lo=Math.min(a,Math.min(b,c)),hi=Math.max(a,Math.max(b,c));
                    if(lo>205&&hi-lo<40)white++;
                }
                bubble[y-first]=white>=29;
            }
        }
        int found=-1;
        for(int y=809;y<877;y++){
            int i=y-first;
            if(found>=0&&y-found<=7)continue;
            boolean sure=true;
            for(int dy=1;dy<=6;dy++)sure &= filled[i+dy];
            for(int dy=-6;dy<=-4;dy++)sure &= notFilled[i+dy];
            if(!sure)continue;
            boolean white=false;
            for(int dy=-4;dy<=24;dy++)white |= bubble[i+dy];
            if(!white)continue;
            if(found>=0)return -1;
            found=y;
        }
        return found;
    }
    private static int blueCount(ByteBuffer rgba,int line,int w,int px,int from,int to){
        int count=0;
        for(int x=from;x<to;x++){
            int p=line+(int)((x+.5)*w/WIDTH)*px;
            int r=rgba.get(p)&255,g=rgba.get(p+1)&255,b=rgba.get(p+2)&255;
            if(b>115&&b-g>=30&&g-r>22&&b-r>70)count++;
        }
        return count;
    }
    private static boolean centered(int a,int b,int size){
        return (a<=2&&b<=2)||(a>=3&&b>=3&&Math.abs(a-b)<=Math.max(2,size/125));
    }
    private static boolean darkLine(ByteBuffer b,int off,int step,int n){
        // Copied from the full-size capture, with a 0.5% allowance for edge noise.
        int light=0;
        for(int k=0;k<n;k++,off+=step)
            if(((b.get(off)&255)>12||(b.get(off+1)&255)>12||(b.get(off+2)&255)>12)
                    &&++light>n/200)return false;
        return true;
    }
}
