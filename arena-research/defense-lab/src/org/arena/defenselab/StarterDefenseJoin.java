package org.arena.defenselab;

/** Isolated test pilot. Never dispatches a tap, touches the production APK or treats prior footage as live. */
public final class StarterDefenseJoin {
    public static final long MAX_AGE=680, MIN_VISIBLE=200, MIN_GAP=110, MAX_GAP=600;
    public enum Source { ARCHIVE, SYNTHETIC_FIXTURE, LOCAL_LAB }
    public enum Mode { STARTER_CONFIRMED, OTHER, UNKNOWN }
    public enum Result {
        NO_FRAME, WRONG_SCENE, CAPTURE_INACTIVE, EVIDENCE_MISMATCH, HOLDING_CARD, CLOCK_UNCERTAIN,
        HAND_UNKNOWN, WRONG_THREAT, NEED_SECOND_OBSERVATION, IMPLAUSIBLE_MOTION, COMPETING_THREAT,
        TILE_UNPROVEN, OUT_OF_TIME, OBSERVED_BUT_NOT_LIVE, LAB_MARKER
    }
    public static final class Key {
        public final long epoch,ms;
        public final String fingerprint;
        public final long boardChecksum;
        public Key(long epoch,long ms,String fingerprint,long boardChecksum){
            this.epoch=epoch;this.ms=ms;this.fingerprint=fingerprint;this.boardChecksum=boardChecksum;
        }
        public boolean valid(){
            if(epoch<0||ms<0||boardChecksum<0||boardChecksum>4294967295L||fingerprint==null||fingerprint.length()!=64)return false;
            for(int i=0;i<64;i++){
                char c=fingerprint.charAt(i);
                if(!(c>='0'&&c<='9'||c>='a'&&c<='f'))return false;
            }
            return true;
        }
        public boolean same(Key a){
            return a!=null&&epoch==a.epoch&&ms==a.ms&&boardChecksum==a.boardChecksum&&fingerprint.equals(a.fingerprint);
        }
    }
    public static final class Frame {
        public final Key key;
        public final Mode mode;
        public final Source source;
        public final boolean active, visible, selecting;
        public final int dx,dy;
        public Frame(Key k,Mode m,Source s,boolean a,boolean v,boolean select,int dx,int dy){
            key=k;mode=m;source=s;active=a;visible=v;selecting=select;this.dx=dx;this.dy=dy;
        }
    }
    public static final class Hand {
        public final Key key;
        public final int slot, printedCost, elixir;
        public final boolean uniqueOwnMini;
        public Hand(Key k,int s,int c,int e,boolean u){key=k;slot=s;printedCost=c;elixir=e;uniqueOwnMini=u;}
    }
    public static final class Rival {
        public final Key key;
        public final boolean typedBaseKnight, clockClear, unique, competing;
        public final int x,y,changed;
        public Rival(Key k,boolean knight,boolean clear,boolean unique,boolean competing,int x,int y,int changed){
            key=k;typedBaseKnight=knight;clockClear=clear;this.unique=unique;this.competing=competing;this.x=x;this.y=y;this.changed=changed;
        }
    }
    public static final class Floor {
        public final Key key;
        public final float x,y;
        public final boolean empty, ownTerritory, temporarilyLegalInThisLab;
        public Floor(Key k,float x,float y,boolean empty,boolean own,boolean legal){
            key=k;this.x=x;this.y=y;this.empty=empty;ownTerritory=own;temporarilyLegalInThisLab=legal;
        }
    }
    public static final class Answer {
        public final Result result;
        public final int slot;
        public final float x,y;
        public final long witnessedAt,validUntil;
        private Answer(Result result,int slot,float x,float y,long witnessedAt,long validUntil){
            this.result=result;this.slot=slot;this.x=x;this.y=y;this.witnessedAt=witnessedAt;this.validUntil=validUntil;
        }
        private static Answer no(Result result){return new Answer(result,-1,Float.NaN,Float.NaN,0,0);}
        public boolean paintableAt(long elapsed){
            return result==Result.LAB_MARKER&&elapsed>=witnessedAt&&elapsed<validUntil;
        }
        public String action(){return result==Result.LAB_MARKER?"Jugá Mini P.E.K.K.A.":"";}
        public String target(){return result==Result.LAB_MARKER?"Contra Caballero rival":"";
        }
        public String place(){return result==Result.LAB_MARKER?"Debajo del puente ←":"";}
    }

