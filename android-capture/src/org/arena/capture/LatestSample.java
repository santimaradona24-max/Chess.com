package org.arena.capture;

/** A producer can replace stale work without filling the Android main queue. */
final class LatestSample<T> {
    private T sample;
    private boolean posted;
    synchronized boolean offer(T incoming){
        if(incoming==null)throw new IllegalArgumentException();
        sample=incoming;
        if(posted)return false;
        posted=true;
        return true;
    }
    synchronized T take(){
        T newest=sample;
        sample=null;
        posted=false;
        return newest;
    }
}
