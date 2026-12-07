package org.arena.capture;

/** Exhaustive board-grid samples plus hostile geometry; no Android runtime or fixture overrides. */
public final class AdviceScreenPointMatrixTest {
    private static int cases;
    private static void check(boolean ok,String why){
        if(!ok)throw new AssertionError(why+" case="+cases);
    }
    private static void near(double a,double b,String axis){
        check(Math.abs(a-b)<.002,axis+" expected="+b+" got="+a);
    }
    public static void main(String[] args){
        int[][] screens={{480,960},{480,1093},{720,1640},{1080,2400},{1440,3200},{1640,720}};
        int[][] frames={{384,806},{480,1093},{720,1640},{256,512}};
        double[] jitter={0,.25,.49,.99};
        for(int[] s:screens)for(int[] f:frames)for(int border=0;border<4;border++){
            int l=border*7,t=border*11,w=f[0]-l-border*5,h=f[1]-t-border*13;
            PlayerHud.Viewport v=new PlayerHud.Viewport(l,t,w,h);
            for(int i=0;i<18;i++)for(int j=0;j<32;j++){
                // Vary normalized samples over the whole decoder domain, not just tile centers.
                float x=(float)(383.0*i/17+jitter[(i+j)&3]),y=(float)(805.0*j/31+jitter[(i+2*j)&3]);
                AdviceScreenPoint p=AdviceScreenPoint.of(x,y,v,f[0],f[1],s[0],s[1]);
                check(p!=null,"valid point");
                double fx=p.x/s[0]*f[0],fy=p.y/s[1]*f[1];
                check(fx>=l&&fx<l+w&&fy>=t&&fy<t+h,"point escaped source crop");
                double mx=(double)p.x*f[0]/s[0],my=(double)p.y*f[1]/s[1];
                near((mx-l)*384/w,Math.min(383.5,(double)x+.5),"horizontal");
                near((my-t)*806/h,Math.min(805.5,(double)y+.5),"vertical");
                boolean expected=(i+j)%2==0;
                check(AdviceScreenPoint.aligned(p.x+(expected?2.75f:3.25f),p.y-1,p.x,p.y)==expected,"misalignment");
                cases++;
            }
        }
        PlayerHud.Viewport good=new PlayerHud.Viewport(0,0,384,806);
        for(float x:new float[]{-1,-.01f,384,1000,Float.NaN,Float.NEGATIVE_INFINITY,Float.POSITIVE_INFINITY}){
            check(AdviceScreenPoint.of(x,0,good,384,806,720,1640)==null,"invalid x accepted");
            cases++;
        }
        for(float y:new float[]{-1,-.01f,806,1000,Float.NaN,Float.NEGATIVE_INFINITY,Float.POSITIVE_INFINITY}){
            check(AdviceScreenPoint.of(0,y,good,384,806,720,1640)==null,"invalid y accepted");
            cases++;
        }
        for(PlayerHud.Viewport bad:new PlayerHud.Viewport[]{null,new PlayerHud.Viewport(-1,0,384,806),
                new PlayerHud.Viewport(0,-1,384,806),new PlayerHud.Viewport(0,0,0,806),
                new PlayerHud.Viewport(0,0,384,0),new PlayerHud.Viewport(0,0,385,806),
                new PlayerHud.Viewport(0,0,384,807),new PlayerHud.Viewport(Integer.MAX_VALUE,0,384,806)}){
            check(AdviceScreenPoint.of(0,0,bad,384,806,720,1640)==null,"invalid viewport accepted");
            cases++;
        }
        check(!AdviceScreenPoint.aligned(Float.NaN,10,10,10),"NaN center accepted");
        cases++;
        System.out.println("advice_coordinate_cases="+cases);
    }
}
