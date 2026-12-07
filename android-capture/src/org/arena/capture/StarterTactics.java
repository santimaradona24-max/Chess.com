package org.arena.capture;

import java.io.*;
import java.util.Arrays;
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
    private static final int[] TERRAIN_X={135,184,300,136,248};
    private static final int[] TERRAIN_Y={278,300,311,404,412};
    private final int[][] channel=new int[3][16];
    private final int[] tone=new int[3],lower=new int[3],upper=new int[3];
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
            ||pose.dx<-6||pose.dx>6||pose.dy<-6||pose.dy>6||hud==null||pitch==null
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
        boolean normalize=coherentTerrainTone(pitch,pose);
        if(!unchanged(pitch,pose,20,364,238,341,38,180,normalize))return no("upper-field");
        // Guard the wooden bridges independently; don't impose an
        // empty-water match over the animated center of the river.
        if(!unchanged(pitch,pose,48,104,341,376,38,56,false))return no("bridge-west");
        if(!unchanged(pitch,pose,272,336,341,376,38,56,false))return no("bridge-east");
        if(!unchanged(pitch,pose,20,364,376,566,38,555,normalize))return no("lower-field");
        if(!unchanged(pitch,pose,targetX-8,targetX+9,targetY-8,targetY+9,35,25,normalize))return no("tile");
        int[] slot={-1};
        hand.observe(hud,slot);
        if(slot[0]<0)return no("card");
        if(!affordable(elixir,cost,spend.cost(hud,slot[0])))return no("price");
        gate="candidate";
        return new CastleCoach.Advice(slot[0],targetX+pose.dx,targetY+pose.dy,giant?"Gigante":"Caballero",true);
    }
    /**
     * Arena 10. Mitad rival/propia y lado izquierdo/derecho donde el campo ya no
     * coincide con el campo vacío registrado (bits 1, 2, 4, 8 como en FreePlay).
     * Devuelve -1 si la escena no permite comparar. No identifica qué tropa es.
     */
    int fieldActivity(ArenaAtlas.Vote pose,int[] pitch,boolean wide){
        if(!wide||pose==null||!"starter".equals(pose.arena)
            ||pose.dx<-6||pose.dx>6||pose.dy<-6||pose.dy>6||pitch==null||pitch.length!=384*806)return -1;
        boolean normalize=coherentTerrainTone(pitch,pose);
        int bits=0;
        if(!unchanged(pitch,pose,20,192,238,341,38,90,normalize))bits|=1;
        if(!unchanged(pitch,pose,192,364,238,341,38,90,normalize))bits|=2;
        if(!unchanged(pitch,pose,20,192,376,566,38,278,normalize))bits|=4;
        if(!unchanged(pitch,pose,192,364,376,566,38,278,normalize))bits|=8;
        if(!unchanged(pitch,pose,48,104,341,376,38,56,false))bits|=FreePlay.BRIDGE_LEFT;
        if(!unchanged(pitch,pose,272,336,341,376,38,56,false))bits|=FreePlay.BRIDGE_RIGHT;
        return bits;
    }
    boolean selectionTint(ArenaAtlas.Vote pose,int[] pitch,boolean wide){
        return wide&&pose!=null&&"starter".equals(pose.arena)
            &&StarterSelection.tinted(clear,TOP,pitch,pose.dx,pose.dy);
    }
    static boolean measuredOpeningTile(int x,int y){
        return (x==X&&y==Y)||(x==245&&y==549);
    }
    /** The stored board is also a match on a standing tower or forbidden
     * terrain. This texture check is restricted to the two measured opening cells. */
    boolean tileClear(ArenaAtlas.Vote pose,int[] pitch,boolean wide,int x,int y){
        if(!measuredOpeningTile(x,y)||!wide||pose==null||!"starter".equals(pose.arena)
            ||pose.dx<-6||pose.dx>6||pose.dy<-6||pose.dy>6||pitch==null||pitch.length!=384*806)return false;
        boolean normalize=coherentTerrainTone(pitch,pose);
        return unchanged(pitch,pose,x-8,x+9,y-8,y+9,35,25,normalize);
    }
    static boolean affordable(int elixir,int knownCost,int visibleCost){
        if((knownCost!=3&&knownCost!=5)||elixir<knownCost||elixir>10)return false;
        // Only the starter policy calls this after strong unique card-art
        // recognition on a registered field. A read that contradicts the card
        // still blocks advice. An unreadable digit cannot make a 3/5-cost
        // card unaffordable when the current HUD independently confirms 10.
        return visibleCost==knownCost||(elixir==10&&visibleCost==-1);
    }
    // Scene registration already succeeded. A small, coherent RGB offset in
    // five separated patches of the grass can come from display/video color.
    // An occupied/local patch throws off consensus rather than broadening an
    // empty-field gate. Bridges keep their own original unnormalized limits.
    private boolean coherentTerrainTone(int[] pitch,ArenaAtlas.Vote pose){
        Arrays.fill(tone,0);Arrays.fill(lower,32);Arrays.fill(upper,-32);
        for(int region=0;region<TERRAIN_X.length;region++){
            int i=0,cx=TERRAIN_X[region],cy=TERRAIN_Y[region];
            for(int y=cy-6;y<=cy+6;y+=4)for(int x=cx-6;x<=cx+6;x+=4){
                int a=clear[(y-TOP)*WIDTH+x],b=pitch[(y+pose.dy)*WIDTH+x+pose.dx];
                channel[0][i]=(b>>>16&255)-(a>>>16&255);
                channel[1][i]=(b>>>8&255)-(a>>>8&255);
                channel[2][i++]=(b&255)-(a&255);
            }
            for(int c=0;c<3;c++){
                Arrays.sort(channel[c]);
                int median=(channel[c][7]+channel[c][8])/2;
                if(Math.abs(median)>14)return false;
                lower[c]=Math.min(lower[c],median);upper[c]=Math.max(upper[c],median);
                if(upper[c]-lower[c]>5)return false;
                tone[c]+=median;
            }
        }
        for(int c=0;c<3;c++)tone[c]=Math.round(tone[c]/(float)TERRAIN_X.length);
        return tone[0]>=2&&tone[0]<=9&&tone[1]>=7&&tone[1]<=14&&tone[2]>=4&&tone[2]<=12;
    }
    private boolean unchanged(int[] pitch,ArenaAtlas.Vote pose,int x0,int x1,int y0,int y1,
                              int threshold,int maximum,boolean normalize){
        int dr=normalize?tone[0]:0,dg=normalize?tone[1]:0,db=normalize?tone[2]:0;
        int changes=0;
        for(int y=y0;y<y1;y++)for(int x=x0;x<x1;x++){
            int a=clear[(y-TOP)*WIDTH+x],b=pitch[(y+pose.dy)*WIDTH+x+pose.dx];
            if((Math.abs((a>>>16&255)-(b>>>16&255)+dr)>threshold
                ||Math.abs((a>>>8&255)-(b>>>8&255)+dg)>threshold
                ||Math.abs((a&255)-(b&255)+db)>threshold)&&++changes>maximum)return false;
        }
        return true;
    }
}



