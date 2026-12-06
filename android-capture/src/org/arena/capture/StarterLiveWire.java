package org.arena.capture;

import java.io.*;
import java.util.*;
import org.arena.vision.ArenaAtlas;

/**
 * Connects the same registered screen sample to the tactical policy, without
 * guessing an opponent, game mode or a legal cell for an unrecognized play.
 * Initial verified decision is only the measured opening Knight placement.
 */
final class StarterLiveWire {
    private final StarterDeckHand recognizer;
    StarterLiveWire(InputStream bank)throws IOException{recognizer=new StarterDeckHand(bank);}
    static final class Observation {
        final DeckDecision.Result result;
        final CastleCoach.Advice play;
        final String check;
        Observation(DeckDecision.Result result,CastleCoach.Advice play,String check){
            this.result=result;this.play=play;this.check=check;
        }
    }
    private static Observation missing(String check){
        return new Observation(DeckDecision.Result.NEEDS_EVIDENCE,null,check);
    }
    Observation decide(long observation,boolean knownStandard,boolean fresh,ArenaAtlas.Vote pose,
                       int[] hud,SpendEvidence spend,int elixir,CastleCoach.Advice measured){
        if(!knownStandard||observation<=0||!fresh||pose==null||!"starter".equals(pose.arena)
                ||Math.abs(pose.dx)>6||Math.abs(pose.dy)>6||hud==null||spend==null)
            return missing("context");
        // The current same-frame opening evaluation has already verified a
        // quiet field (including bridges), card and free marked patch. Other
        // threats need a separate type/position/timing witness.
        if(measured==null||!measured.offense||!"Caballero".equals(measured.label))return missing("unproven-field");
        if(measured.slot<0||measured.slot>=4||measured.x!=162+pose.dx||measured.y!=452+pose.dy)
            return missing("unproven-cell");
        DeckDecision.Card[] hand=recognizer.read(hud,spend);
        if(hand==null||hand[measured.slot]!=DeckDecision.Card.KNIGHT)return missing("hand");
        DeckDecision.Signal sample=new DeckDecision.Signal(DeckDecision.Mode.STANDARD_1V1,observation,
            true,true,true,elixir,4,Arrays.asList(hand),DeckDecision.Threat.NO_PRESSURE,
            DeckDecision.Lane.NONE,DeckDecision.Lane.NONE,DeckDecision.Lane.NONE,
            false,false,false,false,false,false,false,false,-1,1);
        // Row 6 of our side from the river, second column left of the king axis.
        // No coordinate inferred from another stage or synthesized per threat.
        DeckDecision.Option tile=new DeckDecision.Option(DeckDecision.Card.KNIGHT,DeckDecision.Spot.OWN_LANE,
            DeckDecision.Lane.LEFT,new DeckDecision.Cell(7,21),observation,true,true,true,false,false);
        DeckDecision.Decision verdict=DeckDecision.choose(sample,Collections.singletonList(tile));
        return new Observation(verdict.result,verdict.play==tile?measured:null,
                verdict.play==tile?"knight-cap":verdict.result==DeckDecision.Result.WAIT?"wait-quiet":"policy");
    }
}
