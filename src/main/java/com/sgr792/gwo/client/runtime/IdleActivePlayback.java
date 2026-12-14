package com.sgr792.gwo.client.runtime;

/** A local playback clock: actions hold idle at frame zero instead of advancing it offscreen. */
final class IdleActivePlayback {
    static final float ENTER_SECONDS=.08F;
    // Camera/hand passes and server clock corrections can briefly sample an older
    // interpolation point. Hold the high-water mark for up to five game ticks;
    // a larger rewind still resets, as do explicit weapon/world lifecycle resets.
    static final double CLOCK_REWIND_TOLERANCE_SECONDS=.25;
    record Sample(float time,float weight) {}
    private Object owner;
    private double last=Double.NaN,start;
    private boolean blocked;
    private double exitStart,exitTime;
    private float exitWeight;

    Sample sample(Object key,float now,boolean busy) {
        return sample(key, (double) now, busy, 0);
    }

    Sample sample(Object key,double now,boolean busy,float loopLength) {
        if(owner==key && Double.isFinite(last) && now<last
                && last-now<=CLOCK_REWIND_TOLERANCE_SECONDS) {
            now=last;
        }
        if(owner!=key || !Double.isFinite(last) || now<last) {
            owner=key;start=now;blocked=busy;exitStart=now;exitTime=0;exitWeight=0;
        }
        last=now;
        if(busy) {
            if(!blocked) {
                double elapsed=Math.max(0,now-start);
                exitStart=now;
                exitTime=Math.max(0,elapsed-ENTER_SECONDS);
                exitWeight=smooth((float)Math.clamp(elapsed/ENTER_SECONDS,0.0,1.0));
                blocked=true;
            }
            float fade=1F-smooth((float)Math.clamp((now-exitStart)/ENTER_SECONDS,0.0,1.0));
            return new Sample(phase(exitTime,loopLength),exitWeight*fade);
        }
        if(blocked) {start=now;blocked=false;}
        double elapsed=Math.max(0,now-start);
        float weight=(float)Math.clamp(elapsed/ENTER_SECONDS,0.0,1.0);
        weight=weight*weight*(3-2*weight);
        // Blend into the first frame, then advance the clip from that frame.
        return new Sample(phase(Math.max(0,elapsed-ENTER_SECONDS),loopLength),weight);
    }
    // Reduce in double before casting: even a very long uninterrupted idle stays smooth.
    private static float phase(double time,float length) {
        return (float)(length>0 && Float.isFinite(length) ? time%length : time);
    }
    private static float smooth(float value) {return value*value*(3F-2F*value);}
    void clear() {owner=null;last=Double.NaN;start=0;blocked=false;}
}
