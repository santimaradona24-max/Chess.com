package org.arena.capture;

import org.arena.capture.DeckDecision.Card;

/** A conflicting slot is unknown; it does not erase independently verified slots. */
final class HandEvidence {
    private HandEvidence(){}
    static Card[] settle(Card[] visual,int[] visibleCosts,boolean strict){
        if(visual==null||visibleCosts==null||visual.length!=4||visibleCosts.length!=4)return null;
        Card[] out=new Card[4];
        int[] sightings=new int[Card.values().length];
        for(int i=0;i<4;i++){
            Card c=visual[i];
            int cost=visibleCosts[i];
            if(c!=null&&(cost==c.cost||cost==-1)){out[i]=c;sightings[c.ordinal()]++;}
        }
        int known=0;
        for(int i=0;i<4;i++){
            Card c=out[i];
            if(c!=null&&sightings[c.ordinal()]==1)known++;
            else out[i]=null;
        }
        return known>=(strict?4:2)?out:null;
    }

    /** The marker must not be preserved when one independent clue is certain it is obsolete. */
    static boolean currentSlotConsistent(int previousCost,int currentCost,boolean picking,boolean geometryConflict){
        return currentSlotConsistent(previousCost,currentCost,picking,geometryConflict,null,null);
    }
    static boolean currentSlotConsistent(int previousCost,int currentCost,boolean picking,boolean geometryConflict,
                                         String adviceCard,Card confirmedCurrentCard){
        if(picking||geometryConflict||(previousCost>=0&&currentCost>=0&&currentCost!=previousCost))return false;
        // An independently identified replacement invalidates the cue even when
        // both cards have the same price. Unknown identity never extends time.
        if(confirmedCurrentCard!=null&&adviceCard!=null){
            for(Card expected:Card.values())if(expected.name.equals(adviceCard))return expected==confirmedCurrentCard;
        }
        return true;
    }
}
