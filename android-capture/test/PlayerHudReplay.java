package org.arena.capture;

import java.io.*;
import java.nio.ByteBuffer;
import java.util.Arrays;
import org.arena.hand.DeckResolver;

public final class PlayerHudReplay {
    public static void main(String[] args)throws Exception{
        HudEvidence bank=HudEvidence.open(new FileInputStream(args[0]));
        SpendEvidence proof=SpendEvidence.open(new FileInputStream(args[1]));
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        int count=in.readInt(),ok=0,pos=0,neg=0,fp=0,miss=0,wrong=0,layoutReject=0,spendFrames=0,spendSlots=0,visible=0,fourWrong=0,fourAffordable=0;
        int[] hud=new int[480*175];
        DeckResolver decks=DeckResolver.diagnostics();
        java.util.ArrayList<Long> times=new java.util.ArrayList<>();
        for(int j=0;j<count;j++){
            int kind=in.readUnsignedByte(),w=in.readUnsignedShort(),h=in.readUnsignedShort();
            String answer=in.readUTF();
            byte[] pixels=new byte[w*h*3];in.readFully(pixels);
            int stride=w*4+20; byte[] padded=new byte[16+(h-1)*stride+w*4];
            for(int y=0,i=0;y<h;y++)for(int x=0;x<w;x++,i+=3)
                System.arraycopy(pixels,i,padded,16+y*stride+x*4,3);
            ByteBuffer buffer=ByteBuffer.wrap(padded);buffer.position(16);
            long started=System.nanoTime();
            boolean crop=PlayerHud.crop(buffer,w,h,stride,4,hud);
            if (PlayerHud.crop(buffer.duplicate().limit(padded.length-2),w,h,stride,4,hud))
                throw new AssertionError("short last RGB pixel accepted");
            if(kind==2){
                if(crop)throw new AssertionError("unsupported geometry accepted "+j);
                layoutReject++;continue;
            }
            String[] observed=crop?bank.observe(hud):null;
            String[] found=observed!=null&&!Arrays.asList(observed).contains("?")
                &&new java.util.HashSet<>(Arrays.asList(observed)).size()==5?observed:null;
            if(kind==1){neg++;if(found!=null)fp++;continue;}
            int actual=proof.elixir(hud),expected=in.readByte();
            if(crop&&actual!=-1&&expected!=-1&&actual!=expected)
                throw new AssertionError("wrong elixir "+j+": "+expected+"/"+actual);
            int mask=crop?proof.affordable(hud,found,actual):0;
            times.add(System.nanoTime()-started);
            if(HudEvidence.fourVisible(observed)){
                boolean same=String.join("",Arrays.copyOfRange(observed,1,5)).equals(answer.substring(1));
                if(same)visible++;
                else fourWrong++;
                if(same&&proof.affordable(hud,observed,actual)!=0)fourAffordable++;
            }
            if(mask!=0){
                spendFrames++;spendSlots+=Integer.bitCount(mask);
                for(int i=0;i<4;i++)if((mask&(1<<i))!=0&&expected!=-1
                    &&SpendEvidence.expectedCost(answer.substring(i+1,i+2))>expected)
                    throw new AssertionError("certified unaffordable slot "+j+" "+i);
            }
            pos++;
            if(found==null)miss++;
            else if(String.join("",found).equals(answer)){
                ok++;
                if(args.length>2&&!args[2].equals(decks.match(found)))
                    throw new AssertionError("valid hand assigned to wrong deck "+j);
            }
            else{wrong++;System.out.println("incorrect "+j+" "+answer+" "+Arrays.toString(found));}
        }
        System.out.println("correct="+ok+"/"+pos+" abstentions="+miss+" incorrect="+wrong
            +" four visible correct="+visible+" four wrong="+fourWrong+" four-only actionable="+fourAffordable
            +" with affordable verified="+spendFrames+" verified slots="+spendSlots
            +" false hands="+fp+"/"+neg+" unsupported geometry rejected="+layoutReject);
        if(!times.isEmpty()){
            java.util.Collections.sort(times);
            System.out.printf(java.util.Locale.US,"JVM host ms, p50=%.1f p95=%.1f%n",
                times.get((times.size()-1)/2)/1e6,times.get((int)(.95*(times.size()-1)))/1e6);
        }
        if(wrong!=0||fp!=0||ok==0)throw new AssertionError("HUD check failed");
    }
}
