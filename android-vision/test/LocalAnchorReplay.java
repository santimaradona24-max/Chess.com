package org.arena.vision;
import java.io.*;
import java.util.Arrays;

public final class LocalAnchorReplay {
    public static void main(String[] args)throws Exception{
        LocalAnchor bank;
        try(InputStream is=new FileInputStream(args[0])){bank=new LocalAnchor(is);}
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        int n=in.readInt(),seen=0;
        for(int f=0;f<n;f++){
            int[] expected={in.readInt(),in.readInt()};
            int[] rgb=new int[384*806];
            for(int i=0;i<rgb.length;i++)rgb[i]=in.readInt();
            int[] result=bank.register(rgb);
            if(expected[0]==-99)expected=null;
            if(!Arrays.equals(result,expected))throw new AssertionError(f+" "+Arrays.toString(result)+" != "+Arrays.toString(expected));
            if(result!=null)seen++;
        }
        System.out.println(n+" frames, "+seen+" registered: exact Python/Java parity.");
    }
}
