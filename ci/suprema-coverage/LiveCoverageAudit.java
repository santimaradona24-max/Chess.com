package org.arena.capture;
import static org.arena.capture.DeckDecision.Card;
import java.util.*;

final class LiveCoverageAudit {
    static final Card[] C=Card.values();
    static long ring, hints, mixed, dual, dualRing, maskChecks, wrongCostHolds, knownCases, partialCases;
    static final EnumMap<Card,Long> cards=new EnumMap<>(Card.class);
    static final int[] use={0,1,2,3};
    static void need(boolean yes,String issue){
        if(!yes)throw new AssertionError(issue+" case="+maskChecks);
    }
    static void walk(Card[] hand,int[] costs,int depth,int seen) {
        if(depth<4){
            for(Card c:C){
                int b=1<<c.ordinal();
                if((seen&b)==0){hand[depth]=c;costs[depth]=c.cost;walk(hand,costs,depth+1,seen|b);}
            }
            return;
        }
        for(int e=0;e<=10;e++)for(int a=0;a<16;a++)for(int clear=0;clear<4;clear++){
            FreePlay.Plan p=FreePlay.choose(hand,costs,e,a,(clear&1)!=0,(clear&2)!=0);
            maskChecks++;knownCases++;
            need(p!=null,"missing result on valid input");
            int sameSide=(a&12);
            if(Integer.bitCount(a)>=2)mixed++;
            if(sameSide==12){dual++;if(p.ring())dualRing++;}
            if(!p.ring()){hints++;continue;}
            ring++;
            need(a==0,"live fallback marked a tile with pressure");
            need(p.slot>=0&&p.slot<4&&p.card==hand[p.slot]&&p.card.cost<=e,"card/slot/elixir mismatch");
            need((p.card==Card.KNIGHT&&(clear&1)!=0&&p.x==162&&p.y==452)||
                 ((p.card==Card.GIANT||p.card==Card.MUSKETEER)&&(clear&2)!=0&&p.x==245&&p.y==549),"unverified tile");
            cards.merge(p.card,1L,Long::sum);
        }
        // Partial OCR and incompatible price are required to fail closed for marked plays.
        for(int missing=0;missing<4;missing++){
            Card[] partial=hand.clone();
            partial[missing]=null;
            for(int e:new int[]{0,3,7,8,10})for(int activity:new int[]{0,4,8,12,15}){
                FreePlay.Plan p=FreePlay.choose(partial,costs,e,activity,true,true);
                partialCases++;
                need(!p.ring()||p.slot!=missing&&p.card==partial[p.slot],"invented unseen card");
                int[] conflicting=costs.clone();
                conflicting[missing]=(costs[missing]+1)%11;
                p=FreePlay.choose(hand,conflicting,e,activity,true,true);
                partialCases++;
                need(!p.ring()||p.slot!=missing,"marked a card with conflicting cost");
                if(!p.ring()&&p.caption.equals("Defensa · "+hand[missing].name))wrongCostHolds++;
            }
        }
    }
    // The offline policy is only callable if an observer supplies a proven option.
    static long auditOfflineBoundary(){
        long cases=0, accepted=0;
        for(int bag=0;bag<(1<<C.length);bag++)if(Integer.bitCount(bag)==4){
            List<Card> hand=new ArrayList<>();
            for(Card c:C)if((bag&(1<<c.ordinal()))!=0)hand.add(c);
            for(int e=0;e<=10;e++)for(int x=0;x<18;x++)for(int y=0;y<32;y++)for(int mask=0;mask<8;mask++){
                boolean verified=(mask&1)!=0,timely=(mask&2)!=0,protectsBoth=(mask&4)!=0;
                DeckDecision.Signal s=new DeckDecision.Signal(DeckDecision.Mode.STANDARD_1V1,1,true,true,true,e,0,hand,
                  DeckDecision.Threat.DOUBLE_LANE,DeckDecision.Lane.BOTH,DeckDecision.Lane.NONE,DeckDecision.Lane.NONE,
                  false,false,false,false,false,false,false,false,-1,1);
                DeckDecision.Option a=new DeckDecision.Option(Card.ARCHERS,DeckDecision.Spot.SPLIT,
                  DeckDecision.Lane.BOTH,new DeckDecision.Cell(x,y),1,verified,timely,true,protectsBoth,false);
                boolean got=DeckDecision.choose(s,Collections.singleton(a)).play!=null;
                boolean expected=mask==7&&e>=3&&hand.contains(Card.ARCHERS)&&y>=16&&(x==8||x==9);
                cases++;if(got)accepted++;
                need(got==expected,"offline double-lane wrong validation");
            }
        }
        System.out.println("offline_double_lane_checks="+cases+" accepted="+accepted);
        return cases;
    }
    public static void main(String[] ignored){
        walk(new Card[4],new int[4],0,0);
        need(C.length==8&&knownCases==1_182_720&&dualRing==0,"expected fixed starter scope changed");
        System.out.println("starter_known_state_cases="+knownCases);
        System.out.println("partial_or_conflicting_hud_cases="+partialCases);
        System.out.println("multi_quadrant_state_cases="+mixed);
        System.out.println("double_own_lane_cases="+dual+" with_ring="+dualRing);
        System.out.println("quiet_ring="+ring+" unmarked_text="+hints+" by_card="+cards);
        System.out.println("raw_fallback_text_with_cost_conflict="+wrongCostHolds);
        auditOfflineBoundary();
    }
}
