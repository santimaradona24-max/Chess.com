package org.arena.vision;
import java.io.*;
import java.util.Arrays;
public final class FieldCheckReplay {
    public static void main(String[] args)throws Exception{
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        int count=in.readInt(),shown=0;
        for(int n=0;n<count;n++){
            int[] expected={in.readInt(),in.readInt(),in.readInt()};
            int[] pixels=new int[384*806];
            for(int i=0;i<pixels.length;i++)pixels[i]=in.readInt();
            int[] p=FieldCheck.landmarks(pixels);
            if(p!=null)shown++;
            if(p==null&&expected[0]==-1)continue;
            if(!Arrays.equals(expected,p))throw new AssertionError(n+": "+Arrays.toString(expected)+" != "+Arrays.toString(p));
        }
        System.out.println(count+" real frames, "+shown+" partial layouts, exact Python/Java parity.");
    }
}
