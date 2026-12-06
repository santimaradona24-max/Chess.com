package org.arena.capture;

import org.arena.vision.ArenaAtlas;
import org.arena.vision.CastleGiant;
import org.arena.vision.LocalAnchor;
import org.arena.vision.MeasuredPlacement;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;

public final class CastleCoachReplay {
    public static void main(String[] args)throws Exception{
        String data=args[0], atlasFiles=args[1];
        boolean foreign=Arrays.asList(args).contains("foreign");
        boolean expanded=Arrays.asList(args).contains("expanded");
        CastleQuickHand quick=Arrays.asList(args).contains("quick")
            ?new CastleQuickHand(new FileInputStream(data+"/castle-quick-hand.bin")):null;
        HudEvidence hand=HudEvidence.open(new FileInputStream(data+"/hud-three.bin.gz"));
        SpendEvidence spend=SpendEvidence.open(new FileInputStream(data+"/spend-three.bin"));
        CastleGiant giant=new CastleGiant(new FileInputStream(data+"/castle-giant.bin"));
        Map<String,LocalAnchor> profiles=new LinkedHashMap<>();
        for(String key:new String[]{"castle","dungeon","metal"})
            try(InputStream f=new FileInputStream(atlasFiles+"/"+key+".bin")){profiles.put(key,new LocalAnchor(f));}
        ArenaAtlas atlas=new ArenaAtlas(profiles);
        DataInputStream in=new DataInputStream(new BufferedInputStream(System.in,1024*512));
        int count=in.readInt(),threatCount=0,handCount=0,validatedSpend=0,confirmed=0,ringCount=0,bad=0;
        AdviceLatch latched=new AdviceLatch();
        int towerChecks=0,towerMiss=0;
        Set<Integer> expected=Set.of(62,75,81);
        int[] hud=new int[480*175];
        int[] rgb=new int[384*806];
        int[] prices=new int[4], wizard={-1};
        byte[] raw=new byte[384*806*3];
        for(int n=0;n<count;n++){
            int id=in.readUnsignedShort();in.readFully(raw);
            if(!foreign&&id<58)continue;
            for(int j=0,i=0;j<raw.length;j+=3,i++)rgb[i]=(raw[j]&255)<<16|(raw[j+1]&255)<<8|raw[j+2]&255;
            ArenaAtlas.Vote a=atlas.read(rgb);
            CastleGiant.Seen g=a==null?null:giant.read(rgb,a.dx,a.dy);
            MeasuredPlacement.Target tile=MeasuredPlacement.locate(rgb,a);
            boolean standing=a!=null&&"castle".equals(a.arena)&&CastleGiant.rightTowerStanding(rgb,a.dx,a.dy);
            if(!foreign&&a!=null&&"castle".equals(a.arena)&&(id<90||id>=99)){towerChecks++;if(standing!=(id<90))towerMiss++;}
            if(!foreign&&id>=99&&standing)throw new AssertionError("destroyed tower accepted at "+id);
            boolean got=PlayerHud.crop(ByteBuffer.wrap(raw),384,806,384*3,3,hud);
            if(!got)wizard[0]=-1;
            String[] h=got?(quick==null?hand.observe(hud):quick.observe(hud,wizard)):null;
            int e=got?spend.elixir(hud):-1;
            Arrays.fill(prices,-1);
            if(got)for(int i=0;i<4;i++)prices[i]=spend.cost(hud,i);
            if(id<=83&&g!=null)threatCount++;
            if(id<=83&&CastleCoach.castleHand(h))handCount++;
            if(id<=83&&e==10)validatedSpend++;
            boolean green=g!=null&&CastleCoach.castleHand(h)&&e==10&&prices[2]==4;
            if(id<=83&&green)confirmed++;
            int ref=CastleCoach.wizardFromReferenceHand(h);
            int slot=ref>=0?ref:MetalTactics.selectedCard(hud)?-1:wizard[0];
            CastleCoach.Advice rawAdvice=tile==null||!standing?null:expanded
                ?(slot<0?null:
                    CastleCoach.decideForWizardSlot(a,g,tile.x,tile.y,slot,e,prices[slot]))
                :CastleCoach.decide(a,g,tile.x,tile.y,h,e,prices);
            CastleCoach.Advice show=latched.observe(rawAdvice,1,(id-1)*250L);
            if(show!=null){
                ringCount++;
                if(foreign||!expected.contains(id))bad++;
                if(CastleCoach.decide(a,g,tile.x,tile.y,h,3,prices)!=null
                    ||CastleCoach.decide(a,null,tile.x,tile.y,h,e,prices)!=null
                    ||CastleCoach.decide(a,g,tile.x+5,tile.y,h,e,prices)!=null)
                    throw new AssertionError("withheld signal accepted at "+id);
                int[] wrong=prices.clone();wrong[show.slot]=3;
                String[] partly=h.clone();partly[1]="?";
                if(CastleCoach.decide(a,g,tile.x,tile.y,h,e,wrong)!=null
                    ||CastleCoach.decide(a,g,tile.x,tile.y,partly,e,prices)!=null)
                    throw new AssertionError("illegal hand accepted at "+id);
                System.out.printf(Locale.US,"ACTION %03d %s slot=%d x=%.1f y=%.1f%n",id,show.label,show.slot,show.x,show.y);
            }
            if(foreign||id>83)continue;
            System.out.printf(Locale.US,"%03d atlas=%s giant=%s hand=%s elixir=%d prices=%s all-signals=%b%n",
                id,a==null?"-":a.arena+"/"+a.dx+","+a.dy,g==null?"-":g.x+","+g.y+"/"+String.format(Locale.US,"%.2f",g.score),
                Arrays.toString(h),e,Arrays.toString(prices),green);
        }
        if(foreign){
            System.out.println("Foreign recordings: recommendations="+ringCount+"/"+count);
            if(ringCount!=0)throw new AssertionError("foreign footage marked");
            return;
        }
        System.out.println("Holdout threat="+threatCount+" four="+handCount+" elixir10="+validatedSpend+" simultaneous="+confirmed
            +" displayed="+ringCount+" outsideHoldout="+bad+" towerChecks="+towerChecks+" towerMiss="+towerMiss);
        if(ringCount==0||bad!=0||towerMiss!=0)throw new AssertionError("no verified route or unexpected action");
    }
}
