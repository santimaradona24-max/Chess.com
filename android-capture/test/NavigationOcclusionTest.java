package org.arena.capture;

public final class NavigationOcclusionTest {
    private static final int W=480,H=175,SILVER=0xe0dfdd, BLUE=0x315881;
    private static void area(int[] hud,int l,int r,int t,int b,int paint,int dx,int dy){
        for(int y=t+dy;y<b+dy;y++)for(int x=l+dx;x<r+dx;x++)hud[y*W+x]=paint;
    }
    private static int[] make(int dx,int dy,int missing,int paint){
        int[] a=new int[W*H];
        java.util.Arrays.fill(a,BLUE);
        if((missing&1)==0)area(a,125,143,134,146,paint,dx,dy);
        if((missing&2)==0){
            area(a,227,230,135,144,paint,dx,dy);
            area(a,250,253,135,144,paint,dx,dy);
            area(a,234,247,149,152,paint,dx,dy);
        }
        if((missing&4)==0){
            area(a,340,354,138,142,paint,dx,dy);
            area(a,336,340,137,142,paint,dx,dy);
        }
        return a;
    }
    private static void yes(boolean ok,String label){if(!ok)throw new AssertionError(label);}
    public static void main(String[] args){
        int cases=0;
        for(int dx=-4;dx<=4;dx++)for(int dy=-4;dy<=4;dy++){
            yes(NavigationOcclusion.present(make(dx,dy,0,SILVER)),"distinct controls "+dx+","+dy);
            for(int missing=1;missing<8;missing++)
                yes(!NavigationOcclusion.present(make(dx,dy,missing,SILVER)),"missing witness "+missing);
            yes(!NavigationOcclusion.present(make(dx,dy,0,0xff52e8)),"pink bar not white system controls");
            yes(!NavigationOcclusion.present(make(dx,dy,0,0x636261)),"dim trace not strong enough");
            cases+=10;
        }
        int[] gesture=make(0,0,7,SILVER);
        area(gesture,110,370,139,145,SILVER,0,0);
        yes(!NavigationOcclusion.present(gesture),"thin gesture line alone");
        int[] block=make(0,0,7,SILVER);
        area(block,100,370,127,155,SILVER,0,0);
        yes(!NavigationOcclusion.present(block),"white sheet alone");
        yes(!NavigationOcclusion.present(null)&&!NavigationOcclusion.present(new int[W*H-1]),"invalid input");
        System.out.println((cases+4)+" navigation-cover checks: three independent witnesses and negative controls");
    }
}
