import java.util.*;

public final class StarterKnightEvidenceTest {
    private static int count;
    private static void ensure(boolean ok){count++;if(!ok)throw new AssertionError("evidence case "+count);}
    private static StarterKnightEvidence.Detection d(int x,int y,boolean knight,boolean clock){
        return new StarterKnightEvidence.Detection(x,y,knight?.84:.61,.60,clock);
    }
    static void pixel(byte[] b,int w,int x,int y,int r,int g,int blue) {
        int at=(y*w+x)*3;
        b[at]=(byte)r;b[at+1]=(byte)g;b[at+2]=(byte)blue;
    }
    public static void main(String[] args){
        int w=StarterKnightEvidence.W,h=StarterKnightEvidence.H;
        byte[] view=new byte[w*h*3];
        StarterKnightEvidence e=new StarterKnightEvidence(view);
        ensure(e.badges().isEmpty());
        for(int y=390;y<400;y++)for(int x=80;x<90;x++)pixel(view,w,x,y,175,30,55);
        ensure(e.badges().isEmpty());  // No white level marking.
        for(int x=83;x<87;x++)pixel(view,w,x,395,215,220,224);
        ensure(e.badges().equals(List.of(new StarterKnightEvidence.Plaque(84,394))));
        for(int y=418;y<440;y++)for(int x=74;x<96;x++)
            if(Math.hypot(x-84.5,y-428.5)<=10.5)pixel(view,w,x,y,220,45,22);
        ensure(e.clock(84,394));
        ensure(!e.clock(118,394));  // A clock on the wrong lane cannot hide an unrelated actor.
        double[] descriptor=e.features(84,394,0,0,false);
        ensure(descriptor.length==360&&Arrays.stream(descriptor).allMatch(Double::isFinite));
        ensure(Math.abs(StarterKnightEvidence.dot(descriptor,descriptor)-1)<1e-10);
        var a=d(85,430,true,false);var b=d(84,438,true,false);
        for(int gap:new int[]{99,100,719,720,721}) {
            var track=new StarterKnightEvidence.Track();
            ensure(track.observe(400,1,List.of(a),true).isEmpty());
            ensure(track.observe(400+gap,1,List.of(b),true).size()==((gap>=100&&gap<=720)?1:0));
        }
        for(int dx:new int[]{-15,-14,14,15})for(int dy:new int[]{1,2,29,30}){
            var track=new StarterKnightEvidence.Track();
            track.observe(400,1,List.of(a),true);
            boolean eligible=Math.abs(dx)<=14&&dy>=2&&dy<=29;
            ensure(track.observe(700,1,List.of(d(a.x()+dx,a.y()+dy,true,false)),true).size()==(eligible?1:0));
        }
        var track=new StarterKnightEvidence.Track();
        track.observe(400,1,List.of(d(85,430,true,true)),true);
        ensure(track.observe(700,1,List.of(b),true).isEmpty());
        track.observe(1000,1,List.of(d(85,443,true,true)),false);
        ensure(track.observe(1300,1,List.of(d(88,450,true,true)),false).size()==1);
        track.reset();track.observe(400,1,List.of(a),true);track.reset();
        ensure(track.observe(700,1,List.of(b),true).isEmpty());
        track.reset();track.observe(400,1,List.of(a,d(86,430,false,false)),true);
        ensure(track.observe(700,1,List.of(b),true).isEmpty()); // Don't ignore an ambiguous negative predecessor.
        track.reset();track.observe(400,1,List.of(a),true);
        ensure(track.observe(700,1,List.of(b,d(84,439,false,false)),true).isEmpty()); // Likewise successors.
        track.reset();track.observe(400,1,List.of(a),true);
        ensure(track.observe(400,1,List.of(b),true).isEmpty());

        byte[] before=new byte[w*345*3],after=before.clone();
        PixelTest(w,before,after);
        System.out.println(count+" synthetic JVM research assertions passed");
    }
    private static void PixelTest(int w,byte[] before,byte[] after) {
        ensure(StarterPlayerProjection.changed(before,after,false)==0);
        pixel(after,w,42,50,32,0,0);
        ensure(StarterPlayerProjection.changed(before,after,false)==0);
        pixel(after,w,42,50,33,0,0);
        pixel(after,w,41,50,100,100,100);
        pixel(after,w,133,50,100,100,100);
        pixel(after,w,249,155,100,100,100);
        ensure(StarterPlayerProjection.changed(before,after,false)==1);
        ensure(StarterPlayerProjection.changed(before,after,true)==0);
        pixel(after,w,249,154,100,100,100);
        ensure(StarterPlayerProjection.changed(before,after,true)==1);
        ensure(StarterPlayerProjection.toReplay(after).length==w*854*3);
        try{StarterPlayerProjection.toReplay(new byte[2]);ensure(false);}
        catch(IllegalArgumentException expected){ensure(true);}
    }
}
