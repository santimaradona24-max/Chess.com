package org.arena.capture;
import java.io.*;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.CRC32;
import org.arena.vision.ArenaAtlas;
import org.arena.vision.LocalAnchor;

final class StarterNativeTimeInputs {
    private static long registeredMapSignature(int[] world,ArenaAtlas.Vote v){
        CRC32 crc=new CRC32();
        for(int y=230;y<575;y++)for(int x=0;x<384;x++){
            int xx=x+v.dx;
            int c=xx>=0&&xx<384?world[(y+v.dy)*384+xx]:0;
            crc.update(c>>16);crc.update(c>>8);crc.update(c);
        }
        return crc.getValue();
    }
    public static void main(String[] args)throws Exception{
        final int w=480,h=1093,stride=w*4;
        var own = new StarterDeckHand(new FileInputStream(args[0]));
        String fixture=args[1];
        long[] times=java.nio.file.Files.readAllLines(java.nio.file.Path.of(args[2])).stream().mapToLong(Long::parseLong).toArray();
        if(times.length==0||times[0]<0)throw new IllegalArgumentException("no PTS");
        for(int i=1;i<times.length;i++)if(times[i]<=times[i-1])throw new IllegalArgumentException("non-increasing PTS");
        var printed=SpendEvidence.open(new FileInputStream(fixture+"/spend-with-starter.bin"));
        var starter=new StarterTactics(new FileInputStream(fixture+"/starter-tactics.bin.gz"));
        Map<String,LocalAnchor> anchors=new LinkedHashMap<>();
        for(String n:List.of("starter","castle","metal","dungeon"))
            try(InputStream in=new FileInputStream(fixture+"/"+n+".bin")){anchors.put(n,new LocalAnchor(in));}
        var atlas=new ArenaAtlas(anchors);
        var tracker=new ArenaAtlas.Tracker();
        var sampler=new FieldSampler();
        var rawIn=new BufferedInputStream(System.in);
        byte[] rgb=new byte[stride*h];
        ByteBuffer raw=ByteBuffer.wrap(rgb);
        var sourceHasher=MessageDigest.getInstance("SHA-256");
        int[] world=new int[384*806],hud=new int[480*175];
        System.out.println("time_ms|atlas_stable|elixir|strict_hand|usable_hand|independent_slots|printed|selection|system_nav|registered_board_crc|source_frame_sha256");
        int k=0;
        for(;rawIn.readNBytes(rgb,0,rgb.length)==rgb.length;k++){
            if(k>=times.length)throw new IllegalArgumentException("more frames than PTS");
            long t=times[k];
            var view=PlayerHud.viewport(raw,w,h,stride,4);
            ArenaAtlas.Vote v=null;
            if(view!=null&&sampler.sample(raw,w,h,stride,4,view,world,223,665))v=atlas.read(world);
            var confirmed=tracker.observe(v,t);
            if(v==null||confirmed==null||!"starter".equals(confirmed.arena)||!PlayerHud.crop(raw,stride,4,hud,true,view)){
                System.out.println(t+"|false");
                continue;
            }
            int el=printed.starterElixir(hud);
            var exact=own.read(hud,printed);var loose=own.readLoose(hud,printed);
            int[] cost=new int[4];var each=new DeckDecision.Card[4];
            for(int i=0;i<4;i++){cost[i]=printed.cost(hud,i);each[i]=own.confirmedSlot(hud,i,cost[i]);}
            boolean drag=MetalTactics.selectedCard(hud)||starter.selectionTint(v,world,true);
            StringBuilder alternatives=new StringBuilder();
            for(int min:new int[]{145,155,165,175,185,195,205}){
                int[] captures=new int[4];
                for(int i=0;i<4;i++)captures[i]=printed.costAtContrast(hud,i,min,48);
                alternatives.append('|').append(Arrays.toString(captures));
            }
            System.out.println(t+"|true|"+el+"|"+Arrays.toString(exact)+"|"+Arrays.toString(loose)
                +"|"+Arrays.toString(each)+"|"+Arrays.toString(cost)+"|"+drag+"|"+NavigationOcclusion.present(hud)
                +"|"+registeredMapSignature(world,v)+"|"+HexFormat.of().formatHex(sourceHasher.digest(rgb))+alternatives);
        }
        if(k!=times.length)throw new IllegalArgumentException("fewer frames than PTS");
    }
}

