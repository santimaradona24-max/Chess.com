package org.arena.vision;

import java.io.*;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ArenaAtlasReplay {
    static void yes(boolean b){if(!b)throw new AssertionError("scene continuity");}
    public static void main(String[] args)throws Exception{
        Map<String,LocalAnchor> banks=new LinkedHashMap<>();
        for(String id:new String[]{"castle","dungeon","metal"}){
            try(InputStream f=new FileInputStream(args[0]+"/"+id+".bin")){banks.put(id,new LocalAnchor(f));}
        }
        ArenaAtlas atlas=new ArenaAtlas(banks);
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        int n=in.readInt(),recognized=0;
        for(int i=0;i<n;i++){
            String expected=in.readUTF();
            int x=in.readInt(),y=in.readInt();
            int[] pixels=new int[384*806];
            for(int k=0;k<pixels.length;k++)pixels[k]=in.readInt();
            ArenaAtlas.Vote actual=atlas.read(pixels);
            if(expected.isEmpty())yes(actual==null);
            else{
                if(actual==null||!expected.equals(actual.arena)||actual.dx!=x||actual.dy!=y)
                    throw new AssertionError(i+":"+expected+" "+x+","+y+" vs "+
                        (actual==null?"none":actual.arena+" "+actual.dx+","+actual.dy));
                recognized++;
            }
        }
        ArenaAtlas.Tracker t=new ArenaAtlas.Tracker();
        ArenaAtlas.Vote c=new ArenaAtlas.Vote("castle",0,1),m=new ArenaAtlas.Vote("metal",1,-1);
        yes(t.observe(c,1000)==null);
        yes(t.observe(c,1100)==c);
        yes(t.observe(m,1200)==null);
        yes(t.observe(c,1199)==null);
        yes(t.observe(m,1300)==m);
        yes(t.observe(null,1400)==null);
        yes(t.observe(m,1500)==null);
        yes(t.observe(m,3200)==null);
        yes(t.observe(m,3300)==m);
        System.out.println(n+" later recorded frames, "+recognized+" unique registrations; 9 continuity checks passed.");
    }
}
