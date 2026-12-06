package org.arena.hand;
import java.io.*;
import java.util.Arrays;
import java.util.HashSet;

public final class CardArtReplay {
    public static void main(String[] a)throws Exception{
        DataInputStream f=new DataInputStream(new BufferedInputStream(System.in));
        CardArt test=new CardArt();
        int count=f.readInt(),hit=0,partial=0,bad=0,pos=0,neg=0,fp=0;
        for(int i=0;i<count;i++){
            int kind=f.readUnsignedByte();String[] label=f.readUTF().split(" ");
            int[] px=new int[480*175];for(int k=0;k<px.length;k++)px[k]=f.readInt();
            if(kind==0||kind==3){test.add(px,label,kind==3);continue;}
            String[] found=test.read(px);
            boolean complete=!Arrays.asList(found).contains("?")&&new HashSet<>(Arrays.asList(found)).size()==5;
            if(kind==2){neg++;if(complete)fp++;continue;}
            pos++;
            if(complete&&Arrays.equals(label,found))hit++;
            else if(complete){bad++;System.out.println("wrong complete "+i+" "+Arrays.toString(found));}
            else partial++;
        }
        System.out.println("Same game held out: correct="+hit+"/"+pos+" incomplete="+partial
            +" wrong="+bad+"; false complete negatives="+fp+"/"+neg);
        if(bad>0||fp>0)throw new AssertionError("native prototype must not admit a bad hand");
    }
}
