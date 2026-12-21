package dev.oryx.map;

import static dev.oryx.map.ControlMap.*;

/**
 * Owns one ordered stream of contacts. Thread confined. All arrays are reused,
 * so the receiver must consume the frame before returning. No timer, replay or
 * auto-fire. Only a change of real input produces output.
 */
public final class PointerEngine {
    public interface Receiver {
        void accept(int action,int count,int[] ids,float[] xs,float[] ys,long eventTime);
    }
    public static final int PRESS=0, RELEASE=1, MOTION=2, CANCEL=3, JOIN=5, LEAVE=6;
    private final int[] ids = new int[SLOTS];
    private final float[] xs = new float[SLOTS], ys = new float[SLOTS];
    private final float[] anchorX = new float[SLOTS], anchorY = new float[SLOTS];
    private final float[] grabX = new float[SLOTS], grabY = new float[SLOTS];
    private final boolean[] held = new boolean[8];
    private final ControlMap layout;
    private final Receiver sink;
    private final float left,top,right,bottom,cx,cy,unit;
    private float cursorX, cursorY;
    private int count, buttons;
    private long when;

    public PointerEngine(ControlMap profile, int l,int t,int w,int h,Receiver receiver) {
        if(w<2 || h<2 || l<0 || t<0) throw new IllegalArgumentException("Janela inválida");
        layout=profile.copy(); sink=receiver;
        left=l; top=t; right=l+w-1; bottom=t+h-1; unit=Math.min(w,h);
        cursorX=cx=l+w*.5f; cursorY=cy=t+h*.5f;
        for(int i=0;i<SLOTS;i++) {
            anchorX[i]=clamp(l+layout.x[i]*w,left,right);
            anchorY[i]=clamp(t+layout.y[i]*h,top,bottom);
        }
    }
    public int contacts(){return count;}
    public boolean mapped(int key){return layout.binding(key)>=0;}
    public void key(int code, boolean down, long stamp) {
        int binding=layout.binding(code);
        if(binding<0 || held[binding]==down) return;
        when=stamp;
        held[binding]=down;
        if(binding<4) {
            walk();
        } else {
            int slot=binding-3;
            if(down) {
                grabX[slot]=cursorX; grabY[slot]=cursorY;
                start(slot);
                if((slot==ATTACK || slot==SPECIAL) && aim(slot)) send(MOTION);
            } else end(slot);
        }
    }
    public void mouse(float x,float y,int mask,long stamp) {
        if(!Float.isFinite(x) || !Float.isFinite(y)) return;
        when=stamp; cursorX=x; cursorY=y;
        // Preserve the last aiming position even when MOVE and UP arrive together.
        boolean changed=aim(ATTACK);
        changed |= aim(SPECIAL);
        if(changed) send(MOTION);
        int flips=buttons^mask;
        for(int bit=1;bit<=16;bit<<=1) if((flips&bit)!=0 && (mask&bit)==0) key(-bit,false,stamp);
        for(int bit=1;bit<=16;bit<<=1) if((flips&bit)!=0 && (mask&bit)!=0) key(-bit,true,stamp);
        buttons=mask;
    }
    public void cancel(long stamp) {
        when=stamp;
        try { if(count>0) send(CANCEL); }
        finally {
            count=0; buttons=0; java.util.Arrays.fill(held,false);
        }
    }
    private void walk() {
        int a=(held[RIGHT]?1:0)-(held[LEFT]?1:0);
        int b=(held[DOWN]?1:0)-(held[UP]?1:0);
        if(a==0 && b==0) { end(MOVE); return; }
        if(index(MOVE)<0) start(MOVE);
        float length=unit*layout.walkRadius*((a!=0 && b!=0)?.70710678f:1f);
        if(position(index(MOVE),anchorX[MOVE]+a*length,anchorY[MOVE]+b*length)) send(MOTION);
    }
    private boolean aim(int slot) {
        int i=index(slot);
        if(i<0) return false;
        float a=cursorX-(layout.drag?grabX[slot]:cx);
        float b=cursorY-(layout.drag?grabY[slot]:cy);
        float distance=(float)Math.sqrt(a*a+b*b);
        float scale=layout.sensitivity*(layout.drag?1f:layout.aimRadius/.26f);
        if(distance>0) scale=Math.min(scale,layout.aimRadius*unit/distance);
        return position(i,anchorX[slot]+a*scale,anchorY[slot]+b*scale);
    }
    private static float clamp(float value,float low,float high) {
        return Math.max(low,Math.min(high,value));
    }
    private boolean position(int i,float x,float y) {
        x=clamp(x,left,right); y=clamp(y,top,bottom);
        if(Math.abs(xs[i]-x)<.23f && Math.abs(ys[i]-y)<.23f) return false;
        xs[i]=x; ys[i]=y; return true;
    }
    private void start(int slot) {
        int index=count++;
        ids[index]=slot; xs[index]=anchorX[slot]; ys[index]=anchorY[slot];
        send(index==0?PRESS:JOIN|(index<<8));
    }
    private void end(int slot) {
        int i=index(slot);
        if(i<0) return;
        send(count==1?RELEASE:LEAVE|(i<<8));
        --count;
        for(;i<count;i++) { ids[i]=ids[i+1]; xs[i]=xs[i+1]; ys[i]=ys[i+1]; }
    }
    private int index(int slot) {
        for(int i=0;i<count;i++) if(ids[i]==slot) return i;
        return -1;
    }
    private void send(int action) {
        sink.accept(action,count,ids,xs,ys,when);
    }
}
