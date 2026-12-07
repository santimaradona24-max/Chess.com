package org.arena.capture;
import java.io.*;
import java.nio.ByteBuffer;
final class HudDump {
 public static void main(String[] args)throws Exception{
  int w=480,h=1093,stride=w*4;
  byte[] src=new byte[stride*h];
  ByteBuffer raw=ByteBuffer.wrap(src);
  var in=new BufferedInputStream(System.in);
  var out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(args[0])));
  int[] hud=new int[480*175];
  int checked=0,frame=-1;
  while(in.readNBytes(src,0,src.length)==src.length){
   frame++;
   if(PlayerHud.crop(raw,w,h,stride,4,hud)){
    for(int p:hud){out.write(p>>16);out.write(p>>8);out.write(p);}
    System.out.println(checked+","+frame);checked++;
   }
  }
  out.close();
 }
}
