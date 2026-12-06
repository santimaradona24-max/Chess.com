package org.arena.capture;

import java.io.*;
import java.util.zip.GZIPInputStream;
import org.arena.vision.ArenaAtlas;

/** Conservative ground opening after the starter board and both hands settle. */
final class StarterTactics {
    private static final int WIDTH=384, TOP=230, BOTTOM=575;
    // Two starter recordings agree on the land seams x=151/172/192
    // and y=369/384/398/414/429/444/459. Put the marker inside row 6,
    // column 2 left of the central king-tower axis, rather than on a seam.
    private static final int X=162,Y=452;
    private final int[] clear=new int[(BOTTOM-TOP)*WIDTH];
    private final CastleQuickHand hand;
    private final boolean giant;
    private String gate="not-read";
    String diagnosticGate(){return gate;}
    private CastleCoach.Advice no(String stage){gate=stage;return null;}

    StarterTactics(InputStream in)throws IOException{this(in,false);}
    StarterTactics(InputStream in,boolean giant)throws IOException{
        this.giant=giant;
        try(DataInputStream d=new DataInputStream(new BufferedInputStream(new GZIPInputStream(in)))){
            if(d.readInt()!=0x41535431)throw new IOException("invalid starter bank");
            for(int i=0;i<clear.length;i++)clear[i]=d.readUnsignedByte()<<16|d.readUnsignedByte()<<8|d.readUnsignedByte();
            hand=giant?new CastleQuickHand(d,new String[]{"minions","giant","mini-pekka","musketeer"},1):
                new CastleQuickHand(d,new String[]{"knight","arrows","musketeer","mini-pekka"},0);
        }
    }
    CastleCoach.Advice evaluate(ArenaAtlas.Vote pose,int[] pitch,int[] hud,
                                SpendEvidence spend,int elixir,boolean wide){
        int targetX=giant?245:X,targetY=giant?549:Y,cost=giant?5:3;
        if(!wide||pose==null||!"starter".equals(pose.arena)
            ||Math.abs(pose.dx)>6||Math.abs(pose.dy)>6||hud==null||pitch==null
            ||pitch.length!=384*806||spend==null)return no("input");
        if(elixir<(giant?10:8)||elixir>10)return no("elixir");
        if(MetalTactics.selectedCard(hud))return no("selection");
        if(giant){
            boolean possibleCost=false;
            for(int i=0;i<4;i++){
                int read=spend.cost(hud,i);
                if(read==cost||read<0){possibleCost=true;break;}
            }
            if(!possibleCost)return no("price-screening");
        }
        // The first play is optional pressure, not a forced cycle. If either
        // side has an unfamiliar active unit/effect, never invent a tactical answer.
        if(!unchanged(pitch,pose,20,364,238,341,38,180))return no("upper-field");
        // Guard the wooden bridges independently; don't impose an
        // empty-water match over the animated center of the river.
        if(!unchanged(pitch,pose,48,104,341,376,38,56))return no("bridge-west");
        if(!unchanged(pitch,pose,272,336,341,376,38,56))return no("bridge-east");
        if(!unchanged(pitch,pose,20,364,376,566,38,555))return no("lower-field");
        if(!unchanged(pitch,pose,targetX-8,targetX+9,targetY-8,targetY+9,35,25))return no("tile");
        int[] slot={-1};
        hand.observe(hud,slot);
        if(slot[0]<0)return no("card");
        if(!affordable(elixir,cost,spend.cost(hud,slot[0])))return no("price");
        gate="candidate";
        return new CastleCoach.Advice(slot[0],targetX+pose.dx,targetY+pose.dy,giant?"Gigante":"Caballero",true);
    }
    static boolean affordable(int elixir,int knownCost,int visibleCost){
        if((knownCost!=3&&knownCost!=5)||elixir<knownCost||elixir>10)return false;
        // Only the starter policy calls this after strong unique card-art
        // recognition on a registered field. A read that contradicts the card
        // still blocks advice. An unreadable digit cannot make a 3/5-cost
        // card unaffordable when the current HUD independently confirms 10.
        return visibleCost==knownCost||(elixir==10&&visibleCost==-1);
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


