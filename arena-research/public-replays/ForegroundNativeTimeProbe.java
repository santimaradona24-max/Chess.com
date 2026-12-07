package org.arena.capture;
import java.io.*;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.*;
import org.arena.vision.ArenaAtlas;
import org.arena.vision.LocalAnchor;

/** Host-only replay normalization. No update or Android distribution dependency. */
final class ForegroundNativeTimeProbe {
    private static final int W=480,H=1093,RB=W*4,M=384,MIN_Y=230,MAX_Y=575;
    public static void main(String[] args)throws Exception{
        if(args.length!=3)
            throw new IllegalArgumentException("Usage: bank-dir ordered-ms.txt local-output.rgb; raw 480x1093 RGBA on stdin");
        long[] times=java.nio.file.Files.readAllLines(java.nio.file.Path.of(args[1])).stream().mapToLong(Long::parseLong).toArray();
        if(times.length==0||times[0]<0)throw new IllegalArgumentException("no PTS");
        for(int i=1;i<times.length;i++)if(times[i]<=times[i-1])throw new IllegalArgumentException("non-increasing PTS");
        Map<String,LocalAnchor> anchors=new LinkedHashMap<>();
        for(String n:List.of("starter","castle","metal","dungeon"))
            try(InputStream in=new FileInputStream(args[0]+"/"+n+".bin")){anchors.put(n,new LocalAnchor(in));}
        ArenaAtlas atlas=new ArenaAtlas(anchors);
        ArenaAtlas.Tracker tracker=new ArenaAtlas.Tracker();
        SpendEvidence spend=SpendEvidence.open(new FileInputStream(args[0]+"/spend-with-starter.bin"));
        var starter=new StarterTactics(new FileInputStream(args[0]+"/starter-tactics.bin.gz"));
        var src=new BufferedInputStream(System.in);
        try(var output=new BufferedOutputStream(new FileOutputStream(args[2]))){
            byte[] raw=new byte[RB*H],aligned=new byte[M*(MAX_Y-MIN_Y)*3];
            int[] field=new int[M*806],hud=new int[480*175];
            var rgba=ByteBuffer.wrap(raw);
            var sourceHasher=MessageDigest.getInstance("SHA-256");
            var sampler=new FieldSampler();
            var bridge=new BridgeContact[]{new BridgeContact(),new BridgeContact(),new BridgeContact(),new BridgeContact()};
            boolean last=false;
            int epoch=1;
            System.out.println("index,time_ms,valid,dx,dy,elixir,bridge,selection,tint,texture_bits,source_frame_sha256");
            int f=0;
            for(;src.readNBytes(raw,0,raw.length)==raw.length;f++){
                if(f>=times.length)throw new IllegalArgumentException("more frames than PTS");
                long time=times[f];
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
            if(f!=times.length)throw new IllegalArgumentException("fewer frames than PTS");
        }
    }
}
