package org.arena.capture;
import java.io.*;
import java.util.Arrays;

public final class HudCacheTest {
    static void yes(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        HudEvidence reader=HudEvidence.open(new FileInputStream(args[0]));
        DataInputStream f=new DataInputStream(new BufferedInputStream(System.in));
        int[] rgb=new int[480*175];
        for(int i=0;i<rgb.length;i++)rgb[i]=(f.readUnsignedByte()<<16)|(f.readUnsignedByte()<<8)|f.readUnsignedByte();
        String[] original=reader.observe(rgb);
        yes(CastleCoach.castleHand(original));
        yes(reader.freshReads()==1);
        int[] changed=rgb.clone();
        // Spend meter altered without touching the card pixels.
        changed[160*480+350]^=0x000040;
        yes(Arrays.equals(original,reader.observe(changed))&&reader.freshReads()==1);
        String[] result=reader.observe(changed);
        result[3]="?";
        yes(Arrays.equals(original,reader.observe(changed)));
        // Blank one real held slot to mimic drag. It must no longer cache the old hand.
        for(int y=29;y<=128;y++)Arrays.fill(changed,y*480+296,y*480+340,0x0b3755);
        yes(!CastleCoach.castleHand(reader.observe(changed))&&reader.freshReads()==2);
        yes(Arrays.equals(original,reader.observe(rgb))&&reader.freshReads()==3);
        // Preview timer is independent of the elixir; it always invalidates art cache.
        rgb[150*480+40]^=0x000008;
        reader.observe(rgb);
        yes(reader.freshReads()==4);
        System.out.println("Cache verified on a real held-out hand: exact reuse, fresh elixir area, drag and countdown invalidations.");
    }
}
