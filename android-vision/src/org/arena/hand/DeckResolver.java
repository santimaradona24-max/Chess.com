package org.arena.hand;

import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Resolve which supported deck is visible. Not a source of card or elixir evidence. */
public final class DeckResolver {
    private final Map<String,Set<String>> catalog=new LinkedHashMap<>();
    public DeckResolver(Map<String,String[]> definitions){
        if(definitions==null||definitions.isEmpty())throw new IllegalArgumentException("empty catalog");
        for(Map.Entry<String,String[]> p:definitions.entrySet()){
            String name=p.getKey();
            Set<String> choices=valid(p.getValue(),8);
            if(name==null||name.isEmpty()||choices==null)throw new IllegalArgumentException("invalid profile");
            catalog.put(name,choices);
        }
    }
    private static Set<String> valid(String[] cards,int n){
        if(cards==null||cards.length!=n)return null;
        Set<String> known=new HashSet<>();
        for(String c:cards)if(c==null||c.trim().isEmpty()||c.equals("?")||!known.add(c))return null;
        return known;
    }
    /** One of the known profiles, or null if the observed cards disagree or are ambiguous. */
    public String match(String[] allFive){
        Set<String> visible=valid(allFive,5);
        if(visible==null)return null;
        String best=null;
        for(Map.Entry<String,Set<String>> p:catalog.entrySet()){
            if(!p.getValue().containsAll(visible))continue;
            if(best!=null)return null;
            best=p.getKey();
        }
        return best;
    }
    public static DeckResolver diagnostics(){
        Map<String,String[]> held=new LinkedHashMap<>();
        held.put("primero","A B F G L M N U".split(" "));
        held.put("segundo","B C D H P R T V".split(" "));
        return new DeckResolver(held);
    }
    /** Profile continuity only, which cannot authorize a play. */
    public static final class Tracker {
        private final DeckResolver resolver;
        private final long gapMs;
        private long last=-1;
        private String previous;
        public Tracker(DeckResolver resolver,long gapMs){
            if(resolver==null||gapMs<=0)throw new IllegalArgumentException();
            this.resolver=resolver;this.gapMs=gapMs;
        }
        public String observe(String[] allFive,long at){
            if(at<0||at<=last)return null;
            String found=resolver.match(allFive);
            boolean repeat=found!=null&&found.equals(previous)&&at-last<=gapMs;
            last=at;previous=found;
            return repeat?found:null;
        }
        public void invalidate(){previous=null;}
    }
}
