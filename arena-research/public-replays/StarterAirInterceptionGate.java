/** Offline research contract for reproducing a narrow Minions defense; not hooked into Arena. */
final class StarterAirInterceptionGate {
    private StarterAirInterceptionGate(){}
    enum Threat { BASE_KNIGHT, EVOLVED_KNIGHT, HERO_KNIGHT, GIANT, UNKNOWN }
    enum Lane { LEFT, RIGHT, MIXED, UNKNOWN }
    enum State { SPAWN_CLOCK, CROSSES_TOWARD_PLAYER, STALLED, UNKNOWN }
    enum Verdict {
        MISSING, NOT_ACTIVE, WRONG_SCOPE, OWN_CARD_UNPROVEN, THREAT_UNPROVEN,
        MULTI_LANE_OR_SPELL, FOOTPRINT_UNPROVEN, NO_TIMELY_PAINT,
        REHEARSAL_ONLY, REAL_PHONE_RECEIPT_REQUIRES_REVIEW
    }
    record Contact(OwnCardActionWitness.Frame frame, Threat card,Lane lane,State state,
                   boolean rival,boolean unique,boolean freshLocalMotion) {}
    record Trial(OwnCardActionWitness.Frame current,Contact previous,Contact observed,long dispatch,
                 boolean perspectiveAndModeKnown,boolean recordingActive,boolean selected,
                 boolean ownMinionsArt,int slot,int printed,int elixir,
                 boolean friendlyGroundSupport,boolean unknownOrOtherLane,boolean rivalEffect,
                 OwnCardActionWitness.Cell footprint,float x,float y,boolean tileClear,
                 OwnCardActionWitness.Source footprintSource,boolean phonePhysicalPaintAndAcceptedTouch) {}
    static Verdict check(Trial t){
        if(t==null||t.current==null||!t.current.valid())return Verdict.MISSING;
        if(!t.recordingActive||t.selected)return Verdict.NOT_ACTIVE;
        if(!t.perspectiveAndModeKnown)return Verdict.WRONG_SCOPE;
        if(!t.ownMinionsArt||t.slot<0||t.slot>3||t.printed!=3||t.elixir<4||t.elixir>10)
            return Verdict.OWN_CARD_UNPROVEN;
        Contact a=t.previous,b=t.observed;
        if(a==null||b==null||a.frame==null||!a.frame.valid()||!t.current.same(a.frame)
                ||!t.current.equals(b.frame)||a.frame.fingerprint().equals(b.frame.fingerprint())
                ||t.current.ms()-a.frame.ms()<105||t.current.ms()-a.frame.ms()>550
                ||a.card!=Threat.BASE_KNIGHT||b.card!=a.card||a.lane!=Lane.LEFT||b.lane!=a.lane
                ||a.state!=State.CROSSES_TOWARD_PLAYER||b.state!=a.state||!a.rival||!b.rival
                ||!a.unique||!b.unique||!b.freshLocalMotion)
            return Verdict.THREAT_UNPROVEN;
        if(!t.friendlyGroundSupport||t.unknownOrOtherLane||t.rivalEffect)
            return Verdict.MULTI_LANE_OR_SPELL;
        // The historical right-lane TV stopwatch does not mirror this
        // measured air placement. Never reuse this proof for a ground card.
        if(t.footprint==null||!t.footprint.contains(t.x,t.y,2)
                ||Math.abs(t.x-78.5f)>2||Math.abs(t.y-377.5f)>2
                ||!t.tileClear||t.footprintSource==null
                ||t.footprintSource==OwnCardActionWitness.Source.SIMULATOR)
            return Verdict.FOOTPRINT_UNPROVEN;
        if(t.dispatch<t.current.ms()||t.dispatch-t.current.ms()>330)return Verdict.NO_TIMELY_PAINT;
        if(t.footprintSource!=OwnCardActionWitness.Source.ORIGINAL_PHONE_RECORDING||!t.phonePhysicalPaintAndAcceptedTouch)
            return Verdict.REHEARSAL_ONLY;
        // Convenience booleans cannot replace validating paint and tap frames.
        return Verdict.REAL_PHONE_RECEIPT_REQUIRES_REVIEW;
    }
}
