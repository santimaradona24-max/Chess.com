package org.arena.capture;

/** Explicit pass/fail for 100 different inputs. Native playback is a separate test. */
final class ArenaAcceptance100 {
    private static int total,failed;
    private static CastleCoach.Advice a(int slot,float x,float y,String label,boolean offense){
        return new CastleCoach.Advice(slot,x,y,label,offense);
    }
    private static final CastleCoach.Advice k=a(1,162,452,"Caballero",true);
    private static void check(String family,String caseName,boolean expected,boolean actual){
        total++;
        if(expected!=actual)failed++;
        System.out.printf("%03d,%s,%s,%s,%s,%s%n",total,family,caseName,expected,actual,
                          expected==actual?"PASS":"FAIL");
    }
    public static void main(String... args){
        long f=2000;
        int[] ages={0,90,180,260,300,329,330,331,500,679,680,681};
        for(int age:ages)for(boolean renewal:new boolean[]{false,true}){
            boolean expected=renewal?age<680:age<=330;
            check("render","age="+age+" renewed="+renewal,expected,
                PresentationLease.canPresent(f,f+age,1,1,true,680,renewal?k:null,3000,k));
        }
        check("render","frame in future",false,PresentationLease.canPresent(f,1999,1,1,true,680,null,0,k));
        check("render","frame from wrong geometry",false,PresentationLease.canPresent(f,2100,1,2,true,680,null,0,k));
        check("render","capture hidden during renewal",false,PresentationLease.canPresent(f,2180,1,1,false,680,k,2400,k));
        check("render","expired display cannot renew a late frame",false,PresentationLease.canPresent(f,2500,1,1,true,680,k,2500,k));
        check("render","changed target cannot renew a late frame",false,PresentationLease.canPresent(f,2500,1,1,true,680,k,2600,a(1,164.2f,452,"Caballero",true)));
        check("render","null candidate clears lease",false,PresentationLease.canPresent(f,2300,1,1,true,680,k,2500,null));
        for(int gap:new int[]{1,50,170,300,500,699,700,701,900,999}){
            AdviceLatch t=new AdviceLatch();t.observe(k,1,1000);
            check("confirm","gap="+gap,gap<=700,t.observe(k,1,1000+gap)!=null);
        }
        CastleCoach.Advice[] varied={
            a(0,162,452,"Caballero",true),a(1,162,452,"Mini P.E.K.K.A.",true),
            a(1,162,452,"Caballero",false),a(1,164,454,"Caballero",true),
            a(1,165,452,"Caballero",true),a(1,162,455,"Caballero",true),
            a(1,Float.NaN,452,"Caballero",true)};
        boolean[] confirm={false,false,false,true,false,false,false};
        String[] what={"slot switched","card switched","attack to defense","small pose jitter","crossed column","crossed row","nonfinite target"};
        for(int i=0;i<varied.length;i++){
            AdviceLatch t=new AdviceLatch();t.observe(k,5,1000);
            check("confirm",what[i],confirm[i],t.observe(varied[i],5,1300)!=null);
        }
        AdviceLatch epoch=new AdviceLatch();epoch.observe(k,5,1000);
        check("confirm","new epoch after resume",false,epoch.observe(k,6,1310)!=null);
        AdviceLatch miss=new AdviceLatch();miss.observe(k,5,1000);miss.observe(null,5,1320);
        check("confirm","one frame after loss is not confirmed",false,miss.observe(k,5,1640)!=null);
        AdviceLatch reorder=new AdviceLatch();reorder.observe(k,5,1500);
        check("confirm","out of order frame",false,reorder.observe(k,5,1400)!=null);

        // Calibration across physical viewport aspect ratio and fitInsets,
        // with fixed expected outputs written independently of Java mapping.
        double[][] geometryRows={
            {480,1093,720,1640,0,0,480,1093,162,452,304.6875000,920.7196030},
            {480,1093,720,1640,0,0,480,1093,245,549,460.3125000,1118.0893300},
            {480,1093,720,1640,0,0,480,1093,283,418,531.5625000,851.5384615},
            {480,1093,720,1640,0,0,480,1093,77,244,145.3125000,497.4937965},
            {480,1093,720,1640,0,0,480,1093,57,383,107.8125000,780.3225806},
            {480,960,480,960,0,0,480,960,162,452,203.1250000,538.9578164},
            {480,960,480,960,0,0,480,960,245,549,306.8750000,654.4913151},
            {480,960,480,960,0,0,480,960,283,418,354.3750000,498.4615385},
            {480,960,480,960,0,0,480,960,77,244,96.8750000,291.2158809},
            {480,960,480,960,0,0,480,960,57,383,71.8750000,456.7741935},
            {480,1100,1080,2475,10,18,460,1064,162,452,460.4882812,1384.5260546},
            {480,1100,1080,2475,10,18,460,1064,245,549,684.1992188,1672.6377171},
            {480,1100,1080,2475,10,18,460,1064,283,418,786.6210938,1283.5384615},
            {480,1100,1080,2475,10,18,460,1064,77,244,231.3867188,766.7196030},
            {480,1100,1080,2475,10,18,460,1064,57,383,177.4804688,1179.5806452},
            {384,806,768,1612,0,0,384,806,162,452,325.0000000,905.0000000},
            {384,806,768,1612,0,0,384,806,245,549,491.0000000,1099.0000000},
            {384,806,768,1612,0,0,384,806,283,418,567.0000000,837.0000000},
            {384,806,768,1612,0,0,384,806,77,244,155.0000000,489.0000000},
            {384,806,768,1612,0,0,384,806,57,383,115.0000000,767.0000000},
        };
        for(double[] g:geometryRows){
            PlayerHud.Viewport vp=new PlayerHud.Viewport((int)g[4],(int)g[5],(int)g[6],(int)g[7]);
            AdviceScreenPoint xy=AdviceScreenPoint.of((float)g[8],(float)g[9],vp,(int)g[0],(int)g[1],(int)g[2],(int)g[3]);
            check("geometry",g[2]+"x"+g[3]+" "+g[8]+"/"+g[9],true,
                xy!=null&&Math.abs(xy.x-g[10])<.003&&Math.abs(xy.y-g[11])<.003);
        }
        PlayerHud.Viewport v=new PlayerHud.Viewport(0,0,480,1093);
        check("geometry","negative X",false,point(-1,42,v,480,1093,720,1640));
        check("geometry","negative Y",false,point(1,-1,v,480,1093,720,1640));
        check("geometry","far edge X",false,point(384,450,v,480,1093,720,1640));
        check("geometry","far edge Y",false,point(162,806,v,480,1093,720,1640));
        check("geometry","no viewport",false,point(162,452,null,480,1093,720,1640));
        check("geometry","viewport spills laterally",false,point(162,452,new PlayerHud.Viewport(2,0,480,1093),480,1093,720,1640));
        check("geometry","viewport spills vertically",false,point(162,452,new PlayerHud.Viewport(0,2,480,1093),480,1093,720,1640));
        check("geometry","unknown physical height",false,point(162,452,v,480,1093,720,0));
        check("geometry","nonfinite coordinate",false,point(Float.NaN,452,v,480,1093,720,1640));
        check("geometry","negative viewport origin",false,point(162,452,new PlayerHud.Viewport(-1,0,480,1093),480,1093,720,1640));

        for(int cost:new int[]{3,5}){
            int[][] payments={{10,cost,1},{10,-1,1},{9,-1,0},{10,cost+1,0},
                              {cost,cost,1},{cost-1,cost,0},{0,cost,0},{11,cost,0},
                              {-1,cost,0},{8,cost-1,0}};
            for(int[] p:payments)
                check("elixir","known="+cost+" bar="+p[0]+" digit="+p[1],p[2]==1,
                    StarterTactics.affordable(p[0],cost,p[1]));
        }
        System.out.println("TOTAL,"+total+",PASS,"+(total-failed)+",FAIL,"+failed);
        if(total!=100||failed>0)throw new AssertionError(failed+" of "+total+" checks failed");
    }
    private static boolean point(float x,float y,PlayerHud.Viewport vp,int w,int h,int pw,int ph){
        return AdviceScreenPoint.of(x,y,vp,w,h,pw,ph)!=null;
    }
}
