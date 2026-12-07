// Offline audit only. Decode frames locally; do not package this probe with Arena.
package org.arena.capture;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import org.arena.vision.ArenaAtlas;
import org.arena.vision.LocalAnchor;
final class TilePlaybackProbe{
 public static void main(String[] a)throws Exception{
  int w=480,h=1093,rb=w*4;
  byte[] raw=new byte[rb*h];int[] world=new int[384*806],hud=new int[480*175];
  ByteBuffer bytes=ByteBuffer.wrap(raw);var sampler=new FieldSampler();
  Map<String,LocalAnchor> anchors=new LinkedHashMap<>();
  for(String name:new String[]{"starter","castle","metal","dungeon"})
   anchors.put(name,new LocalAnchor(new FileInputStream(a[0]+"/"+name+".bin")));
  var atlas=new ArenaAtlas(anchors);var tracking=new ArenaAtlas.Tracker();
  var rules=new StarterTactics(new FileInputStream(a[0]+"/starter-tactics.bin.gz"));
  var spend=SpendEvidence.open(new FileInputStream(a[0]+"/spend-with-starter.bin"));
  var hand=new StarterDeckHand(new FileInputStream(a[1]));
  long t0=Math.round(1000*Double.parseDouble(a[2]));int fps=Integer.parseInt(a[3]),cadence=Integer.parseInt(a[4]);
  long last=-100000;boolean wide=false;
  BufferedInputStream src=new BufferedInputStream(System.in);
  System.out.println("t_ms,arena,dx,dy,stable,hud,elixir,drag,tint,red_activity_bits,minions_slot,mini_slot,own_left_79_377,own_left_79_391,own_left_79_414,enemy_left_79_332,own_tower_79_482,center_162_452");
  for(int i=0;src.readNBytes(raw,0,raw.length)==raw.length;i++){
   long now=t0+Math.round(i*1000./fps);
   if(now-last<cadence)continue;last=now;
   var view=PlayerHud.viewport(bytes,w,h,rb,4);
   if(view==null||!sampler.sample(bytes,w,h,rb,4,view,world,wide?230:315,665)){
     tracking.observe(null,now);wide=false;System.out.println(now+",none");continue;
   }
   var pose=atlas.read(world);var stable=tracking.observe(pose,now);
   boolean hudRead=PlayerHud.crop(bytes,rb,4,hud,true,view);
   int eli=hudRead?spend.starterElixir(hud):-1,min=-1,mini=-1;
   if(hudRead)for(int k=0;k<4;k++){
    var card=hand.confirmedSlot(hud,k,spend.cost(hud,k));
    if(card==DeckDecision.Card.MINIONS)min=k+1;
    if(card==DeckDecision.Card.MINI)mini=k+1;
   }
   boolean tint=rules.selectionTint(pose,world,wide);
   boolean drag=hudRead&&ExactHudSelection.selectedCard(hud);
   int active=rules.fieldActivity(pose,world,wide);
   System.out.printf("%d,%s,%d,%d,%b,%b,%d,%b,%b,%d,%d,%d",now,pose==null?"none":pose.arena,
     pose==null?0:pose.dx,pose==null?0:pose.dy,stable!=null,hudRead,eli,drag,tint,active,min,mini);
   for(int[] point:new int[][]{{79,377},{79,391},{79,414},{79,332},{79,482},{162,452}})
    System.out.print(","+rules.tileClear(pose,world,wide,point[0],point[1]));
   System.out.println();
   wide=pose!=null&&"starter".equals(pose.arena);
  }
 }
}