    private Rival previous;
    private int previousDx,previousDy;
    private Source previousSource;
    private long highWaterEpoch=-1, highWaterTime=-1;

    private Answer clear(Result r){
        previous=null;
        return Answer.no(r);
    }

    public Answer observe(Frame f,Hand h,Rival r,Floor floor,long now){
        if(f==null||f.key==null||!f.key.valid()||f.source==null)return clear(Result.NO_FRAME);
        final Key k=f.key;
        // A corrupt future receipt must not push the monotonic watermark
        // forward and make every following genuine capture look out of order.
        if(now<k.ms||k.ms>Long.MAX_VALUE-MAX_AGE)return clear(Result.OUT_OF_TIME);
        if(k.epoch<highWaterEpoch||(k.epoch==highWaterEpoch&&k.ms<=highWaterTime))
            return clear(Result.CLOCK_UNCERTAIN);
        highWaterEpoch=k.epoch;
        highWaterTime=k.ms;
        if(f.mode!=Mode.STARTER_CONFIRMED||Math.abs((long)f.dx)>6||Math.abs((long)f.dy)>6)
            return clear(Result.WRONG_SCENE);
        if(!f.active||!f.visible)return clear(Result.CAPTURE_INACTIVE);
        if(f.selecting)return clear(Result.HOLDING_CARD);
        if(now-k.ms>MAX_AGE-MIN_VISIBLE)
            return clear(Result.OUT_OF_TIME);
        if((h!=null&&!k.same(h.key))||(r!=null&&!k.same(r.key))||(floor!=null&&!k.same(floor.key)))
            return clear(Result.EVIDENCE_MISMATCH);
        if(r==null||!r.typedBaseKnight||!r.clockClear||!r.unique||r.x<32||r.x>140||r.y<365||r.y>533)
            return clear(Result.WRONG_THREAT);
        if(r.competing)return clear(Result.COMPETING_THREAT);
        final Rival held=previous;
        final Source oldSource=previousSource;
        final int oldDx=previousDx,oldDy=previousDy;
        previous=r;previousDx=f.dx;previousDy=f.dy;previousSource=f.source;
        if(h==null||!h.uniqueOwnMini||h.slot<0||h.slot>3||h.printedCost!=4||h.elixir<4||h.elixir>10)
            return Answer.no(Result.HAND_UNKNOWN);
        if(held==null||held.key.epoch!=k.epoch||oldSource!=f.source||
            Math.abs(oldDx-f.dx)>2||Math.abs(oldDy-f.dy)>2||k.ms-held.key.ms<MIN_GAP||k.ms-held.key.ms>MAX_GAP)
            return Answer.no(Result.NEED_SECOND_OBSERVATION);
        final int forward=r.y-held.y;
        if(held.key.fingerprint.equals(k.fingerprint)||held.key.boardChecksum==k.boardChecksum||
            r.changed<100||Math.abs(r.x-held.x)>14||forward<2||forward>29)
            return Answer.no(Result.IMPLAUSIBLE_MOTION);
        if(floor==null||!Float.isFinite(floor.x)||!Float.isFinite(floor.y)||!floor.empty||!floor.ownTerritory||
            !floor.temporarilyLegalInThisLab||Math.abs(floor.x-101f)>1.5f||Math.abs(floor.y-391f)>1.5f)
            return Answer.no(Result.TILE_UNPROVEN);
        // This actor is never hooked up to an installed product or to archived footage as if it were live.
        if(f.source==Source.ARCHIVE)return Answer.no(Result.OBSERVED_BUT_NOT_LIVE);
        return new Answer(Result.LAB_MARKER,h.slot,floor.x+f.dx,floor.y+f.dy,k.ms,k.ms+MAX_AGE);
    }
}
