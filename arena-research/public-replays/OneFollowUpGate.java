/**
 * Research-only, coalescing ticket for one earlier read after an independently
 * witnessed candidate. A ticket is not a prediction, legal tile or render.
 */
final class OneFollowUpGate {
    static final long EARLIEST_MS=120, LATEST_MS=285;
    private int epoch=Integer.MIN_VALUE;
    private long frameAt=-1, computedAt=-1;
    private boolean spentInEpisode;
    private long mostRecentTicketAt=-1;

    synchronized void onEpoch(int newEpoch){
        if(newEpoch<=epoch)return;
        epoch=newEpoch;
        invalidateTicket();
        spentInEpisode=false;
    }

    /** A clear or ambiguous observation cancels, but does not itself rearm. */
    synchronized void invalidateTicket(){frameAt=-1;computedAt=-1;}

    /** Call only after positive evidence that the earlier episode ended. */
    synchronized void observeClear(int frameEpoch,long observedAt) {
        if(frameEpoch!=epoch)return;
        if(observedAt<0 || (mostRecentTicketAt>=0 && (observedAt<mostRecentTicketAt
                || observedAt-mostRecentTicketAt<700)))return;
        invalidateTicket();
        spentInEpisode=false;
    }

    synchronized boolean arm(int frameEpoch,long fromFrame,long finished,boolean trustedScope){
        if(frameEpoch!=epoch || epoch<0)return false;
        if(!trustedScope){
            invalidateTicket();
            return false;
        }
        if(spentInEpisode||fromFrame<0||finished<fromFrame||finished-fromFrame>LATEST_MS)return false;
        if(mostRecentTicketAt>=0 && (finished<mostRecentTicketAt || finished-mostRecentTicketAt<700))return false;
        this.frameAt=fromFrame;
        this.computedAt=finished;
        this.spentInEpisode=true;
        this.mostRecentTicketAt=finished;
        return true;
    }

    /**
     * An ordinary read satisfies the pending follow-up too. A busy worker does
     * not overrun or extend a ticket. Visibility failure invalidates it.
     */
    synchronized boolean request(int tickEpoch,long now,boolean visible,boolean busy,boolean ordinaryDue){
        if(tickEpoch!=epoch || epoch<0)return false;
        if(!visible||now<0){invalidateTicket();return false;}
        if(frameAt<0||now<frameAt)return false;
        long age=now-frameAt;
        if(age>LATEST_MS){invalidateTicket();return false;}
        if(busy)return false;
        if(ordinaryDue){invalidateTicket();return false;}
        if(now<computedAt||age<EARLIEST_MS)return false;
        invalidateTicket();
        return true;
    }
}
