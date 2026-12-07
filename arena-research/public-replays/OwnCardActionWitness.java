import java.util.HashSet;
import java.util.Set;

/** Offline proof of what the player did, not advice, classifier or release admission. */
final class OwnCardActionWitness {
    private OwnCardActionWitness() {}
    enum Effect { TROOP_CLOCK, SPELL_IMPACT }
    enum Source { ORIGINAL_PHONE_RECORDING, HISTORICAL_PUBLIC_REPLAY, ISOLATED_ANDROID, SIMULATOR }
    enum Verdict {
        MISSING, WRONG_SESSION, UNORDERED, REUSED_FRAME, NOT_OWN_CARD, SPEND_UNPROVEN,
        EFFECT_UNPROVEN, CELL_UNPROVEN, ROTATION_UNPROVEN, REHEARSAL_ONLY, OWN_ACTION_OBSERVED
    }
    enum Card {
        KNIGHT(3), ARCHERS(3), MINIONS(3), GIANT(5), MUSKETEER(4), MINI(4),
        ARROWS(3,Effect.SPELL_IMPACT), FIREBALL(4,Effect.SPELL_IMPACT);
        final int cost;
        final Effect expected;
        Card(int cost){this(cost,Effect.TROOP_CLOCK);}
        Card(int cost,Effect expected){this.cost=cost;this.expected=expected;}
    }
    record Frame(String match,int epoch,long ms,String fingerprint) {
        boolean valid() {
            return match!=null&&!match.isBlank()&&epoch>=0&&ms>=0
                &&fingerprint!=null&&fingerprint.matches("[a-f0-9]{64}");
        }
        boolean same(Frame x){return match.equals(x.match)&&epoch==x.epoch;}
    }
    record Start(Frame frame,Card card,int slot,int printed,int elixir,boolean uniqueOwnArt,boolean idleHand) {}
    record Drag(Frame frame,Card visibleCard,int slot,int elixir,boolean explicitlySelected) {}
    record Debit(Frame frame,int elixir,boolean uniqueOwnDebit,boolean oldSlotEmpty) {}
    record Refill(Frame frame,int slot,Card nextCard,int printed,boolean ownArt) {}
    record Cell(float left,float top,float right,float bottom) {
        boolean valid(){
            return Float.isFinite(left)&&Float.isFinite(top)&&Float.isFinite(right)&&Float.isFinite(bottom)
                &&left>=0&&top>=0&&right>left&&bottom>top&&right<=384&&bottom<=806
                &&right-left>=12&&right-left<=28&&bottom-top>=10&&bottom-top<=23;
        }
        boolean contains(float x,float y,float uncertainty) {
            return valid()&&Float.isFinite(x)&&Float.isFinite(y)&&Float.isFinite(uncertainty)
                &&uncertainty>=0&&uncertainty<=4&&x-uncertainty>left&&x+uncertainty<right
                &&y-uncertainty>top&&y+uncertainty<bottom;
        }
    }
    record Field(Frame frame,Card displayedCard,Effect kind,boolean uniqueOwnEvent,Cell cell,float x,float y,float error) {}
    record Trial(Source source,Start start,Drag drag,Debit debit,Refill refill,Field field) {}

    static Verdict verify(Trial t) {
        if(t==null||t.source==null||t.start==null||t.drag==null||t.debit==null||t.refill==null||t.field==null)
            return Verdict.MISSING;
        Start a=t.start;Drag b=t.drag;Debit d=t.debit;Refill g=t.refill;Field c=t.field;
        Frame f=a.frame,h=b.frame,i=c.frame,j=d.frame,k=g.frame;
        for(Frame x:new Frame[]{f,h,i,j,k}){
            if(x==null||!x.valid())return Verdict.MISSING;
            if(!f.same(x))return Verdict.WRONG_SESSION;
        }
        if(f.ms>=h.ms||h.ms>=i.ms||h.ms>=j.ms||Math.max(i.ms,j.ms)>=k.ms||
                h.ms-f.ms>350||Math.abs(i.ms-j.ms)>1100||i.ms-f.ms>1900||j.ms-f.ms>1600||k.ms-f.ms>2900)
            return Verdict.UNORDERED;
        Set<String> unique=new HashSet<>();
        for(Frame x:new Frame[]{f,h,i,j,k})
            if(!unique.add(x.fingerprint))return Verdict.REUSED_FRAME;
        if(a.card==null||a.slot<0||a.slot>3||a.printed!=a.card.cost||!a.uniqueOwnArt||!a.idleHand
                ||!b.explicitlySelected||b.visibleCard!=a.card||b.slot!=a.slot)
            return Verdict.NOT_OWN_CARD;
        if(a.elixir<a.card.cost||a.elixir>10||a.elixir!=b.elixir||d.elixir!=b.elixir-a.card.cost
                ||!d.oldSlotEmpty||!d.uniqueOwnDebit)
            return Verdict.SPEND_UNPROVEN;
        if(!c.uniqueOwnEvent||c.displayedCard!=a.card||c.kind!=a.card.expected)
            return Verdict.EFFECT_UNPROVEN;
        if(c.cell==null||!c.cell.contains(c.x,c.y,c.error))return Verdict.CELL_UNPROVEN;
        if(g.nextCard==null||g.nextCard==a.card||g.slot!=a.slot||!g.ownArt||g.printed!=g.nextCard.cost)
            return Verdict.ROTATION_UNPROVEN;
        return t.source==Source.ORIGINAL_PHONE_RECORDING?Verdict.OWN_ACTION_OBSERVED:Verdict.REHEARSAL_ONLY;
    }
}
