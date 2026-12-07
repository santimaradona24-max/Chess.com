/** Research-only Knight + Musketeer evidence gate. Does not consume screenshots or recommend in the app. */
final class StarterSupportPolicy {
    private StarterSupportPolicy() {}
    enum Team { OWN, RIVAL, UNKNOWN }
    enum Motion { SPAWNING, ADVANCING, STALLED, MISSING }
    enum Result {
        MISSING, WRONG_MODE, INACTIVE, HAND_UNPROVEN, NOT_ALLIED, ALLY_NOT_MOVING,
        MIXED_FIELD, CELL_UNPROVEN, LATE, LAB_SUPPORT_CANDIDATE
    }
    record Ally(OwnCardActionWitness.Frame frame,Team team,OwnCardActionWitness.Card card,
                Motion motion,float x,float y,boolean unique,boolean localChange) {}
    record Trial(OwnCardActionWitness.Frame frame,Ally first,Ally second,long proposedAt,
                 boolean standardStarter,boolean captureRunning,boolean selected,boolean sameVisibleMap,
                 OwnCardActionWitness.Card owned,int slot,int printed,int elixir,boolean ownArt,
                 OwnCardActionWitness.Cell cell,float pointX,float pointY,boolean cellClear,
                 boolean hostileOrUnknownActivity) {}

    static Result check(Trial a) {
        if(a==null||a.frame==null||!a.frame.valid())return Result.MISSING;
        if(!a.standardStarter||!a.sameVisibleMap)return Result.WRONG_MODE;
        if(!a.captureRunning||a.selected)return Result.INACTIVE;
        if(a.owned!=OwnCardActionWitness.Card.MUSKETEER||a.slot<0||a.slot>3||a.printed!=4
                ||!a.ownArt||a.elixir<7||a.elixir>10)return Result.HAND_UNPROVEN;
        Ally b=a.first,c=a.second;
        if(b==null||c==null||b.frame==null||c.frame==null||!b.frame.valid()||!c.frame.valid()
                ||!a.frame.equals(c.frame)||!a.frame.same(b.frame)||b.team!=Team.OWN||c.team!=Team.OWN
                ||b.card!=OwnCardActionWitness.Card.KNIGHT||c.card!=b.card||!b.unique||!c.unique
                ||!Float.isFinite(b.x)||!Float.isFinite(c.x)||!Float.isFinite(b.y)||!Float.isFinite(c.y))
            return Result.NOT_ALLIED;
        if(a.frame.fingerprint().equals(b.frame.fingerprint())||b.motion!=Motion.ADVANCING||c.motion!=Motion.ADVANCING
                ||!c.localChange||c.frame.ms()-b.frame.ms()<115||c.frame.ms()-b.frame.ms()>610
                ||b.y-c.y<2||b.y-c.y>28||Math.abs(c.x-b.x)>13
                ||c.x<88||c.x>175||c.x>=192||c.y<385||c.y>427)
            return Result.ALLY_NOT_MOVING;
        if(a.hostileOrUnknownActivity)return Result.MIXED_FIELD;
        // Front target was witnessed in a historical own deployment; a
        // nearby King's-tower edge or the old rear seam is not interchangeable.
        if(a.cell==null||!a.cellClear||!a.cell.contains(a.pointX,a.pointY,2)
                ||Math.abs(a.pointX-162)>2||Math.abs(a.pointY-452)>2
                ||a.pointY-c.y<24||a.pointY-c.y>75)
            return Result.CELL_UNPROVEN;
        if(a.proposedAt<a.frame.ms()||a.proposedAt-a.frame.ms()>330)return Result.LATE;
        return Result.LAB_SUPPORT_CANDIDATE;
    }
}
