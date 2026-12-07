package org.arena.capture;
import org.arena.capture.DeckDecision.Card;
import static org.arena.capture.DeckDecision.Card.*;
final class HandEvidenceTest {
    static int count;
    static void ok(boolean b){count++;if(!b)throw new AssertionError("hand evidence "+count);}
    public static void main(String[] args){
        Card[] partial=HandEvidence.settle(new Card[]{MINI,MINI,MUSKETEER,ARROWS},new int[]{4,4,4,3},false);
        ok(partial!=null&&partial[0]==null&&partial[1]==null&&partial[2]==MUSKETEER&&partial[3]==ARROWS);
        ok(HandEvidence.settle(new Card[]{MINI,MINI,MUSKETEER,ARROWS},new int[]{4,4,4,3},true)==null);
        partial=HandEvidence.settle(new Card[]{MINI,MINI,MUSKETEER,ARROWS},new int[]{4,3,4,3},false);
        ok(partial!=null&&partial[0]==MINI&&partial[1]==null);
        ok(HandEvidence.settle(new Card[]{GIANT,null,null,null},new int[]{5,0,0,0},false)==null);
        ok(HandEvidence.settle(new Card[]{KNIGHT,ARROWS,MUSKETEER,MINI},new int[]{-2,3,4,4},true)==null);
        ok(HandEvidence.settle(new Card[]{KNIGHT,ARROWS,MUSKETEER,MINI},new int[]{-1,3,4,4},true)[0]==KNIGHT);
        ok(HandEvidence.settle(null,new int[]{3,4,5,6},true)==null);
        for(Card card:Card.values()){
            Card[] h=HandEvidence.settle(new Card[]{card,card,card,card},new int[]{card.cost,card.cost,card.cost,card.cost},false);
            ok(h==null);
        }
        ok(HandEvidence.currentSlotConsistent(4,4,false,false));
        ok(HandEvidence.currentSlotConsistent(4,-1,false,false));
        ok(!HandEvidence.currentSlotConsistent(4,3,false,false));
        ok(!HandEvidence.currentSlotConsistent(4,4,true,false));
        ok(!HandEvidence.currentSlotConsistent(4,4,false,true));
        ok(HandEvidence.currentSlotConsistent(4,4,false,false,MINI.name,MINI));
        ok(!HandEvidence.currentSlotConsistent(4,4,false,false,MINI.name,MUSKETEER));
        ok(!HandEvidence.currentSlotConsistent(3,3,false,false,KNIGHT.name,ARROWS));
        ok(HandEvidence.currentSlotConsistent(4,4,false,false,MINI.name,null));
        ok(HandEvidence.currentSlotConsistent(4,4,false,false,"Mago eléctrico",MINI));
        ok(!HandEvidence.currentSlotConsistent(4,4,true,false,MINI.name,MINI));
        for(Card expected:Card.values())for(Card next:Card.values())
            ok(HandEvidence.currentSlotConsistent(expected.cost,next.cost,false,false,expected.name,next)==(expected==next));
        System.out.println(count+" hand-evidence and stale-marker checks passed");
    }
}
