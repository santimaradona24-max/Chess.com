final class OneFollowUpGateTest {
    private static void yes(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args){
        var g=new OneFollowUpGate();
        g.onEpoch(0);
        yes(!g.arm(0,-1,0,true));
        yes(!g.arm(0,100,99,true));
        yes(!g.arm(0,100,386,true));
        yes(!g.arm(0,100,200,false));
        yes(g.arm(0,100,170,true));
        yes(!g.request(0,219,true,false,false));
        yes(!g.request(0,220,true,true,false));
        yes(g.request(0,220,true,false,false));
        yes(!g.request(0,221,true,false,false));
        yes(!g.arm(0,1000,1001,true)); // same episode stays consumed
        g.observeClear(0,400); // refractory clear not enough
        yes(!g.arm(0,1100,1101,true));
        g.observeClear(0,870);
        yes(g.arm(0,1100,1101,true));
        yes(!g.request(0,1300,true,false,true)); // ordinary read consumes the ticket
        yes(!g.request(0,1301,true,false,false));
        g.onEpoch(1);
        yes(!g.arm(1,1200,1201,true)); // epoch change doesn't increase CPU rate
        yes(g.arm(1,2100,2130,true));
        g.onEpoch(2);
        yes(!g.request(2,2220,true,false,false)); // old ticket cleared on scene change
        yes(!g.arm(1,2220,2225,true)); // stale worker cannot reset the epoch
        g.onEpoch(1);                 // out-of-order epoch notification ignored
        yes(!g.request(1,2230,true,false,false));
        g.onEpoch(5);
        yes(g.arm(5,3100,3140,true));
        yes(!g.request(5,3300,false,false,false));
        yes(!g.request(5,3301,true,false,false));
        g.onEpoch(6);
        yes(g.arm(6,4000,4210,true));
        yes(!g.request(6,4200,true,false,false)); // worker hasn't delivered the sample
        yes(!g.request(6,4286,true,false,false)); // never after 285ms
        g.onEpoch(7);
        yes(g.arm(7,5000,5025,true));
        yes(g.request(7,5285,true,false,false)); // last valid millisecond
        g.onEpoch(8);
        yes(g.arm(8,6000,6025,true));
        yes(!g.arm(8,6150,6175,false));
        yes(!g.request(8,6180,true,false,false)); // ambiguity clears
        System.out.println("30 independent timing and recovery checks passed.");
    }
}
