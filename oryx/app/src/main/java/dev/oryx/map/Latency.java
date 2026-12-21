package dev.oryx.map;

import java.util.Arrays;

/** Event uptime -> return of the local submission call, never screen latency. */
public final class Latency {
    private final long[] times=new long[256];
    private int size, next;
    public synchronized void add(long stamp,long now) {
        if(now<stamp || stamp<1) return;
        times[next]=(now-stamp);
        next=(next+1)%times.length;
        if(size<times.length) size++;
    }
    public synchronized void reset(){ size=0; next=0; }
    public synchronized long[] snapshot() {
        if(size==0) return new long[3];
        long[] copy=Arrays.copyOf(times,size);
        Arrays.sort(copy);
        return new long[]{size,copy[(size-1)/2],copy[(int)Math.ceil(size*.95)-1]};
    }
}
