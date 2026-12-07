package org.arena.capture;
import org.arena.capture.DeckDecision.Card;
public final class PermutationAudit {
    public static void main(String[] args){
        Card[] all=Card.values();int totals=0,actions=0,blocked=0,slots=0;
        for(Card w:all)for(Card x:all)for(Card y:all)for(Card z:all){
            if(w==x||w==y||w==z||x==y||x==z||y==z)continue;
            Card[] hand={w,x,y,z};int[] prices={w.cost,x.cost,y.cost,z.cost};slots++;
            for(int e=0;e<=10;e++){
                FreePlay.Plan plan=FreePlay.choose(hand,prices,e,0,true,true);totals++;
                if(plan.ring()){
                    if(plan.slot<0||plan.slot>3||hand[plan.slot]!=plan.card||prices[plan.slot]>e)throw new AssertionError("cost or slot");
                    if(plan.card==Card.KNIGHT&&(plan.x!=162||plan.y!=452))throw new AssertionError("knight tile");
                    if(plan.card!=Card.KNIGHT&&((plan.card!=Card.GIANT&&plan.card!=Card.MUSKETEER)||plan.x!=245||plan.y!=549))throw new AssertionError("back tile");
                    actions++;
                    int[] unread=prices.clone();unread[plan.slot]=-1;
                    FreePlay.Plan alt=FreePlay.choose(hand,unread,e,0,true,true);totals++;
                    if(alt.ring()&&alt.slot==plan.slot)throw new AssertionError("unreadable cost");
                    int[] wrong=prices.clone();wrong[plan.slot]=10;
                    alt=FreePlay.choose(hand,wrong,e,0,true,true);totals++;
                    if(alt.ring()&&alt.slot==plan.slot)throw new AssertionError("wrong cost");
                }
                for(int mask=1;mask<64;mask++){
                    plan=FreePlay.choose(hand,prices,e,mask,true,true);
                    totals++;
                    if(plan==null||plan.ring()||plan.card!=null)throw new AssertionError("unknown activity gave a move");
                    blocked++;
                }
                plan=FreePlay.choose(hand,prices,e,0,false,false);totals++;
                if(plan.ring())throw new AssertionError("occupied tile");
            }
        }
        System.out.println("slot permutations="+slots+" assertions="+totals+" valid opening selections="+actions+" withheld unknown activity="+blocked);
    }
}
