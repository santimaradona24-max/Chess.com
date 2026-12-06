package org.arena.capture;

import org.arena.vision.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/** Pixel-level witness for an emulator screenshot, separate from live capture verification. */
public final class CastleScreenshot {
    public static void main(String[] args)throws Exception{
        DataInputStream input=new DataInputStream(new BufferedInputStream(System.in));
        int w=input.readUnsignedShort(),h=input.readUnsignedShort();
        if(w<220||h<w||w>2048||h>5000)throw new IllegalArgumentException();
        byte[] raw=new byte[w*h*3];input.readFully(raw);
        ByteBuffer bytes=ByteBuffer.wrap(raw);
        PlayerHud.Viewport v=PlayerHud.viewport(bytes,w,h,w*3,3);
        if(v==null)throw new AssertionError("unregistered viewport");
        int[] pitch=new int[384*806],hud=new int[480*175];
        if(!new FieldSampler().sample(bytes,w,h,w*3,3,v,pitch,315,665))throw new AssertionError();
        boolean hasHud=PlayerHud.crop(bytes,w*3,3,hud,true,v);
        Map<String,LocalAnchor> profiles=new LinkedHashMap<>();
        for(String key:new String[]{"castle","dungeon","metal"})
            try(InputStream f=new FileInputStream(args[1]+"/"+key+".bin")){profiles.put(key,new LocalAnchor(f));}
        ArenaAtlas.Vote a=new ArenaAtlas(profiles).read(pitch);
        CastleGiant detector=new CastleGiant(new FileInputStream(args[0]+"/castle-giant.bin"));
        CastleGiant.Seen g=a==null?null:detector.read(pitch,a.dx,a.dy);
        MeasuredPlacement.Target t=MeasuredPlacement.locate(pitch,a);
        boolean tower=a!=null&&CastleGiant.rightTowerStanding(pitch,a.dx,a.dy);
        CastleQuickHand quick=new CastleQuickHand(new FileInputStream(args[0]+"/castle-quick-hand.bin"));
        String[] hand=hasHud?quick.observe(hud):null;
        SpendEvidence spend=SpendEvidence.open(new FileInputStream(args[0]+"/spend-three.bin"));
        int elixir=hasHud?spend.elixir(hud):-1;
        int[] costs={-1,-1,-1,-1};
        if(hasHud)for(int i=0;i<4;i++)costs[i]=spend.cost(hud,i);
        CastleCoach.Advice advice=t==null||!tower?null:CastleCoach.decide(a,g,t.x,t.y,hand,elixir,costs);
        AdviceScreenPoint p=advice==null?null:AdviceScreenPoint.of(advice.x,advice.y,v,w,h,w,h);
        System.out.println("atlas="+(a==null?"none":a.arena+"/"+a.dx+","+a.dy)+" royalGiant="+(g!=null)
            +" tower="+tower+" tile="+(t==null?"none":t.x+","+t.y)+" hud="+Arrays.toString(hand)
            +" elixir="+elixir+" costs="+Arrays.toString(costs)+" physical="+(p==null?"none":p.x+","+p.y));
        if(p==null)throw new AssertionError("no evidence for an actionable tile");
    }
}
