package org.arena.capture;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import org.arena.vision.ArenaAtlas;
import org.arena.vision.LocalAnchor;

final class StarterDecisionInputs {
    public static void main(String[] args)throws Exception{
        final int w=480,h=1093,stride=w*4;
        var own = new StarterDeckHand(new FileInputStream(args[0]));
        String fixture=args[1];
        long start=Long.parseLong(args[2]);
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
        int[] world=new int[384*806],hud=new int[480*175];
        System.out.println("time_ms|atlas_stable|elixir|strict_hand|usable_hand|independent_slots|printed|selection|system_nav");
        for(int k=0;rawIn.readNBytes(rgb,0,rgb.length)==rgb.length;k++){
            long t=start+Math.round(1000.*k/12);
            var view=PlayerHud.viewport(raw,w,h,stride,4);
            ArenaAtlas.Vote v=null;
            if(view!=null&&sampler.sample(raw,w,h,stride,4,view,world,223,665))v=atlas.read(world);
            var confirmed=tracker.observe(v,t);
            if(confirmed==null||!"starter".equals(confirmed.arena)||!PlayerHud.crop(raw,stride,4,hud,true,view)){
                System.out.println(t+"|false");
                continue;
            }
            int el=printed.starterElixir(hud);
            var exact=own.read(hud,printed);var loose=own.readLoose(hud,printed);
            int[] cost=new int[4];var each=new DeckDecision.Card[4];
            for(int i=0;i<4;i++){cost[i]=printed.cost(hud,i);each[i]=own.confirmedSlot(hud,i,cost[i]);}
            boolean drag=MetalTactics.selectedCard(hud)||starter.selectionTint(v,world,true);
            System.out.println(t+"|true|"+el+"|"+Arrays.toString(exact)+"|"+Arrays.toString(loose)
                +"|"+Arrays.toString(each)+"|"+Arrays.toString(cost)+"|"+drag+"|"+NavigationOcclusion.present(hud));
        }
    }
}
