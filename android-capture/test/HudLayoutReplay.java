package org.arena.capture;
import java.nio.ByteBuffer;
import java.io.*;

public final class HudLayoutReplay {
    public static void main(String[] args)throws Exception{
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        int n=in.readInt(),ok=0;boolean negative=Boolean.parseBoolean(args[0]);int[] hud=new int[480*175];
        for(int i=0;i<n;i++){
            byte[] raw=new byte[384*806*3];
            in.readFully(raw);
            if(PlayerHud.crop(ByteBuffer.wrap(raw),384,806,384*3,3,hud))ok++;
        }
        System.out.println("HUD registration="+ok+"/"+n+" expectedLayout="+!negative);
        if(negative&&ok!=0)throw new AssertionError("spectator layout admitted");
        if(!negative&&ok==0)throw new AssertionError("no confirmed layout");
    }
}
