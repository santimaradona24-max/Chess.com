package org.arena.capture;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

public final class LatestSampleTest {
    static void yes(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] argv)throws Exception{
        LatestSample<Integer> m=new LatestSample<>();
        yes(m.take()==null);
        yes(m.offer(1));
        for(int i=2;i<=10_000;i++)yes(!m.offer(i));
        yes(m.take()==10_000);
        yes(m.take()==null);
        yes(m.offer(10_001));
        yes(m.take()==10_001);
        CountDownLatch gate=new CountDownLatch(1);
        AtomicInteger posted=new AtomicInteger();
        Runnable sender=()->{
            try{gate.await();}catch(InterruptedException x){throw new AssertionError(x);}
            if(m.offer(7))posted.incrementAndGet();
        };
        Thread a=new Thread(sender),b=new Thread(sender);
        a.start();b.start();gate.countDown();a.join();b.join();
        yes(posted.get()==1);
        yes(m.take()==7);
        yes(m.offer(8)&&m.take()==8);
        System.out.println("Mailbox: newest of 10,000 frames, race between producers, and scheduling reset verified.");
    }
}
