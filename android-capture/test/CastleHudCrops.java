package org.arena.capture;

import java.io.*;
import java.nio.ByteBuffer;

public final class CastleHudCrops {
    public static void main(String[] args)throws Exception{
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in));
        DataOutputStream out=new DataOutputStream(new BufferedOutputStream(System.out));
        int count=in.readInt();out.writeInt(count);
        byte[] raw=new byte[384*806*3];
        int[] hud=new int[480*175];
        for(int i=0;i<count;i++){
            int id=in.readUnsignedShort();in.readFully(raw);
            out.writeShort(id);
            boolean present=PlayerHud.crop(ByteBuffer.wrap(raw),384,806,384*3,3,hud);
            out.writeBoolean(present);
            if(present)for(int px:hud){
                out.writeByte(px>>16);out.writeByte(px>>8);out.writeByte(px);
            }
        }
        out.flush();
    }
}
