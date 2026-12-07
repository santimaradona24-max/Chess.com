package org.arena.capture;
import java.io.*;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.*;
import org.arena.vision.ArenaAtlas;
import org.arena.vision.LocalAnchor;

/** Host-only replay normalization. No update or Android distribution dependency. */
final class ForegroundBoardProbe {
    private static final int W=480,H=1093,RB=W*4,M=384,MIN_Y=230,MAX_Y=575;
    public static void main(String[] args)throws Exception{
        if(args.length!=4||Long.parseLong(args[1])<0||Double.parseDouble(args[2])!=12d)
            throw new IllegalArgumentException("Usage: bank-dir start-ms 12 local-output.rgb; raw 480x1093 RGBA on stdin");
        Map<String,LocalAnchor> anchors=new LinkedHashMap<>();
        for(String n:List.of("starter","castle","metal","dungeon"))
            try(InputStream in=new FileInputStream(args[0]+"/"+n+".bin")){anchors.put(n,new LocalAnchor(in));}
        ArenaAtlas atlas=new ArenaAtlas(anchors);
        ArenaAtlas.Tracker tracker=new ArenaAtlas.Tracker();
        SpendEvidence spend=SpendEvidence.open(new FileInputStream(args[0]+"/spend-with-starter.bin"));
        var starter=new StarterTactics(new FileInputStream(args[0]+"/starter-tactics.bin.gz"));
        long start=Long.parseLong(args[1]);double fps=Double.parseDouble(args[2]);
        var src=new BufferedInputStream(System.in);
        var output=new BufferedOutputStream(new FileOutputStream(args[3]));
        byte[] raw=new byte[RB*H],aligned=new byte[M*(MAX_Y-MIN_Y)*3];
        int[] field=new int[M*806],hud=new int[480*175];
        var rgba=ByteBuffer.wrap(raw);
        var sourceHasher=MessageDigest.getInstance("SHA-256");
        var sampler=new FieldSampler();
        var bridge=new BridgeContact[]{new BridgeContact(),new BridgeContact(),new BridgeContact(),new BridgeContact()};
        boolean last=false;
        int epoch=1;
        System.out.println("index,time_ms,valid,dx,dy,elixir,bridge,selection,tint,texture_bits,source_frame_sha256");
        for(int f=0;src.readNBytes(raw,0,raw.length)==raw.length;f++){
            long time=start+Math.round(1000*f/fps);
            var view=PlayerHud.viewport(rgba,W,H,RB,4);
            ArenaAtlas.Vote pose=null;
            if(view!=null&&sampler.sample(rgba,W,H,RB,4,view,field,MIN_Y-7,665))pose=atlas.read(field);
            var stable=tracker.observe(pose,time);
            boolean valid=pose!=null&&stable!=null&&"starter".equals(pose.arena)
                &&pose.dx>=-6&&pose.dx<=6&&pose.dy>=-6&&pose.dy<=6
                &&PlayerHud.crop(rgba,RB,4,hud,true,view);
            if(last&&!valid)epoch++;
            int elixir=valid?spend.starterElixir(hud):-1;
            int motion=valid?bridge[f%bridge.length].observe(field,pose.dx,pose.dy,epoch,time):0;
            System.out.printf("%d,%d,%b,%d,%d,%d,%d,%b,%b,%d,%s%n",f,time,valid,valid?pose.dx:0,valid?pose.dy:0,elixir,motion,valid&&MetalTactics.selectedCard(hud),valid&&starter.selectionTint(pose,field,true),valid?starter.fieldActivity(pose,field,true):-1,HexFormat.of().formatHex(sourceHasher.digest(raw)));
            Arrays.fill(aligned,(byte)0);
            if(valid)for(int y=MIN_Y,i=0;y<MAX_Y;y++)for(int x=0;x<M;x++){
                int c=x+pose.dx>=0&&x+pose.dx<M?field[(y+pose.dy)*M+x+pose.dx]:0;
                aligned[i++]=(byte)(c>>16);aligned[i++]=(byte)(c>>8);aligned[i++]=(byte)c;
            }
            output.write(aligned);
            last=valid;
        }
        output.close();
    }
}
