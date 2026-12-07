package org.arena.capture;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.*;
import org.arena.vision.ArenaAtlas;
import org.arena.vision.LocalAnchor;

/** Offline only. Runs shipped JVM card/terrain rules against a historical recording. */
final class StarterOpeningReplay {
    static final int W=480,H=1093,S=W*4,BOARD=384*806;
    static final int RX=380,RY=177,RW=85,RH=42;
    static final Path ROOT=Path.of(".");
    static InputStream data(Path p,String name)throws IOException{return Files.newInputStream(p.resolve(name));}
    static int pale(byte[] f,int x,int y){
        int k=y*S+x*4;
        int r=f[k]&255,g=f[k+1]&255,b=f[k+2]&255;
        return Math.min(r,Math.min(g,b))>160 && Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<64?1:0;
    }
    static int[] token(byte[] raw){
        int[] bits = new int[RW*RH];
        for(int y=0,i=0;y<RH;y++)for(int x=0;x<RW;x++)bits[i++]=pale(raw,x+RX,y+RY);
        return bits;
    }
    static double overlap(int[] a,int[] b){
        int both=0,total=0;
        for(int i=0;i<a.length;i++){both+=(a[i]&b[i]);total+=(a[i]|b[i]);}
        return total==0?0:both/(double)total;
    }
    static int[] readToken(Path raws,long millis,long start,int fps)throws IOException{
        long index=Math.round((millis-start)*fps/1000.);
        byte[] one=new byte[S*H];
        try(RandomAccessFile f=new RandomAccessFile(raws.toFile(),"r")){
            f.seek(index*one.length);f.readFully(one);
        }
        return token(one);
    }
    public static void main(String[] args)throws Exception{
        Path banks=Path.of(args[0]),rawPath=Path.of(args[1]);
        long origin=Long.parseLong(args[2]);int fps=12;
        int phase=Integer.parseInt(args[3]),spacing=Integer.parseInt(args[4]),minimum=Integer.parseInt(args[5]);
        long yesAt=Long.parseLong(args[6]),noAt=Long.parseLong(args[7]);
        var active=readToken(rawPath,yesAt,origin,fps);
        var paused=readToken(rawPath,noAt,origin,fps);
        if(overlap(active,paused)>.65)throw new IllegalArgumentException("active and stopped references not separable");
        var sources=new LinkedHashMap<String,LocalAnchor>();
        for(String n:List.of("starter","castle","metal","dungeon"))try(var s=data(banks,"scene-"+n+".bin")){sources.put(n,new LocalAnchor(s));}
        var atlas=new ArenaAtlas(sources);
        var tracker=new ArenaAtlas.Tracker();
        var registered=new FieldSampler();
        var cards= new StarterDeckHand(data(banks,"starter-deck-hand.bin.gz"));
        var spend= SpendEvidence.open(data(banks,"diagnostic-spend.bin"));
        var knight=new StarterTactics(data(banks,"starter-tactics.bin.gz"));
        var giant=new StarterTactics(data(banks,"starter-giant-opening.bin.gz"),true);
        var latch=new AdviceLatch();var contact=new BridgeContact();
        byte[] f=new byte[S*H]; var raw=ByteBuffer.wrap(f);
        int[] world=new int[BOARD],hud=new int[480*175];
        long latestScan=-1,next=origin+phase;
        int epoch=1;boolean wide=false,previouslyRunning=false;
        System.out.println("ms|visible_control|active_pattern|paused_pattern|pose|stable|elixir|price|hand"
          +"|drag|terrain|bridge|knight_gate|giant_gate|candidate|published_shape|note");
        try(var input=new BufferedInputStream(Files.newInputStream(rawPath))) {
            for(int k=0;input.readNBytes(f,0,f.length)==f.length;k++){
                long at=origin+Math.round(k*1000./fps);
                int[] cur=token(f);double activeScore=overlap(active,cur),pausedScore=overlap(paused,cur);
                boolean running=activeScore>=.80 && activeScore-pausedScore>=.20;
                boolean stopped=pausedScore>=.80 && pausedScore-activeScore>=.20;
                if(phase>=0&&at<next)continue;
                if(phase>=0)while(next<=at)next+=spacing;
                if(!running||!previouslyRunning){epoch++;contact.reset();tracker.observe(null,at);latestScan=-1;wide=false;}
                previouslyRunning=running;
                if(!running){
                    System.out.printf(Locale.ROOT,"%d|%s|%.4f|%.4f%n",at,stopped?"stopped":"unproven",activeScore,pausedScore);
                    continue;
                }
                if(phase>=0&&latestScan>=0&&at-latestScan<minimum)continue;
                latestScan=at;
                var viewport=PlayerHud.viewport(raw,W,H,S,4);
                var pose=viewport!=null&&registered.sample(raw,W,H,S,4,viewport,world,wide?230:315,665)?atlas.read(world):null;
                var stable=tracker.observe(pose,at);
                boolean starter=pose!=null&&"starter".equals(pose.arena);
                boolean full=wide;
                if(pose!=null)wide=starter;
                boolean panel=PlayerHud.crop(raw,S,4,hud,true,viewport);
                int elixir=panel?spend.starterElixir(hud):-1;
                boolean drag=panel&&(MetalTactics.selectedCard(hud)||knight.selectionTint(pose,world,full));
                boolean nav=panel&&NavigationOcclusion.present(hud);
                int motion=starter&&full&&panel&&!drag&&!nav?contact.observe(world,pose.dx,pose.dy,epoch,at):0;
                if(!starter||drag||nav)contact.reset();
                int terrain=panel?knight.fieldActivity(pose,world,full):-1;
                var hand=panel?cards.readLoose(hud,spend):null;
                int[] prices={-1,-1,-1,-1};
                if(panel)for(int i=0;i<4;i++)prices[i]=spend.cost(hud,i);
                CastleCoach.Advice fast=null;
                String note="";
                if(starter&&panel&&!drag&&!nav){
                    fast=giant.evaluate(pose,world,hud,spend,elixir,full);
                    if(fast==null)fast=knight.evaluate(pose,world,hud,spend,elixir,full);
                    if(motion!=0){fast=null;note="hostile-cue";}
                    if(fast==null&&motion==0){
                        FreePlay.Plan p=terrain>0?FreePlay.noteForActivity(terrain):
                            (terrain<0||elixir<0?null:hand==null?FreePlay.waitForHand():
                             FreePlay.choose(hand,prices,elixir,terrain,
                             knight.tileClear(pose,world,full,162,452),knight.tileClear(pose,world,full,245,549)));
                        if(p!=null){
                            if(p.ring())fast=new CastleCoach.Advice(p.slot,p.x+pose.dx,p.y+pose.dy,p.card.name,true);
                            else note=p.caption.replace('|',' ');
                        }
                    }
                }
                CastleCoach.Advice picking=latch.forFrame(fast,epoch,at,drag,false,null,-1);
                GuidanceFrame g=stable!=null&&pose!=null&&stable.arena.equals(pose.arena)?
                    GuidanceFrame.play(pose.arena,pose.dx,pose.dy,picking,at+680):null;
                System.out.printf(Locale.ROOT,"%d|running|%.4f|%.4f|%s|%s|%d|%s|%s|%b|%d|%d|%s|%s|%s|%s|%s%n",
                       at,activeScore,pausedScore,pose==null?"-":pose.arena,stable==null?"-":stable.arena,
                       elixir,Arrays.toString(prices),Arrays.toString(hand),drag,terrain,motion,
                       knight.diagnosticGate(),giant.diagnosticGate(),fast==null?"-":fast.label,g==null?"-":g.action,note);
            }
        }
    }
}
