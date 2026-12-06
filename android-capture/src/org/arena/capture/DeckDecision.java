package org.arena.capture;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

/**
 * Offline strategy for standard 1v1 and one fixed deck. Here an observer
 * supplies measured deployment candidates; this class never guesses tiles,
 * time-to-impact, damage thresholds, or hidden opponent cards.
 */
final class DeckDecision {
    private DeckDecision(){}
    enum Card {
        KNIGHT(3,"Caballero"), ARCHERS(3,"Arqueras"), MINIONS(3,"Esbirros"),
        ARROWS(3,"Flechas"), FIREBALL(4,"Bola de Fuego"), GIANT(5,"Gigante"),
        MUSKETEER(4,"Mosquetera"), MINI(4,"Mini P.E.K.K.A.");
        final int cost;final String name;
        Card(int cost,String name){this.cost=cost;this.name=name;}
    }
    enum Threat { NO_PRESSURE, HOG, RAM, GIANT, BALLOON, AIR_SUPPORT, SWARM, BAIT,
                  RANGED_SUPPORT, MELEE, SIEGE, DOUBLE_LANE, UNKNOWN }
    enum Lane { LEFT, RIGHT, BOTH, NONE }
    enum Spot { OWN_LANE, CENTRAL_PULL, ANTI_AIR_SPREAD, SPELL_TARGET, BEHIND_KING,
                IN_FRONT_OF_SUPPORT, SPLIT, OPPOSITE_BRIDGE }
    enum Result { DEFEND, BUILD, COUNTER, WAIT, NEEDS_EVIDENCE }
    enum Mode { STANDARD_1V1, UNSUPPORTED }

