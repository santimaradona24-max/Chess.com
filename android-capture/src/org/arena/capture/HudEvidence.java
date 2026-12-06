package org.arena.capture;

import java.io.*;
import java.util.Arrays;
import java.util.HashSet;
import java.util.zip.GZIPInputStream;
import org.arena.hand.CardArt;

/** Diagnostic only. Full hand = four distinct hand cards + a distinct visible preview. */
final class HudEvidence {
    private final CardArt reader;
    // Worker-owned. This is never used as proof of elixir, cost, turn, or scene.
    private int[] lastArt;
    private String[] lastCards;
    private int freshReads;
    private HudEvidence(CardArt reader){this.reader=reader;}
    static HudEvidence open(InputStream bank)throws IOException{
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new GZIPInputStream(bank)))){
            if(in.readInt()!=0x41485544)throw new IOException("bad HUD bank");
            int count=in.readUnsignedShort();
            if(count<1||count>40)throw new IOException("bad reference count");
            CardArt reader=new CardArt();
            int[] rgb=new int[PlayerHud.WIDTH*PlayerHud.HEIGHT];
            byte[] bytes=new byte[rgb.length*3];
            for(int n=0;n<count;n++){
                int bridge=in.readUnsignedByte();
                if(bridge>1)throw new IOException("bad bridge");
                String[] labels=new String[5];
                for(int i=0;i<5;i++){
                    char c=(char)in.readUnsignedByte();
                    if(c!='?'&&(c<'A'||c>'Z'))throw new IOException("bad reference label");
                    labels[i]=String.valueOf(c);
                }
                in.readFully(bytes);
                for(int i=0,j=0;i<rgb.length;i++,j+=3)
                    rgb[i]=((bytes[j]&255)<<16)|((bytes[j+1]&255)<<8)|(bytes[j+2]&255);
                reader.add(rgb,labels,bridge==1);
            }
            if(in.read()!=-1)throw new IOException("trailing bank data");
            return new HudEvidence(reader);
        }
    }
    String[] observe(int[] hud){
        if(hud==null||hud.length!=PlayerHud.WIDTH*PlayerHud.HEIGHT)throw new IllegalArgumentException();
        if(lastArt!=null&&sameVisibleArt(lastArt,hud))return lastCards.clone();
        lastCards=reader.read(hud);
        if(lastArt==null)lastArt=hud.clone();else System.arraycopy(hud,0,lastArt,0,hud.length);
        freshReads++;
        return lastCards.clone();
    }
    private static boolean sameVisibleArt(int[] a,int[] b){
        // All five CardArt crop-offset windows, plus its countdown guard.
        // Elixir and cost are re-read separately; never cache affordability.
        return sameRegion(a,b,119,431,28,129)&&sameRegion(a,b,13,77,105,175);
    }
    private static boolean sameRegion(int[] a,int[] b,int left,int right,int top,int bottom){
        for(int y=top;y<bottom;y++)for(int x=left;x<right;x++){
            int i=y*PlayerHud.WIDTH+x;
            if(a[i]!=b[i])return false;
        }
        return true;
    }
    int freshReads(){return freshReads;}
    static boolean fourVisible(String[] cards){
        if(cards==null||cards.length!=5)return false;
        HashSet<String> unique=new HashSet<>();
        for(int i=1;i<cards.length;i++)
            if(cards[i]==null||cards[i].equals("?")||!unique.add(cards[i]))return false;
        return true;
    }
    static boolean complete(String[] cards){
        return cards!=null&&cards.length==5&&!Arrays.asList(cards).contains("?")
            &&!Arrays.asList(cards).contains(null)&&new HashSet<>(Arrays.asList(cards)).size()==5;
    }
    String[] read(int[] hud){
        String[] cards=observe(hud);
        return complete(cards)?cards:null;
    }
}
