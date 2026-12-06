package org.arena.capture;
import java.io.*;

public final class SpendReplay{
    public static void main(String[] args)throws Exception{
        SpendEvidence proof=SpendEvidence.open(new FileInputStream(args[0]));
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        int n=in.readInt(),neg=0,valid=0,cert=0,prices=0;
        for(int i=0;i<n;i++){
            int kind=in.readUnsignedByte(),elixir=in.readByte();
            int[] cost=new int[4];
            for(int k=0;k<4;k++)cost[k]=in.readByte();
            int[] rgb=new int[480*175];
            for(int j=0;j<rgb.length;j++)rgb[j]=(in.readUnsignedByte()<<16)|(in.readUnsignedByte()<<8)|in.readUnsignedByte();
            int found=proof.elixirAt(rgb,0);
            if(elixir!=found)throw new AssertionError("elixir "+i+" "+elixir+" "+found);
            if(kind==1){if(found!=-1||proof.elixir(rgb)!=-1)throw new AssertionError();neg++;}
            else {valid++;if(found>=0)cert++;}
            for(int k=0;k<4;k++){
                int actual=proof.cost(rgb,k);
                if(actual!=cost[k])throw new AssertionError("cost "+i+"/"+k+" "+cost[k]+" "+actual);
                if(kind==0&&actual>0)prices++;
            }
        }
        System.out.println("Elixir and cost parity on "+n+" HUDs; levels="+cert+"/"+valid+
            " prices="+prices+"/"+valid*4+" negative elixir="+neg+"/"+neg);
    }
}
