package org.arena.hand;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Card-cycle evidence on the same game session. Never writes the user's configured deck. */
public final class HandGate {
    private final Set<String> configured;
    private long frame=-1,at=-1,previousAt=-1,revision;
    private String session="";
    private Sample pending,stable;
    private static final class Sample {
        final String[] cards;
        final String next;
        Sample(String[] c,String n){cards=c.clone();Arrays.sort(cards);next=n;}
        boolean same(Sample s){
            return s!=null&&Arrays.equals(cards,s.cards)&&next.equals(s.next);
        }
    }
    public HandGate(String[] cards){
        if(!allowed(cards,8))throw new IllegalArgumentException("A deck requires eight distinct cards");
        configured=Collections.unmodifiableSet(new HashSet<>(Arrays.asList(cards)));
    }
    private static boolean allowed(String[] a,int count){
        if(a==null||a.length!=count)return false;
        Set<String> seen=new HashSet<>();
        for(String v:a)if(v==null||v.trim().isEmpty()||!seen.add(v))return false;
        return true;
    }
    private Sample validate(String[] hand,String next){
        if(!allowed(hand,4)||!configured.containsAll(Arrays.asList(hand))
            ||!configured.contains(next)||Arrays.asList(hand).contains(next))return null;
        return new Sample(hand,next);
    }
    public void begin(String id){
        if(id==null||id.isEmpty()||id.equals(session))throw new IllegalArgumentException("New capture identity required");
        session=id;frame=-1;at=-1;previousAt=-1;pending=null;stable=null;revision++;
    }
    public boolean observe(String current,long seq,long ms,String[] hand,String next){
        if(current==null||current.isEmpty()||!current.equals(session)||seq<0||ms<0)return false;
        if(seq<=frame||ms<=at)return false;
        frame=seq;at=ms;
        Sample known=validate(hand,next);
        if(known==null){
            if(stable!=null)revision++;
            stable=null;pending=null;
            return false;
        }
        if(known.same(stable)&&ms-previousAt<=240){
            previousAt=ms;return true;
        }
        if(stable!=null){
            stable=null;revision++;
        }
        if(known.same(pending)&&ms-previousAt<=240){
            stable=known;pending=null;previousAt=ms;revision++;return true;
        }
        pending=known;previousAt=ms;return false;
    }
    public boolean supports(String current,long seq,long ms,long handRevision,String card){
        return current!=null&&current.equals(session)&&seq==frame&&at>=0&&ms>=at&&ms-at<=170
            &&handRevision==revision&&stable!=null&&Arrays.asList(stable.cards).contains(card);
    }
    public long revision(){return revision;}
}
