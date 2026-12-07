package org.arena.capture;

import java.util.function.Consumer;

/** Exception boundary between Android callbacks and one recoverable unit of work. */
final class CaptureBoundary {
    private CaptureBoundary() {}

    static void run(Runnable work,Consumer<RuntimeException> failed){
        try{work.run();}
        catch(RuntimeException error){failed.accept(error);}
    }

    static void poll(Runnable sample,Runnable next,Consumer<RuntimeException> failed){
        try{run(sample,failed);}
        finally{next.run();}
    }

    static boolean analyze(long frameAt,long now,int round,int expectedRound,int epoch,int expectedEpoch,
                           boolean active,boolean finished,boolean visible){
        return current(round,expectedRound,epoch,expectedEpoch,active,finished,visible)
            && Freshness.accept(frameAt,now,epoch,expectedEpoch,visible,Freshness.OBSERVATION_MAX_AGE_MS);
    }

    static boolean current(int round,int expectedRound,int epoch,int expectedEpoch,
                           boolean active,boolean finished,boolean visible){
        return active&&!finished&&visible&&round==expectedRound&&epoch==expectedEpoch;
    }
}

