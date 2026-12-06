package org.arena.hand;
public final class HandGateTest{
    static void ok(boolean x){if(!x)throw new AssertionError();}
    public static void main(String[] a){
        HandGate g=new HandGate(new String[]{"a","b","c","d","e","f","g","h"});
        String[] first={"a","b","c","d"},second={"e","b","d","c"};
        g.begin("session");
        ok(!g.observe("session",1,100,first,"e"));
        ok(g.observe("session",2,120,first,"e"));
        long rev=g.revision();
        ok(g.supports("session",2,130,rev,"a"));
        ok(!g.supports("session",2,131,rev,"e"));
        ok(!g.supports("session",1,132,rev,"a"));
        ok(!g.supports("session",2,291,rev,"a"));
        ok(!g.observe("session",1,135,second,"f"));
        ok(!g.observe("session",3,140,second,"f"));
        ok(!g.supports("session",3,141,rev,"a"));
        ok(g.observe("session",4,160,second,"f"));
        ok(g.supports("session",4,164,g.revision(),"e"));
        ok(!g.observe("session",5,170,second,"e"));
        ok(!g.supports("session",5,171,g.revision(),"e"));
        g.begin("session-new");
        ok(!g.observe("session-new",1,180,second,"f"));
        ok(!g.observe("session",6,181,first,"e"));
        ok(!g.observe("session-new",2,430,second,"f"));
        ok(g.observe("session-new",3,460,second,"f"));
        ok(!g.supports("session",3,461,g.revision(),"e"));
        System.out.println("18 Android-native hand gate cases passed.");
    }
}
