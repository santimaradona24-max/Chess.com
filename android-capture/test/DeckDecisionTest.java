package org.arena.capture;

import java.util.*;
import static org.arena.capture.DeckDecision.*;

final class DeckDecisionTest {
    static final Card K=Card.KNIGHT,A=Card.ARCHERS,E=Card.MINIONS,F=Card.ARROWS,
        B=Card.FIREBALL,G=Card.GIANT,M=Card.MUSKETEER,P=Card.MINI;
    static final Lane L=Lane.LEFT,R=Lane.RIGHT,N=Lane.NONE,X=Lane.BOTH;
    static final Threat NE=Threat.NO_PRESSURE;
    static final Spot GROUND=Spot.OWN_LANE;
    static int cases;
    static List<Card> hand(Card... cards){
        Set<Card> result=new LinkedHashSet<>(Arrays.asList(cards));
        for(Card c:Card.values()){if(result.size()>=4)break;result.add(c);}
        return new ArrayList<>(result);
    }
    static final class Setup {
        Mode mode=Mode.STANDARD_1V1;
        boolean confirmed=true,fresh=true,board=true,covered,aa,bait,heavy,opposite,ready,cycle,continuous;
        int elixir=10,reserve=3,after=-1,phase=1;
        long frame=37;
        Lane lane,support=N,enemy=N;
        Threat threat;
        List<Card> hand;
        Setup(Threat t,Card... c){
            threat=t;hand=hand(c);lane=t==NE?N:t==Threat.DOUBLE_LANE?X:L;
        }
        Signal build(){return new Signal(mode,frame,confirmed,fresh,board,elixir,reserve,hand,threat,lane,
            support,enemy,covered,aa,bait,heavy,opposite,ready,cycle,continuous,after,phase);}
    }
    static Option offer(Card c,Spot s,Lane l){
        int col=(s==Spot.SPLIT||s==Spot.CENTRAL_PULL)?8:l==R?13:4;
        int row=s==Spot.BEHIND_KING?29:s==Spot.OPPOSITE_BRIDGE?18:20;
        return option(c,s,l,new Cell(col,row),true,true,true,l==X,true);
    }
    static Option option(Card c,Spot s,Lane l,Cell cell,boolean legal,boolean timely,
                         boolean contains,boolean both,boolean value){
        return new Option(c,s,l,cell,37,legal,timely,contains,both,value);
    }
    static Spot spot(Card c,Threat t){
        if(c==B||c==F)return Spot.SPELL_TARGET;
        return t==Threat.DOUBLE_LANE&&c==A?Spot.SPLIT:GROUND;
    }
    static void check(String name,Setup s,Result r,Card c,Option... proposals){
        Decision d=choose(s.build(),Arrays.asList(proposals));
        if(d.result!=r||(d.play==null?c!=null:d.play.card!=c))
            throw new AssertionError(name+": expected "+r+"/"+c+" but got "+d.result+"/"+(d.play==null?null:d.play.card));
        cases++;
    }
    static void matrix(Threat threat,Card... eligible){
        Set<Card> can=new HashSet<>(Arrays.asList(eligible));
        for(Card c:Card.values()){
            Setup s=new Setup(threat,c);
            boolean ok=can.contains(c);
            check(threat+"/"+c,s,ok?Result.DEFEND:Result.NEEDS_EVIDENCE,ok?c:null,offer(c,spot(c,threat),s.lane));
        }
    }
    public static void main(String[] args){
        matrix(Threat.HOG,P,E,A,M,B);
        matrix(Threat.RAM,P,E,A,M,B);
        matrix(Threat.GIANT,P,E,A,M,B);
        matrix(Threat.BALLOON,M,A,E,B);
        matrix(Threat.AIR_SUPPORT,M,A,E,B);
        matrix(Threat.SWARM,F,B,A);
        matrix(Threat.BAIT,F,B,A);
        matrix(Threat.RANGED_SUPPORT,K,P,M,A,E,B);
        matrix(Threat.MELEE,K,P,M,A,E,B);
        matrix(Threat.SIEGE,G,P,B);
        matrix(Threat.DOUBLE_LANE,A);
        // Evidence, geometry, reserve, timing, and comparator tests.
        Option mini=offer(P,GROUND,L);
        Setup s=new Setup(Threat.HOG,P);s.elixir=3;
        check("not payable",s,Result.NEEDS_EVIDENCE,null,mini);
        s=new Setup(Threat.HOG,P);s.fresh=false;
        check("old observation",s,Result.NEEDS_EVIDENCE,null,mini);
        s=new Setup(Threat.HOG,P);s.board=false;
        check("uncalibrated board",s,Result.NEEDS_EVIDENCE,null,mini);
        s=new Setup(Threat.HOG,P);s.confirmed=false;
        check("unconfirmed hazard",s,Result.NEEDS_EVIDENCE,null,mini);
        s=new Setup(Threat.HOG,P);s.mode=Mode.UNSUPPORTED;
        check("event mode",s,Result.NEEDS_EVIDENCE,null,mini);
        s=new Setup(Threat.HOG,P);s.hand=Arrays.asList(P,A,A,E);
        check("duplicate slot",s,Result.NEEDS_EVIDENCE,null,mini);
        s=new Setup(Threat.HOG);s.hand=hand(K,E,F,M);
        check("requested card absent",s,Result.NEEDS_EVIDENCE,null,mini);
        s=new Setup(Threat.HOG,P);s.covered=true;
        check("already defended",s,Result.WAIT,null,mini);
        s=new Setup(Threat.HOG,P);
        check("wrong lane",s,Result.NEEDS_EVIDENCE,null,offer(P,GROUND,R));
        check("invalid cell",s,Result.NEEDS_EVIDENCE,null,option(P,GROUND,L,new Cell(18,20),true,true,true,false,true));
        check("enemy half for troop",s,Result.NEEDS_EVIDENCE,null,option(P,GROUND,L,new Cell(4,14),true,true,true,false,true));
        check("too late",s,Result.NEEDS_EVIDENCE,null,option(P,GROUND,L,mini.cell,true,false,true,false,true));
        check("does not contain",s,Result.NEEDS_EVIDENCE,null,option(P,GROUND,L,mini.cell,true,true,false,false,true));
        check("never use mini to lure building targeter",s,Result.NEEDS_EVIDENCE,null,offer(P,Spot.CENTRAL_PULL,L));
        s=new Setup(Threat.BALLOON,M,E);s.aa=true;
        check("air splash risk",s,Result.DEFEND,M,offer(E,GROUND,L),offer(M,Spot.ANTI_AIR_SPREAD,L));
        s=new Setup(Threat.SWARM,F,B);s.bait=true;
        check("save arrows when other certified answer available",s,Result.DEFEND,B,
            offer(F,Spot.SPELL_TARGET,L),offer(B,Spot.SPELL_TARGET,L));
        s=new Setup(Threat.BAIT,B,F);
        check("no high cost by default",s,Result.DEFEND,F,offer(B,Spot.SPELL_TARGET,L),offer(F,Spot.SPELL_TARGET,L));
        check("unknown spell result",s,Result.NEEDS_EVIDENCE,null,option(B,Spot.SPELL_TARGET,L,new Cell(4,20),true,true,true,false,false));
        s=new Setup(Threat.DOUBLE_LANE,A);
        check("one lane won't address both",s,Result.NEEDS_EVIDENCE,null,offer(A,Spot.SPLIT,L));
        s=new Setup(NE,G);s.elixir=9;s.support=R;s.reserve=4;s.cycle=true;s.continuous=true;s.after=1;
        check("counterpush with reserve",s,Result.COUNTER,G,offer(G,Spot.IN_FRONT_OF_SUPPORT,R));
        s.reserve=5;
        check("do not spend reserve",s,Result.WAIT,null,offer(G,Spot.IN_FRONT_OF_SUPPORT,R));
        s.reserve=3;s.opposite=true;
        check("stop pressure on other side",s,Result.WAIT,null,offer(G,Spot.IN_FRONT_OF_SUPPORT,R));
        s=new Setup(NE,G,M);s.phase=2;s.after=3;s.cycle=true;s.continuous=true;
        check("known counter not back",s,Result.BUILD,G,offer(G,Spot.BEHIND_KING,R));
        s.after=4;
        check("counter can be back",s,Result.WAIT,null,offer(G,Spot.BEHIND_KING,R));
        s.after=1;s.continuous=false;
        check("missed cycle evidence",s,Result.WAIT,null,offer(G,Spot.BEHIND_KING,R));
        s.continuous=true;s.ready=true;
        check("known counter ready",s,Result.WAIT,null,offer(G,Spot.BEHIND_KING,R));
        s.ready=false;s.heavy=true;s.enemy=L;
        check("punish opposite side only",s,Result.COUNTER,G,offer(G,Spot.OPPOSITE_BRIDGE,L),offer(G,Spot.OPPOSITE_BRIDGE,R));
        if(choose(s.build(),Arrays.asList(offer(G,Spot.OPPOSITE_BRIDGE,L),offer(G,Spot.OPPOSITE_BRIDGE,R))).play.lane!=R)
            throw new AssertionError("incorrect opposite lane");
        cases++;
        check("no wrong-side punish",s,Result.WAIT,null,offer(G,Spot.OPPOSITE_BRIDGE,L));
        s=new Setup(NE,A);
        check("split archers at cap",s,Result.BUILD,A,offer(A,Spot.SPLIT,X));
        s.elixir=9;
        check("not split by default below cap",s,Result.WAIT,null,offer(A,Spot.SPLIT,X));
        s=new Setup(NE,B);
        check("no naked tower fireball",s,Result.WAIT,null,offer(B,Spot.SPELL_TARGET,L));
        s=new Setup(Threat.HOG,P);s.lane=R;
        check("lane and cell disagree",s,Result.NEEDS_EVIDENCE,null,option(P,GROUND,R,new Cell(3,20),true,true,true,false,true));
        check("left-labelled cell lands on right",new Setup(Threat.RAM,P),Result.NEEDS_EVIDENCE,null,
            option(P,GROUND,L,new Cell(15,22),true,true,true,false,true));
        s=new Setup(Threat.HOG,P);s.frame=38;
        check("candidate from another observation",s,Result.NEEDS_EVIDENCE,null,mini);
        s.frame=0;
        check("no observation identity",s,Result.NEEDS_EVIDENCE,null,mini);
        s=new Setup(NE,G,M);s.phase=2;s.after=2;s.cycle=true;s.continuous=true;
        check("back build cannot be at bridge",s,Result.WAIT,null,option(G,Spot.BEHIND_KING,L,new Cell(4,16),true,true,true,false,true));
        s.heavy=true;s.enemy=R;
        check("bridge push cannot be behind king",s,Result.WAIT,null,option(G,Spot.OPPOSITE_BRIDGE,L,new Cell(4,30),true,true,true,false,true));
        s=new Setup(NE,A);
        check("split requires central tile",s,Result.WAIT,null,option(A,Spot.SPLIT,X,new Cell(2,25),true,true,true,true,true));
        check("split must cover both lanes",s,Result.WAIT,null,option(A,Spot.SPLIT,L,new Cell(8,25),true,true,true,false,true));
        s=new Setup(NE,G,M);s.support=L;
        check("unknown enemy counter even with surviving support",s,Result.WAIT,null,offer(G,Spot.IN_FRONT_OF_SUPPORT,L));
        s.after=1;s.cycle=true;s.continuous=true;
        check("measured change opens counterpush",s,Result.COUNTER,G,offer(G,Spot.IN_FRONT_OF_SUPPORT,L));
        s=new Setup(Threat.DOUBLE_LANE,B);
        check("corner spell cannot stand in for both defenses",s,Result.NEEDS_EVIDENCE,null,
            option(B,Spot.SPELL_TARGET,X,new Cell(0,0),true,true,true,true,true));
        s=new Setup(Threat.MELEE,K);
        check("center pull cannot be tagged on lane edge",s,Result.NEEDS_EVIDENCE,null,
            option(K,Spot.CENTRAL_PULL,L,new Cell(0,24),true,true,true,false,true));
        s=new Setup(NE,K);
        check("measured quiet Knight opening at elixir cap",s,Result.BUILD,K,offer(K,GROUND,L));
        s.elixir=9;
        check("hold an uncommitted Knight before elixir cap",s,Result.WAIT,null,offer(K,GROUND,L));
        s.elixir=10; s.reserve=8;
        check("do not spend the verified reserve",s,Result.WAIT,null,offer(K,GROUND,L));
        s=new Setup(NE,A);s.ready=true;
        check("confirmed split does not require a tank counter to be away",s,Result.BUILD,A,offer(A,Spot.SPLIT,X));
        s=new Setup(NE,K);
        check("quiet is not a license to play on an unverified cell",s,Result.WAIT,null,
            option(K,GROUND,L,new Cell(4,20),false,true,true,false,true));
        if(cases!=137)throw new AssertionError("expected 137 named cases; got "+cases);
        System.out.println(cases+" tactical policy checks passed (annotated cases, not real games)");
    }
}

