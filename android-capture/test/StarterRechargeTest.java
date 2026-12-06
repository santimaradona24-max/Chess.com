package org.arena.capture;
import java.io.*;
import java.util.zip.GZIPInputStream;

final class StarterRechargeTest {
    public static void main(String[] args)throws Exception{
        SpendEvidence spend=SpendEvidence.open(new FileInputStream(args[0]));
        try(DataInputStream in=new DataInputStream(new GZIPInputStream(new FileInputStream(args[1])))){
            int[] strict={8,-1,9,-1},lower={8,8,9,-1};
            for(int seq=0;seq<strict.length;seq++){
                int[] hud=new int[480*175];
                for(int i=132*480+130;i<168*480;i++)
                    hud[i]=in.readUnsignedByte()<<16|in.readUnsignedByte()<<8|in.readUnsignedByte();
                if(spend.elixir(hud)!=strict[seq]||spend.starterElixir(hud)!=lower[seq])
                    throw new AssertionError("Unexpected Redmi HUD reading at sample "+seq);
                if(seq==1){
                    for(int i=132*480+130;i<158*480;i++){
                        if(i%480>=129&&i%480<=159)hud[i]=0;
                    }
                    if(spend.starterElixir(hud)!=-1)throw new AssertionError("Bar alone cannot verify elixir");
                }
            }
            if(in.read()!=-1)throw new AssertionError("Extra fixture data");
        }
        check(true,10,3,-1);
        check(true,10,5,-1);
        check(false,9,3,-1);
        check(false,10,3,4);
        check(false,10,5,3);
        check(false,10,8,-1);
        check(true,8,3,3);
        System.out.println("Recorded Redmi recharge yields a conservative floor without trusting an obscured number or bar.");
    }
    private static void check(boolean expected,int elixir,int known,int printed){
        if(StarterTactics.affordable(elixir,known,printed)!=expected)
            throw new AssertionError("Bad starter cost gate: "+elixir+"/"+known+"/"+printed);
    }
}

