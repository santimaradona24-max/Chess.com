package org.arena.capture;

import org.arena.vision.ArenaAtlas;
import org.arena.vision.CastleGiant;

/** One verified matchup, not a universal gameplay engine or an input controller. */
final class CastleCoach {
    static final long MAX_AGE_MS=680;
    enum Threat { NONE, ROYAL_GIANT, SKELETON_BARREL }
    static final class Advice {
        final int slot;
        final float x,y;
        final String label;
        final boolean offense;
        final Threat threat;
        Advice(int slot,float x,float y){this(slot,x,y,"Mago eléctrico",false);}
        Advice(int slot,float x,float y,String label,boolean offense){
            this(slot,x,y,label,offense,Threat.NONE);
        }
        Advice(int slot,float x,float y,String label,boolean offense,Threat threat){
            this.threat=threat;this.slot=slot;this.x=x;this.y=y;this.label=label;this.offense=offense;
        }
    }
    private CastleCoach(){}
    static boolean castleHand(String[] cards){
        if(cards==null||cards.length!=5)return false;
        int seen=0;
        for(int i=1;i<=4;i++){
            String s=cards[i];
            if(s==null||s.length()!=1)return false;
            int n="IKEY".indexOf(s.charAt(0));
            if(n<0||(seen&(1<<n))!=0)return false;
            seen|=1<<n;
        }
        return seen==15;
    }
    static int wizardFromReferenceHand(String[] cards){
        if(!castleHand(cards))return -1;
        for(int slot=0;slot<4;slot++)if("E".equals(cards[slot+1]))return slot;
        return -1;
    }
    static Advice decide(ArenaAtlas.Vote vote,CastleGiant.Seen threat,float tileX,float tileY,
                         String[] cards,int verifiedElixir,int[] verifiedPrices){
        if(!castleHand(cards)||verifiedPrices==null||verifiedPrices.length!=4)return null;
        for(int slot=0;slot<4;slot++)if("E".equals(cards[slot+1]))
            return decideForWizardSlot(vote,threat,tileX,tileY,slot,verifiedElixir,verifiedPrices[slot]);
        return null;
    }
    static Advice decideForWizardSlot(ArenaAtlas.Vote vote,CastleGiant.Seen threat,float tileX,float tileY,
                                      int wizardSlot,int verifiedElixir,int verifiedPrice){
        if(vote==null||!"castle".equals(vote.arena)||threat==null
                ||verifiedElixir<4||verifiedElixir>10||verifiedPrice!=4||wizardSlot<0||wizardSlot>3
                ||!Float.isFinite(tileX)||!Float.isFinite(tileY))return null;
        // Matchup envelope: a close right lane, with the troop already engaging across the river.
        // A distant or rear target is outside the empirically covered response.
        float ddx=threat.x-tileX,ddy=tileY-(threat.y+30);
        if(ddx<-10||ddx>38||ddy<18||ddy>61)return null;
        if(Math.abs(tileX-(284+vote.dx))>1.0f||Math.abs(tileY-(418+vote.dy))>1.0f)return null;
        return new Advice(wizardSlot,tileX,tileY,"Mago eléctrico",false,Threat.ROYAL_GIANT);
    }
}
