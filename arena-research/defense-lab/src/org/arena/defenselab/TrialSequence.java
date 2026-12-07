package org.arena.defenselab;

import static org.arena.defenselab.StarterDefenseJoin.*;

/** Deterministic positive/negative inputs. All in TEST scope, never infer a real opponent or hand. */
public final class TrialSequence {
    public enum Example { POSITIVE, WRONG_CARD, WRONG_KEY, SELECTING, COMPETITION, DUPLICATE,
        WRONG_MODE, SPAWN_CLOCK, OPPOSITE_SIDE, UNSAFE_TILE, EXPIRED, ARCHIVE, CAPTURE_PAUSED }
    public static Key key(long at,int serial) {
        return new Key(3,at,String.format(java.util.Locale.ROOT,"%064x",serial),3904194+serial);
    }
    public static Answer run(StarterDefenseJoin join,Example example,long at,int dx,int dy){
        Key old=key(at-180,1);
        Key now=example==Example.DUPLICATE?key(at,1):key(at,2);
        Source source=example==Example.ARCHIVE?Source.ARCHIVE:Source.SYNTHETIC_FIXTURE;
        join.observe(new Frame(old,Mode.STARTER_CONFIRMED,source,true,true,false,dx,dy),new Hand(old,2,4,8,true),
                new Rival(old,true,true,true,false,97,408,1540),
                new Floor(old,101,391,true,true,true),at-175);
        Frame f=new Frame(now,example==Example.WRONG_MODE?Mode.OTHER:Mode.STARTER_CONFIRMED,source,
                example!=Example.CAPTURE_PAUSED,true,example==Example.SELECTING,dx,dy);
        Hand h=new Hand(example==Example.WRONG_KEY?old:now,2,example==Example.WRONG_CARD?3:4,8,true);
        Rival r=new Rival(now,true,example!=Example.SPAWN_CLOCK,true,
            example==Example.COMPETITION,example==Example.OPPOSITE_SIDE?291:98,419,1840);
        Floor tile=new Floor(now,101,391,true,true,example!=Example.UNSAFE_TILE);
        return join.observe(f,h,r,tile,at+(example==Example.EXPIRED?481:19));
    }
    private TrialSequence(){}
}
