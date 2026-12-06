package org.arena.capture;

import java.io.*;
import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.arena.vision.*;

/** Baseline: inspect real metal-arena windows before choosing a recommendation. */
public final class MetalOpportunityAudit {
    public static void main(String[] args)throws Exception{
        Map<String,LocalAnchor> anchors=new LinkedHashMap<>();
        for(String scene:new String[]{"castle","dungeon","metal"})
            try(InputStream f=new FileInputStream(args[0]+"/"+scene+".bin")){anchors.put(scene,new LocalAnchor(f));}
        ArenaAtlas atlas=new ArenaAtlas(anchors);
        SpendEvidence spend=SpendEvidence.open(new FileInputStream(args[1]));
        DataInputStream read=new DataInputStream(new BufferedInputStream(System.in,1024*512));
        int n=read.readInt(); byte[] bytes=new byte[384*806*3];
        int[] pitch=new int[384*806],hud=new int[PlayerHud.WIDTH*PlayerHud.HEIGHT];
        for(int i=0;i<n;i++){
            int id=read.readUnsignedShort();read.readFully(bytes);
            boolean attack=args.length>2&&"attack".equals(args[2]);
            boolean all=args.length>2&&"all".equals(args[2]);
            if(!all&&(attack?(id<28||id>47):(id<112||id>131)))continue;
            for(int x=0,y=0;x<bytes.length;x+=3,y++)
                pitch[y]=((bytes[x]&255)<<16)|((bytes[x+1]&255)<<8)|(bytes[x+2]&255);
            ArenaAtlas.Vote v=atlas.read(pitch);
            boolean hasHud=PlayerHud.crop(ByteBuffer.wrap(bytes),384,806,384*3,3,hud);
            if(all){
                System.out.print(id+" "+(v==null?"-":v.arena+"/"+v.dx+","+v.dy)
                                 +" "+(hasHud?spend.elixir(hud):-1));
                for(int slot=0;slot<4;slot++)System.out.print(" "+(hasHud?spend.cost(hud,slot):-1));
                System.out.println();
                continue;
            }
            System.out.printf(Locale.ROOT,"%d pose=%s HUD=%s elixir=%d cardCost=%d%n",id,
                v==null?"-":v.arena+"/"+v.dx+","+v.dy,hasHud,
                hasHud?spend.elixir(hud):-1,hasHud?spend.cost(hud,attack?0:2):-1);
        }
    }
}
