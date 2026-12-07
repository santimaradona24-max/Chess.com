package org.arena.capture;
final class TileGeometryTest {
    private static void yes(boolean pass){if(!pass)throw new AssertionError();}
    public static void main(String[] args){
        int cases=0;
        for(int[] physical:new int[][]{{720,1640},{480,1093},{1080,2460},{1080,2400},{384,806}}){
            for(int[] viewport:new int[][]{{0,0,480,1093},{8,22,464,1049},{28,60,424,973}}){
                PlayerHud.Viewport box=new PlayerHud.Viewport(viewport[0],viewport[1],viewport[2],viewport[3]);
                AdviceScreenPoint p=AdviceScreenPoint.of(162,452,box,480,1093,physical[0],physical[1]);
                yes(p!=null);
                float scaleX=(box.w/384f)*physical[0]/480f,scaleY=(box.h/806f)*physical[1]/1093f;
                yes(Math.abs(p.starterHalfW()*2/scaleX-21.6f)<.02f);
                yes(Math.abs(p.starterHalfH()*2/scaleY-16.1f)<.02f);
                yes(p.x>0&&p.x<physical[0]&&p.y>0&&p.y<physical[1]);
                cases++;
            }
        }
        yes(AdviceScreenPoint.of(162,452,null,480,1093,720,1640)==null);
        yes(AdviceScreenPoint.of(162,452,new PlayerHud.Viewport(10,0,480,1093),480,1093,720,1640)==null);
        System.out.println(cases+" viewport transforms with one-tile width/height; invalid viewport rejected");
    }
}
