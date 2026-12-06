package org.arena.capture;

import java.io.*;
import java.util.LinkedHashMap;
import java.util.Map;
import java.nio.ByteBuffer;
import org.arena.vision.ArenaAtlas;
import org.arena.vision.LocalAnchor;

public final class ViewportAtlasReplay{
    public static void main(String[] args)throws Exception{
        Map<String,LocalAnchor> banks=new LinkedHashMap<>();
        for(String id:new String[]{"castle","dungeon","metal"})
            try(InputStream f=new FileInputStream(args[0]+"/"+id+".bin")){banks.put(id,new LocalAnchor(f));}
        ArenaAtlas atlas=new ArenaAtlas(banks);
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        int n=in.readInt(),base=0,bordered=0,unaligned=0;
        for(int i=0;i<n;i++){
            String scene=in.readUTF();
            byte[] original=new byte[384*806*3];in.readFully(original);
            int[] px=new int[384*806];
            if(!FrameStamp.unpack(ByteBuffer.wrap(original),384,806,384*3,3,px))throw new AssertionError();
            ArenaAtlas.Vote a=atlas.read(px);
            if(a!=null){base++;if(!scene.equals(a.arena))throw new AssertionError("wrong base");}
            byte[] inset=new byte[384*876*3];System.arraycopy(original,0,inset,35*384*3,original.length);
            ByteBuffer raw=ByteBuffer.wrap(inset);
            if(!FrameStamp.unpack(raw,384,876,384*3,3,px))throw new AssertionError();
            if(atlas.read(px)!=null)unaligned++;
            PlayerHud.Viewport area=PlayerHud.viewport(raw,384,876,384*3,3);
            if(area==null)throw new AssertionError("lost viewport "+i);
            if(!FrameStamp.unpack(raw,384,876,384*3,3,px,area.x,area.y,area.w,area.h))throw new AssertionError();
            ArenaAtlas.Vote b=atlas.read(px);
            if(b!=null)bordered++;
            if((a==null)!=(b==null)||(a!=null&&(!a.arena.equals(b.arena)||Math.abs(a.dx-b.dx)>1||Math.abs(a.dy-b.dy)>1)))
                throw new AssertionError("reframing changed scene registration "+i);
        }
        System.out.println("Known scenes: ordinary "+base+"/"+n+", bars uncorrected "+unaligned+"/"+n
            +", bars removed within calibration tolerance "+bordered+"/"+n);
        if(base==0)throw new AssertionError("test lacks positives");
    }
}
