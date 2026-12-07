import java.util.Locale;

/** Offline contract for deciding whether one observed defense can count as a tested defense. */
final class StarterDefenseEvidenceGate {
    private StarterDefenseEvidenceGate(){}
    enum Evidence { SIMULATED, HISTORICAL, NATIVE_FIXTURE, CURRENT_PHONE }
    enum Result {
        MISSING, INACTIVE, WRONG_SCOPE, BAD_FRAME, EXPIRED, HAND_UNPROVEN, OPPONENT_UNPROVEN,
        TILE_UNPROVEN, LAB_REHEARSAL, ACTION_UNPROVEN, CURRENT_PHONE_VERIFIED
    }
    record Frame(String sceneId,int epoch,long at,String sampleId) {
        boolean valid(){return sceneId!=null&&!sceneId.isEmpty() && epoch>=0 && at>=0 && sampleId!=null
                && sampleId.length()==64 && sampleId.equals(sampleId.toLowerCase(Locale.ROOT))
                && sampleId.matches("[0-9a-f]+");}
        boolean sameScene(Frame other){return other!=null&&epoch==other.epoch&&sceneId.equals(other.sceneId);}
    }
    record Hand(Frame observed,int slot,int printedCost,int ownElixir,boolean exactMiniArt,boolean uniqueSlot) {}
    record Threat(Frame from,Frame observed,boolean uniquelyAdvancing,boolean freshLocalChange,
                  boolean knownBaseKnight,boolean secondLaneUncertain) {}
    record Field(Frame observed,boolean intactOwn,boolean intactRival,boolean scopeExplicit,
                 boolean voidOfOtherActors,boolean terrainClear) {}
    record Point(int x,int y) {
        boolean valid(){return x>=0&&x<384&&y>=0&&y<806;}
    }
    record Tile(Frame observed,Point tile,Evidence legalWitness,boolean exactUnitFootprint) {}
    record Action(Frame paint,Frame acceptance,long touchAt,Point rendered,Point deployed,
                  Evidence source,String ownCard,int verifiedSpend,boolean ringVisible,boolean gameAccepted) {}
    record Trial(boolean controlRunning, boolean visible, boolean playerSelecting, StarterMatchScope.Trace matchScope,
                 Frame current,long dispatchAt,Hand hand,Threat threat,Field field,Tile tile,Action action) {}

    static Result verify(Trial t){
        if(t==null)return Result.MISSING;
        if(!t.controlRunning||!t.visible||t.playerSelecting)return Result.INACTIVE;
        if(StarterMatchScope.check(t.matchScope)!=StarterMatchScope.Result.QUALIFIED
                ||t.field==null||!t.field.scopeExplicit||!t.field.intactOwn||!t.field.intactRival)
            return Result.WRONG_SCOPE;
        Frame f=t.current;
        if(f==null||!f.valid()||!f.equals(t.field.observed))return Result.BAD_FRAME;
        var qualified=t.matchScope.frame();
        if(!f.sceneId.equals(qualified.gameId())||f.epoch!=qualified.epoch()||f.at!=qualified.atMs())
            return Result.BAD_FRAME;
        if(t.dispatchAt<f.at||t.dispatchAt-f.at>330)return Result.EXPIRED;
        Hand h=t.hand;
        if(h==null||!f.equals(h.observed)||h.slot<0||h.slot>=4||!h.exactMiniArt||!h.uniqueSlot
                ||h.printedCost!=4||h.ownElixir<4||h.ownElixir>10)return Result.HAND_UNPROVEN;
        Threat a=t.threat;
        if(a==null||!f.equals(a.observed)||a.from==null||!a.from.valid()||!f.sameScene(a.from)
                ||f.at-a.from.at<100||f.at-a.from.at>720||f.sampleId.equals(a.from.sampleId)
                ||!a.uniquelyAdvancing||!a.freshLocalChange||!a.knownBaseKnight||a.secondLaneUncertain
                ||!t.field.voidOfOtherActors)return Result.OPPONENT_UNPROVEN;
        Tile p=t.tile;
        if(p==null||!f.equals(p.observed)||p.tile==null||!p.tile.valid()
                ||p.legalWitness==null||p.legalWitness==Evidence.SIMULATED||!p.exactUnitFootprint
                ||!t.field.terrainClear)return Result.TILE_UNPROVEN;
        if(p.legalWitness!=Evidence.CURRENT_PHONE)return Result.LAB_REHEARSAL;
        Action z=t.action;
        if(z==null||z.paint==null||z.acceptance==null||!z.paint.valid()||!z.acceptance.valid()
                ||!f.sameScene(z.paint)||!f.sameScene(z.acceptance)||z.paint.at<t.dispatchAt
                ||z.touchAt<z.paint.at||z.touchAt-f.at>680||z.acceptance.at<z.touchAt||z.acceptance.at-z.touchAt>2000
                ||z.paint.sampleId.equals(f.sampleId)||z.acceptance.sampleId.equals(z.paint.sampleId)
                ||z.acceptance.sampleId.equals(f.sampleId)||z.source!=Evidence.CURRENT_PHONE||!p.tile.equals(z.rendered)||!p.tile.equals(z.deployed)
                ||!"MINI".equals(z.ownCard)||z.verifiedSpend!=4
                ||!z.ringVisible||!z.gameAccepted)return Result.ACTION_UNPROVEN;
        return Result.CURRENT_PHONE_VERIFIED;
    }
}