    static final class Cell {
        final int col,row;
        Cell(int col,int row){this.col=col;this.row=row;}
        boolean inside(){return col>=0&&col<18&&row>=0&&row<32;}
    }
    static final class Option {
        final Card card;
        final Spot spot;
        final Lane lane;
        final Cell cell;
        final long observation;
        final boolean verified, timely, contains, protectsBoth, spellValue;
        Option(Card card,Spot spot,Lane lane,Cell cell,long observation,boolean verified,boolean timely,
               boolean contains,boolean protectsBoth,boolean spellValue) {
            this.card=card;this.spot=spot;this.lane=lane;this.cell=cell;this.observation=observation;this.verified=verified;
            this.timely=timely;this.contains=contains;this.protectsBoth=protectsBoth;
            this.spellValue=spellValue;
        }
    }
    static final class Signal {
        final Mode mode;
        final long observation;
        final boolean confirmed,fresh,boardVerified;
        final int elixir,reserve;
        final Collection<Card> hand;
        final Threat threat;
        final Lane dangerLane, supportLane, enemyHeavyLane;
        // These describe witnessed current state, never opponent metadata guessed from the deck.
        final boolean alreadyCovered, airCounterLikely, baitStillThreat,
                      verifiedHeavyBack, threatInOppositeLane, tankCounterKnownReady,
                      normalCycleVerified, uninterruptedCounterHistory;
        final int cardsAfterKnownCounter, phase;
        Signal(Mode mode,long observation,boolean confirmed,boolean fresh,boolean boardVerified,int elixir,int reserve,
               Collection<Card> hand,Threat threat,Lane dangerLane,Lane supportLane,Lane enemyHeavyLane,
               boolean alreadyCovered,boolean airCounterLikely,boolean baitStillThreat,
               boolean verifiedHeavyBack,boolean threatInOppositeLane,boolean tankCounterKnownReady,
               boolean normalCycleVerified,boolean uninterruptedCounterHistory,int cardsAfterKnownCounter,int phase) {
            this.mode=mode;this.observation=observation;this.confirmed=confirmed;this.fresh=fresh;this.boardVerified=boardVerified;
            this.elixir=elixir;this.reserve=reserve;this.hand=hand;this.threat=threat;
            this.dangerLane=dangerLane;this.supportLane=supportLane;this.enemyHeavyLane=enemyHeavyLane;this.alreadyCovered=alreadyCovered;
            this.airCounterLikely=airCounterLikely;this.baitStillThreat=baitStillThreat;
            this.verifiedHeavyBack=verifiedHeavyBack;this.threatInOppositeLane=threatInOppositeLane;
            this.tankCounterKnownReady=tankCounterKnownReady;this.normalCycleVerified=normalCycleVerified;
            this.uninterruptedCounterHistory=uninterruptedCounterHistory;
            this.cardsAfterKnownCounter=cardsAfterKnownCounter;this.phase=phase;
        }
    }
    static final class Decision {
        final Result result;
        final Option play;
        final String reason;
        final Card followIfStillSafe;
        Decision(Result r,Option play,String reason,Card follow){
            result=r;this.play=play;this.reason=reason;followIfStillSafe=follow;
        }
    }
    private static boolean usable(Signal s,Option a){
        if(a==null||a.card==null||a.spot==null||a.lane==null||a.cell==null||!a.cell.inside()
           ||a.observation!=s.observation||!a.verified||!a.timely
           ||!s.hand.contains(a.card)||a.card.cost>s.elixir)return false;
        boolean spell=a.card==Card.ARROWS||a.card==Card.FIREBALL;
        if(spell!=(a.spot==Spot.SPELL_TARGET)||(!spell&&a.cell.row<16))return false;
        // Coarse canonical consistency checks are only rejection gates; the
        // observation producer must still prove the specific cell and tower.
        if(a.spot==Spot.SPLIT)return a.lane==Lane.BOTH&&central(a.cell);
        if(a.spot==Spot.CENTRAL_PULL)return single(a.lane)&&central(a.cell);
        if(a.spot==Spot.BEHIND_KING&&a.cell.row<28)return false;
        if(a.spot==Spot.OPPOSITE_BRIDGE&&a.cell.row>19)return false;
        if(a.lane==Lane.BOTH)return false; // One spell cannot be assumed to cover both lanes.
        return (a.lane==Lane.LEFT&&a.cell.col<9)||(a.lane==Lane.RIGHT&&a.cell.col>=9);
    }
    private static boolean central(Cell p){return p.col==8||p.col==9;}
    private static boolean single(Lane side){return side==Lane.LEFT||side==Lane.RIGHT;}
    private static boolean blade(Card c){return c==Card.KNIGHT||c==Card.MINI;}
    private static boolean ranged(Card c){return c==Card.MUSKETEER||c==Card.ARCHERS;}
    private static boolean spell(Card c){return c==Card.FIREBALL||c==Card.ARROWS;}
    private static boolean tankCounterAway(Signal s){
        return !s.tankCounterKnownReady&&s.normalCycleVerified&&s.uninterruptedCounterHistory
            &&s.cardsAfterKnownCounter>=0&&s.cardsAfterKnownCounter<4;
    }
    private static Decision hold(Result r,String why){return new Decision(r,null,why,null);}
    static Decision choose(Signal s,Collection<Option> options){
        if(s==null||options==null||s.observation<=0||s.mode!=Mode.STANDARD_1V1||!s.confirmed||!s.fresh||!s.boardVerified
           ||s.elixir<0||s.elixir>10||s.reserve<0||s.reserve>10||s.phase<1||s.phase>3
           ||s.hand==null||s.hand.size()!=4||s.hand.stream().anyMatch(c->c==null)
           ||EnumSet.copyOf(s.hand).size()!=4||s.threat==null||s.dangerLane==null||s.supportLane==null
           ||s.enemyHeavyLane==null||s.threat==Threat.UNKNOWN
           ||(s.threat==Threat.NO_PRESSURE?s.dangerLane!=Lane.NONE:
               s.threat==Threat.DOUBLE_LANE?s.dangerLane!=Lane.BOTH:!single(s.dangerLane)))
            return hold(Result.NEEDS_EVIDENCE,"Falta confirmar la mano, la amenaza o la casilla.");

        List<Option> valid=new ArrayList<>();
        for(Option a:options)if(usable(s,a))valid.add(a);
        if(s.threat!=Threat.NO_PRESSURE){
            if(s.alreadyCovered)return hold(Result.WAIT,"La defensa que ya está en el campo alcanza.");
            valid.removeIf(a->!defends(s,a));
            if(valid.isEmpty())return hold(Result.NEEDS_EVIDENCE,"No hay una defensa confirmada a tiempo; no es una orden de esperar.");
            Comparator<Option> rank=Comparator
                .comparingInt((Option a)->(s.baitStillThreat&&s.threat!=Threat.BAIT&&a.card==Card.ARROWS)?1:0)
                .thenComparingInt(a->a.card.cost)
                .thenComparingInt(a->preference(s.threat,a.card))
                .thenComparingInt(a->a.cell.row).thenComparingInt(a->a.cell.col);
            valid.sort(rank);
            Option pick=valid.get(0);
            return new Decision(Result.DEFEND,pick,
                "Prioriza frenar la amenaza confirmada sin gastar de más.",null);
        }
        // Do not treat an apparently quiet frame as permission to spend the
        // reserve or promise that a two-card combo will be played.
        if(s.threatInOppositeLane)return hold(Result.WAIT,"Guardá elixir para el otro carril.");
        valid.removeIf(a->s.elixir-a.card.cost<s.reserve);
        if(single(s.supportLane)&&tankCounterAway(s)){
            Option pick=first(valid,Card.GIANT,Spot.IN_FRONT_OF_SUPPORT,s.supportLane);
            if(pick!=null)return new Decision(Result.COUNTER,pick,
                "El apoyo que sobrevivió ya está en ese carril. Reevaluá antes de agregar otra carta.",null);
        }
        if(s.verifiedHeavyBack&&single(s.enemyHeavyLane)&&tankCounterAway(s)){
            Lane opposite=s.enemyHeavyLane==Lane.LEFT?Lane.RIGHT:Lane.LEFT;
            Option pick=first(valid,Card.GIANT,Spot.OPPOSITE_BRIDGE,opposite);
            if(pick!=null)return new Decision(Result.COUNTER,pick,
                "El counter observado todavía no volvió según el ciclo estándar. Conservá la reserva.",null);
        }
        if(s.elixir==10){
            Option pick=first(valid,Card.ARCHERS,Spot.SPLIT,Lane.BOTH);
            if(pick!=null)return new Decision(Result.BUILD,pick,
                "Repartí apoyo sin jugar todas tus cartas en un carril.",null);
            // The observation layer offers this only for an empty, registered
            // starter field and its measured Knight placement, not a defense.
            pick=first(valid,Card.KNIGHT,Spot.OWN_LANE,Lane.NONE);
            if(pick!=null)return new Decision(Result.BUILD,pick,
                "Apertura barata en el límite de elixir, con reserva para defender.",null);
        }
        if(s.phase>=2&&s.elixir>=9&&tankCounterAway(s)){
            Option pick=first(valid,Card.GIANT,Spot.BEHIND_KING,Lane.NONE);
            if(pick!=null)return new Decision(Result.BUILD,pick,
                "Armá presión desde atrás solo con margen para defender.",
                s.hand.contains(Card.MUSKETEER)?Card.MUSKETEER:null);
        }
        return hold(Result.WAIT,"No hay una ventana de ataque confirmada que justifique gastar.");
    }
    private static Option first(List<Option> options,Card card,Spot spot,Lane side){
        return options.stream().filter(a->a.card==card&&a.spot==spot&&
            (side==Lane.NONE?single(a.lane):a.lane==side))
            .min(Comparator.comparingInt((Option a)->a.cell.row).thenComparingInt(a->a.cell.col)).orElse(null);
    }
    private static boolean defends(Signal s,Option a){
        if(!a.contains)return false;
        Card c=a.card;
        if(spell(c)&&!a.spellValue)return false;
        if(s.threat==Threat.DOUBLE_LANE)
            return a.protectsBoth&&a.lane==Lane.BOTH&&c==Card.ARCHERS&&a.spot==Spot.SPLIT;
        if(a.lane!=s.dangerLane)return false;
        if(a.spot==Spot.BEHIND_KING||a.spot==Spot.IN_FRONT_OF_SUPPORT||a.spot==Spot.SPLIT
           ||a.spot==Spot.OPPOSITE_BRIDGE)return false;
        if(c==Card.MINIONS&&s.airCounterLikely)return false;
        switch(s.threat){
            case HOG:case RAM:case GIANT:
                // Troops that target buildings are not pulled by the Knight.
                return a.spot!=Spot.CENTRAL_PULL&&(c==Card.MINI||c==Card.MINIONS||ranged(c)||c==Card.FIREBALL);
            case BALLOON:case AIR_SUPPORT:
                return a.spot!=Spot.CENTRAL_PULL&&(ranged(c)||c==Card.MINIONS||c==Card.FIREBALL);
            case SWARM:case BAIT:
                return c==Card.ARROWS||c==Card.FIREBALL||c==Card.ARCHERS;
            case RANGED_SUPPORT:case MELEE:
                return blade(c)||ranged(c)||c==Card.MINIONS||c==Card.FIREBALL;
            case SIEGE:
                return a.spot!=Spot.CENTRAL_PULL&&(c==Card.GIANT||c==Card.MINI||c==Card.FIREBALL);
            default:return false;
        }
    }
    private static int preference(Threat threat,Card c){
        if(threat==Threat.BALLOON||threat==Threat.AIR_SUPPORT)return c==Card.MUSKETEER?0:c==Card.ARCHERS?1:2;
        if(threat==Threat.HOG||threat==Threat.RAM||threat==Threat.GIANT)return c==Card.MINI?0:1;
        if(threat==Threat.BAIT||threat==Threat.SWARM)return c==Card.ARROWS?0:1;
        return c.ordinal();
    }
}

