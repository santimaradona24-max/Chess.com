package org.arena.capture;
import java.io.*;
final class TvBridgeMotionProbe{
 public static void main(String[] a)throws Exception{
  int fps=Integer.parseInt(a[0]);double speed=Double.parseDouble(a[1]);
  int[] world=new int[384*806];byte[] raw=new byte[384*854*3];
  BridgeContact b=new BridgeContact();InputStream in=new BufferedInputStream(System.in);
  for(int i=0;in.readNBytes(raw,0,raw.length)==raw.length;i++){
   // Approximation for offline TV only; intentionally only samples bridge band, never chooses a tile.
   for(int y=250;y<420;y++){
    int source=(int)Math.round(1.085526*y+82.638);
    for(int x=29;x<355;x++){
     int at=(source*384+x)*3;
     world[y*384+x]=((raw[at]&255)<<16)|((raw[at+1]&255)<<8)|(raw[at+2]&255);
    }
   }
   int reply=b.observe(world,0,0,1,Math.round(i*speed*1000/fps));
   System.out.printf("%d,%.3f,%d%n",i,i/(double)fps,reply);
  }
 }
}
