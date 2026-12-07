package org.arena.capture;
import java.io.*;
import java.util.*;
final class SpendEquivalence {
 static int checksum=0;
 static int[] read(byte[] rgb){
  int[] hud=new int[480*175];
  for(int i=0,m=0;i<hud.length;i++)hud[i]=(rgb[m++]&255)<<16|(rgb[m++]&255)<<8|(rgb[m++]&255);
  return hud;
 }
 static int[] features(SpendEvidence p,int[] im){
  return new int[]{p.elixir(im),p.starterElixir(im),p.elixirAt(im,0),p.elixirAt(im,-10),
      p.cost(im,0),p.cost(im,1),p.cost(im,2),p.cost(im,3),p.affordable(im,new String[]{"?","I","K","E","Y"},p.elixir(im))};
 }
 static int[] features(SpendEvidenceLegacy p,int[] im){
  return new int[]{p.elixir(im),p.starterElixir(im),p.elixirAt(im,0),p.elixirAt(im,-10),
      p.cost(im,0),p.cost(im,1),p.cost(im,2),p.cost(im,3),p.affordable(im,new String[]{"?","I","K","E","Y"},p.elixir(im))};
 }
 static double median(double[] r){Arrays.sort(r);return r[r.length/2];}
 public static void main(String[] args)throws Exception{
  SpendEvidence newer=SpendEvidence.open(new FileInputStream(args[0]));
  SpendEvidenceLegacy old=SpendEvidenceLegacy.open(new FileInputStream(args[0]));
  List<int[]> recorded=new ArrayList<>();
  byte[] b=new byte[480*175*3];int validElixir=0,validPrices=0;
  for(int i=1;i<args.length;i++)try(var in=new BufferedInputStream(new FileInputStream(args[i]))){
    while(in.readNBytes(b,0,b.length)==b.length){
      var hud=read(b);recorded.add(hud);
      int[] fp=features(newer,hud);
      if(!Arrays.equals(fp,features(old,hud)))throw new AssertionError("real frame "+i+":"+recorded.size());
      if(fp[1]>=0)validElixir++;
      for(int k=4;k<=7;k++)if(fp[k]>=0)validPrices++;
    }
  }
  if(recorded.size()<100||validElixir<40||validPrices<100)throw new AssertionError("nonmeaningful oracle data");
  Random rng=new Random(111);
  for(int n=0;n<160;n++){
    int[] h=recorded.get(rng.nextInt(recorded.size())).clone();
    for(int i=0;i<900;i++)h[rng.nextInt(h.length)]=rng.nextInt(1<<24);
    if(!Arrays.equals(features(newer,h),features(old,h)))throw new AssertionError("perturbed "+n);
  }
  for(int n=0;n<2;n++)for(int[] hud:recorded){checksum+=features(newer,hud)[0];checksum+=features(old,hud)[0];}
  double[] nsOld=new double[5],nsNew=new double[5];
  for(int n=0;n<5;n++)for(int i=0;i<2;i++){
    boolean fast=((n+i)&1)==0;
    long started=System.nanoTime();
    for(int[] hud:recorded)checksum+=(fast?features(newer,hud):features(old,hud))[1];
    (fast?nsNew:nsOld)[n]=(System.nanoTime()-started)/1e6;
  }
  System.out.printf(java.util.Locale.ROOT,"exact outputs %d; realHUD=%d; digit=%d; prices=%d; perturbed=160; host median ms old=%.1f new=%.1f checksum=%d%n",
      9*(recorded.size()+160),recorded.size(),validElixir,validPrices,median(nsOld),median(nsNew),checksum);
 }
}
