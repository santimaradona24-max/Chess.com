package org.arena.capture;

import java.io.*;
import java.util.zip.GZIPInputStream;
import org.arena.vision.ArenaAtlas;

/** Conservative ground opening after the starter board and both hands settle. */
final class StarterTactics {
    private static final int WIDTH=384, TOP=230, BOTTOM=575, X=157,Y=445;
    private final int[] clear=new int[(BOTTOM-TOP)*WIDTH];
    private final CastleQuickHand hand;

    StarterTactics(InputStream in)throws IOException{
        try(DataInputStream d=new DataInputStream(new BufferedInputStream(new GZIPInputStream(in)))){
            if(d.readInt()!=0x41535431)throw new IOException("invalid starter bank");
            for(int i=0;i<clear.length;i++)clear[i]=d.readUnsignedByte()<<16|d.readUnsignedByte()<<8|d.readUnsignedByte();
            hand=new CastleQuickHand(d,new String[]{"knight","arrows","musketeer","mini-pekka"},0);
        }
    }
    CastleCoach.Advice evaluate(ArenaAtlas.Vote pose,int[] pitch,int[] hud,
                                SpendEvidence spend,int elixir,boolean wide){
        if(!wide||pose==null||!"starter".equals(pose.arena)
            ||Math.abs(pose.dx)>6||Math.abs(pose.dy)>6||hud==null||pitch==null
            ||pitch.length!=384*806||elixir<8||elixir>10||spend==null
            ||MetalTactics.selectedCard(hud))return null;
        // The first play is optional pressure, not a forced cycle. If either
        // side has an unfamiliar active unit/effect, never invent a tactical answer.
        if(!unchanged(pitch,pose,20,364,238,341,38,180)
             ||!unchanged(pitch,pose,20,364,376,566,38,555)
             ||!unchanged(pitch,pose,X-8,X+9,Y-8,Y+9,35,25))return null;
        int[] slot={-1};
        hand.observe(hud,slot);
        if(slot[0]<0||spend.cost(hud,slot[0])!=3)return null;
        return new CastleCoach.Advice(slot[0],X+pose.dx,Y+pose.dy,"Caballero",true);
    }
    private boolean unchanged(int[] pitch,ArenaAtlas.Vote pose,int x0,int x1,int y0,int y1,
                              int threshold,int maximum){
        int changes=0;
        for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++){
            int a=clear[(y-TOP)*WIDTH+x],b=pitch[(y+pose.dy)*WIDTH+x+pose.dx];
            if((Math.abs((a>>>16&255)-(b>>>16&255))>threshold
                ||Math.abs((a>>>8&255)-(b>>>8&255))>threshold
                ||Math.abs((a&255)-(b&255))>threshold)&&++changes>maximum)return false;
        }
        return true;
    }
}
