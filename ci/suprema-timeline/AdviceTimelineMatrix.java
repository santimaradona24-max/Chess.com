package org.arena.capture;

final class AdviceTimelineMatrix {
    private static long total, latchCount, leaseCount, ownCount, queueCount;
    private static void expect(boolean result, String fail){
        total++;
        if(!result)throw new AssertionError(fail+" check="+total);
    }
    private static final CastleCoach.Advice SAME = new CastleCoach.Advice(1,0,0,"Carta",false);
    private static final CastleCoach.Advice[] next = {
        SAME,new CastleCoach.Advice(1,2.1f,-2.1f,"Carta",false),
        new CastleCoach.Advice(1,Math.nextUp(2.1f),0,"Carta",false),
        new CastleCoach.Advice(1,0,Math.nextUp(2.1f),"Carta",false),
        new CastleCoach.Advice(2,0,0,"Carta",false),
        new CastleCoach.Advice(1,0,0,"Otra",false),
        new CastleCoach.Advice(1,0,0,"Carta",true),
        new CastleCoach.Advice(1,Float.NaN,0,"Carta",false),
        new CastleCoach.Advice(1,0,Float.POSITIVE_INFINITY,"Carta",false),null
    };
    private static void lease(){
        long[] budgets={0,1,2,349,350,351,680,1100};
        long[] deltas={-701,-351,-350,-349,-51,-50,-2,-1,0,1,2,49,50,51,349,350,351,699,700,701};
        long[] t0={-1,0,1,10000,Long.MAX_VALUE-801,Long.MAX_VALUE-701};
        for(long start:t0)for(long max:budgets)for(long offset:deltas)for(int k=0;k<next.length;k++)
        for(boolean shown:new boolean[]{false,true})for(int epoch=10;epoch<12;epoch++)
        for(int oldLease=-1;oldLease<=1;oldLease++){
            long elapsed=max-offset;
            if(start>0&&elapsed>Long.MAX_VALUE-start)continue;
            long now=start+elapsed;
            if(now>Long.MAX_VALUE-1)continue;
            boolean fresh=start>=0&&elapsed>=0&&max>0&&offset>=0&&shown&&epoch==10;
            boolean ready=fresh&&k<7&&(offset>=350||offset>0&&oldLease>0&&k<=1);
            expect(PresentationLease.canPresent(start,now,10,epoch,shown,max,SAME,now+oldLease,next[k])==ready,"lease");
            expect(Freshness.accept(start,now,10,epoch,shown,max)==fresh,"freshness");
            leaseCount+=2;
        }
    }
    private static void latch(){
        int[] times={-1,0,1,350,699,700,701,1401};
        for(int t:times)for(int epoch=-1;epoch<2;epoch++)for(int k=0;k<next.length;k++)
        for(int extra=0;extra<4;extra++){
            AdviceLatch l=new AdviceLatch();
            expect(l.observe(SAME,0,1000)==null,"first prediction cannot act alone");
            boolean paired=t>0&&t<=700&&epoch==0&&k<=1;
            expect((l.observe(next[k],epoch,1000+t)!=null)==paired,"consecutive eligibility");
            long last=Math.max(1000,1000+t);
            // At the next distinct frame re-confirm a baseline. Previously rejected observations
            // may prime a new pair, but only if they were accepted as a distinct prior frame.
            if(extra==1)l.observe(null,epoch,last+1);
            if(extra==2)l.observe(SAME,epoch,last+1);
            if(extra==3)l.observe(SAME,epoch+1,last+1);
            boolean prevMatches=extra==2||extra==0&&k<=1&&(epoch!=0||t>0);
            expect((l.observe(SAME,epoch,last+2)!=null)==prevMatches,"recovery between predictions");
            latchCount+=3;
        }
    }
    private static void own(){
        long[] clock={-1,0,1,48,49,50,51,99,100,101,149,150,151,199,200,201,250,251};
        for(long paint:clock)for(long anchor:clock)for(long sample:clock)for(long now:clock)for(long expiry:new long[]{-1,0,50,100,200,250}){
            boolean priorFrame=sample<=anchor||sample<paint;
            boolean expired=expiry<=now;
            boolean absent=paint<0||anchor<0;
            boolean expectKeep=!(priorFrame||expired||absent||sample>now);
            expect(OwnMark.mayKeep(sample,now,anchor,expiry,paint)==expectKeep,"self-overlay must not resurrect stale advice");
            ownCount++;
        }
        for(long paint:clock)for(long stop:clock)for(long sample:clock){
            if(stop>=0&&paint>=0&&stop<paint)continue;
            OwnMark.Window w=new OwnMark.Window(paint,stop);
            expect(w.includes(sample)==(paint>=0&&sample>=paint&&(stop<0||sample<=stop+50)),"old marker trace");
            ownCount++;
        }
    }
    private static void queue(){
        for(int seed=0;seed<4096;seed++){
            java.util.Random rnd=new java.util.Random(seed);
            LatestSample<Integer> q=new LatestSample<>();
            java.util.ArrayList<Integer> in=new java.util.ArrayList<>();
            for(int t=0;t<32;t++){
                if(rnd.nextInt(4)==0){
                    Integer v=in.isEmpty()?null:in.get(in.size()-1);
                    expect(java.util.Objects.equals(v,q.take()),"newest must win");
                    in.clear();
                }else{
                    expect(q.offer(t)==in.isEmpty(),"one UI wake per pending backlog");
                    in.add(t);
                }
                queueCount++;
            }
        }
    }
    public static void main(String[] ignored){
        lease();latch();own();queue();
        System.out.printf("checks=%d lease_freshness=%d latch=%d own_mark=%d queue=%d%n",total,leaseCount,latchCount,ownCount,queueCount);
    }
}
