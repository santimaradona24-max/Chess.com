package org.arena.capture;

import java.io.*;
import java.nio.ByteBuffer;
import java.util.Arrays;

public final class HudOpenSetReplay{
    public static void main(String[] args)throws Exception{
        HudEvidence bank=HudEvidence.open(new FileInputStream(args[0]));
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        int n=in.readInt(),recognized=0,complete=0,four=0;
        for(int i=0;i<n;i++){
            byte[] pixels=new byte[384*806*3];in.readFully(pixels);
            int[] hud=new int[480*175];
            if(!PlayerHud.crop(ByteBuffer.wrap(pixels),384,806,384*3,3,hud))continue;
            recognized++;
            String[] cards=bank.observe(hud);
            if(bank.read(hud)!=null){complete++;System.out.println("open set false hand "+i+" "+Arrays.toString(cards));}
            if(HudEvidence.fourVisible(cards))four++;
        }
        System.out.println("Unknown decks: layout "+recognized+"/"+n+"; false hands "+complete
            +"; 4-slot false hands "+four);
        if(complete>0||four>0)throw new AssertionError("unknown deck admitted");
    }
}
