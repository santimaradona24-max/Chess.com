package org.arena.capture;

import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import org.arena.vision.*;

/** Same Java decision used by Android, tested first on the entire recorded sequence. */
public final class MetalDecisionReplay {
    public static void main(String[] args)throws Exception{
        Map<String,LocalAnchor> models=new LinkedHashMap<>();
        for(String key:new String[]{"castle","dungeon","metal"})
            try(InputStream f=new FileInputStream(args[0]+"/"+key+".bin")){models.put(key,new LocalAnchor(f));}
        ArenaAtlas atlas=new ArenaAtlas(models);
        MetalTactics tactics=new MetalTactics(new FileInputStream(args[1]));
        SpendEvidence spend=SpendEvidence.open(new FileInputStream(args[2]));
        int ms=Integer.parseInt(args[3]);Set<Integer> expected=ms==500
            ?new LinkedHashSet<>(Arrays.asList(33)):new LinkedHashSet<>(Arrays.asList(125,126,127,128));
        if(args.length>4)expected.clear();
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in,524288));
        boolean physical="1".equals(System.getenv("ARENA_REPLAY_PHYSICAL"));
        int shiftX=Integer.parseInt(System.getenv().getOrDefault("ARENA_REPLAY_SHIFT_X","0"));
        int shiftY=Integer.parseInt(System.getenv().getOrDefault("ARENA_REPLAY_SHIFT_Y","0"));
        if(Math.abs(shiftX)>6||Math.abs(shiftY)>6)throw new IllegalArgumentException("bad test translation");
        int width=physical?480:384,height=physical?960:806;
        ByteBuffer frame=ByteBuffer.allocate(width*height*3);int[] rgb=new int[384*806],hud=new int[480*175];
        FieldSampler sampler=new FieldSampler();
        AdviceLatch latch=new AdviceLatch();
        Set<Integer> got=new LinkedHashSet<>();
        int length=in.readInt();
        for(int i=0;i<length;i++){
            int id=in.readUnsignedShort();in.readFully(frame.array());
            byte[] src=frame.array();
            if(physical){
                PlayerHud.Viewport viewport=PlayerHud.viewport(frame,width,height,width*3,3);
                if(viewport==null||!sampler.sample(frame,width,height,width*3,3,viewport,rgb,150,665)){
                    latch.observe(null,1,(long)ms*id); continue;
                }
            }else for(int j=0,k=0;j<src.length;j+=3,k++)rgb[k]=(src[j]&255)<<16|(src[j+1]&255)<<8|(src[j+2]&255);
            if(shiftX!=0||shiftY!=0){
                int[] original=rgb.clone();
                for(int y=138;y<670;y++)for(int x=12;x<372;x++)
                    rgb[y*384+x]=original[(y-shiftY)*384+x-shiftX];
            }
            ArenaAtlas.Vote pose=atlas.read(rgb);
            boolean hasHud=PlayerHud.crop(frame,width,height,width*3,3,hud);
            int elixir=hasHud?spend.elixir(hud):-1;
            long ts=(long)ms*id;
            CastleCoach.Advice raw=tactics.evaluate(pose,rgb,hasHud?hud:null,spend,elixir,1,ts,true);
            CastleCoach.Advice pick=latch.observe(raw,1,ts);
            if(pick!=null){
                int tx=pick.offense?77:57,ty=pick.offense?244:383;
                if(Math.abs(pick.x-(tx+shiftX))>1||Math.abs(pick.y-(ty+shiftY))>1)
                    throw new AssertionError("wrong marker transform "+pick.x+","+pick.y);
                got.add(id);
                System.out.println("shown "+id+" "+pick.label+" "+pick.slot+" "+pick.x+","+pick.y);
            }
        }
        if(!got.equals(expected))throw new AssertionError("expected "+expected+", actual "+got);
        System.out.println("native decisions "+got.size()+"/"+length+" on annotated replay sequence");
    }
}
