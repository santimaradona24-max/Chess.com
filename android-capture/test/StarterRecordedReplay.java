package org.arena.capture;
import org.arena.vision.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;

/** Replays normal captured pixels at the same sampler, gates and duration as Android. */
final class StarterRecordedReplay {
    public static void main(String[] args)throws Exception{
        int w=Integer.parseInt(args[0]),h=Integer.parseInt(args[1]);
        Map<String,LocalAnchor> models=new LinkedHashMap<>();
        for(String key:new String[]{"castle","dungeon","metal","starter"}){
            File f=new File(args[2],key+".bin");
            try(InputStream d=new FileInputStream(f)){models.put(key,new LocalAnchor(d));}
        }
        AtlasState a=new AtlasState(new ArenaAtlas(models));
        StarterTactics coach=new StarterTactics(new FileInputStream(args[3]));
        SpendEvidence spend=SpendEvidence.open(new FileInputStream(args[4]));
        boolean giant=args.length>5&&"giant".equals(args[5]);
        if(giant)coach=new StarterTactics(new FileInputStream(args[3]),true);
        boolean controls=args.length>5&&"controls".equals(args[5]);
        int lo=giant?29:99,hi=giant?33:102,matched=0,count=0,bad=0;
        int[] pitch=new int[384*806],cards=new int[480*175];
        byte[] raw=new byte[w*h*3];
        ByteBuffer frame=ByteBuffer.wrap(raw);
        FieldSampler sampler=new FieldSampler();
        AdviceLatch latch=new AdviceLatch();
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in,512*1024));
        int frames=in.readInt();
        for(int i=0;i<frames;i++){
            int n=in.readUnsignedShort();in.readFully(raw);
            PlayerHud.Viewport vp=PlayerHud.viewport(frame,w,h,w*3,3);
            boolean map=vp!=null&&sampler.sample(frame,w,h,w*3,3,vp,pitch,a.wide?230:315,665);
            boolean hud=vp!=null&&PlayerHud.crop(frame,w*3,3,cards,true,vp);
            ArenaAtlas.Vote vote=map?a.atlas.read(pitch):null;
            int e=hud?spend.elixir(cards):-1;
            CastleCoach.Advice rawPick=coach.evaluate(vote,pitch,hud?cards:null,spend,e,a.wide);
            long ms=(long)i*500;
            CastleCoach.Advice pick=latch.observe(rawPick,1,ms);
            a.wide=vote!=null&&"starter".equals(vote.arena);
            if(a.wide)matched++;
            if(!controls)System.out.println(n+" view="+(vp!=null)+" hud="+hud+" arena="
                +(vote==null?"-":vote.arena+"/"+vote.dx+","+vote.dy)+" elixir="+e
                +" raw="+(rawPick!=null)+" show="+(pick==null?"-":pick.label+" "+pick.x+","+pick.y));
            if(pick!=null){
                // 96–98 made the calibration bank. They supply the preceding
                // temporal context but do not count as successful predictions.
                if(!controls&&!giant&&n<99)continue;
                count++;
                if(controls||n<lo||n>hi||!(giant?"Gigante":"Caballero").equals(pick.label)||e<(giant?10:8))bad++;
            }
        }
        System.out.println("starter_atlas="+matched+"/"+frames+" shown="+count+" bad="+bad);
        if(bad>0||(!controls&&count==0)||(controls&&matched!=0))
            throw new AssertionError("recorded starter gate not verified");
    }
    static final class AtlasState{
        final ArenaAtlas atlas; boolean wide;
        AtlasState(ArenaAtlas atlas){this.atlas=atlas;}
    }
}
