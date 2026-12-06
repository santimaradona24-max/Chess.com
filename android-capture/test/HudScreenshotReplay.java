package org.arena.capture;

import java.io.*;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import org.arena.vision.ArenaAtlas;
import org.arena.vision.LocalAnchor;

/** Probe captures stored by the lab, without presenting a simulated app result. */
public final class HudScreenshotReplay {
    public static void main(String[] args)throws Exception{
        HudEvidence bank=HudEvidence.open(new FileInputStream(args[0]));
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        int w=in.readUnsignedShort(),h=in.readUnsignedShort();
        byte[] bytes=new byte[w*h*3];in.readFully(bytes);
        ByteBuffer raw=ByteBuffer.wrap(bytes);
        PlayerHud.Viewport box=PlayerHud.viewport(raw,w,h,w*3,3);
        int[] hud=new int[480*175];
        if(box==null){
            System.out.println("No symmetric game viewport in the screenshot");
            return;
        }
        System.out.println("Viewport at "+box.x+","+box.y+" size "+box.w+"x"+box.h);
        if(args.length>2){
            Map<String,LocalAnchor> banks=new LinkedHashMap<>();
            for(String id:new String[]{"castle","dungeon","metal"})
                try(InputStream f=new FileInputStream(args[2]+"/"+id+".bin")){banks.put(id,new LocalAnchor(f));}
            int[] terrain=new int[384*806];
            if(FrameStamp.unpack(raw,w,h,w*3,3,terrain,box.x,box.y,box.w,box.h)){
                ArenaAtlas.Vote v=new ArenaAtlas(banks).read(terrain);
                System.out.println("Terrain vote "+(v==null?"no match":v.arena+" offset "+v.dx+","+v.dy));
            }
        }
        if(!PlayerHud.crop(raw,w,h,w*3,3,hud)){
            System.out.println("No confirmed player-panel position");
            return;
        }
        System.out.println("Card candidates "+Arrays.toString(bank.observe(hud)));
        if(args.length>1){
            SpendEvidence spend=SpendEvidence.open(new FileInputStream(args[1]));
            int n=spend.elixir(hud);
            System.out.println("Verified elixir "+n+" and affordable mask "+spend.affordable(hud,bank.read(hud),n));
        }
    }
}
