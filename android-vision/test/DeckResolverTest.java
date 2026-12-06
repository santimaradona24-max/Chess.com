package org.arena.hand;

import java.util.LinkedHashMap;
import java.util.Map;

public final class DeckResolverTest {
    static void yes(boolean result){if(!result)throw new AssertionError();}
    static String[] cards(String ids){return ids.split(" ");}
    public static void main(String[] args){
        DeckResolver r=DeckResolver.diagnostics();
        yes("primero".equals(r.match(cards("F L G A U"))));
        yes("segundo".equals(r.match(cards("V C P T B"))));
        yes(r.match(cards("F L G A ?"))==null);
        yes(r.match(cards("F L G A F"))==null);
        yes(r.match(cards("F L G A T"))==null);
        yes(r.match(null)==null);
        Map<String,String[]> defs=new LinkedHashMap<>();
        defs.put("one",cards("A B C D E F G H"));
        defs.put("two",cards("A B C D E J K L"));
        yes(new DeckResolver(defs).match(cards("A B C D E"))==null);
        DeckResolver.Tracker t=new DeckResolver.Tracker(r,1400);
        String[] p=cards("F L G A U"),q=cards("V C P T B");
        yes(t.observe(p,1000)==null);
        yes(t.observe(p,900)==null);
        yes("primero".equals(t.observe(p,1900)));
        yes(t.observe(q,2700)==null);
        yes("segundo".equals(t.observe(q,3600)));
        yes(t.observe(null,4500)==null);
        yes(t.observe(q,5400)==null);
        yes(t.observe(q,7400)==null);
        t.invalidate();
        yes(t.observe(q,8200)==null);
        yes("segundo".equals(t.observe(q,9050)));
        System.out.println("17 deck identity and continuity checks passed.");
    }
}
