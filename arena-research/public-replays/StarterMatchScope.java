/**
 * Research-only admission for a standard Arena 1 defensive rehearsal.
 * The board/art/HUD are not proof of a game mode. Establish the entry in the
 * same recording and then witness a play-capable view which belongs to it.
 */
final class StarterMatchScope {
    private StarterMatchScope() {}

    enum Entry {
        TROPHY_ROAD_MATCH, TRAINING_CAMP_MENU, PRACTICE_FROM_BATTLE_LOG,
        FRIENDLY, PRIVATE_TOURNAMENT, SEASONAL_TROPHY_ROAD, QUICKPLAY, RANKED,
        DAILY_PUZZLE, CHAOS, SHUFFLE, TWO_V_TWO, MERGE_TACTICS, TV_OR_REPLAY, UNKNOWN
    }
    enum Screen { OWN_PLAYABLE_HAND, SPECTATING, NOT_CONTROLLABLE, AMBIGUOUS }
    enum Result { MISSING, WRONG_SESSION, BAD_ORDER, NOT_ACTIVE, WRONG_RULES, INCOMPLETE_MODE, QUALIFIED }

    record Checkpoint(String recordingId,String gameId,int epoch,long atMs) {
        boolean valid(){
            return recordingId!=null&&!recordingId.isBlank()&&gameId!=null&&!gameId.isBlank()&&epoch>=0&&atMs>=0;
        }
        boolean continuousGame(Checkpoint other){
            return other!=null&&recordingId.equals(other.recordingId)&&gameId.equals(other.gameId)&&epoch==other.epoch;
        }
    }
    record Trace(Checkpoint entry,Checkpoint start,Checkpoint frame,Entry selectedMode,Screen localScreen,
                 int arenaNumber,boolean arenaLabelVerified,boolean identityKnown,
                 boolean replayControls,boolean rivalHandExposed,boolean modeModifier,
                 boolean specialCardSignature,boolean playingOneOnOne,
                 boolean startsAtNormalClock,boolean activelyCapturing) {}

    static Result check(Trace t){
        if(t==null||t.entry()==null||t.start()==null||t.frame()==null
                ||!t.entry().valid()||!t.start().valid()||!t.frame().valid()
                ||t.selectedMode()==null||t.localScreen()==null)return Result.MISSING;
        if(!t.entry().continuousGame(t.start())||!t.start().continuousGame(t.frame())||!t.identityKnown())
            return Result.WRONG_SESSION;
        if(t.entry().atMs()>=t.start().atMs()||t.start().atMs()>t.frame().atMs())return Result.BAD_ORDER;
        if(!t.activelyCapturing()||t.localScreen()!=Screen.OWN_PLAYABLE_HAND||t.replayControls()||t.rivalHandExposed())
            return Result.NOT_ACTIVE;
        if(t.selectedMode()!=Entry.TROPHY_ROAD_MATCH)
            return t.selectedMode()==Entry.UNKNOWN?Result.INCOMPLETE_MODE:Result.WRONG_RULES;
        if(!t.playingOneOnOne()||!t.startsAtNormalClock()||t.modeModifier()||t.specialCardSignature())
            return Result.WRONG_RULES;
        return t.arenaLabelVerified()&&t.arenaNumber()==1?Result.QUALIFIED:Result.INCOMPLETE_MODE;
    }
}
