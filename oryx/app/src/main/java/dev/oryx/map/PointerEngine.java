package dev.oryx.map;

import static dev.oryx.map.ControlMap.*;

/** Single ordered, allocation-free stream. Each output is tied to a manual
 * input, except lifting an idle camera finger and cancelling on focus loss. */
public final class PointerEngine {
    public interface Receiver {
        void accept(int action,int count,int[] ids,float[] xs,float[] ys,long eventTime);
    }
    public static final int PRESS=0, RELEASE=1, MOTION=2, CANCEL=3, JOIN=5, LEAVE=6;
    private final int[] ids = new int[LIMIT];
    private final float[] xs=new float[LIMIT],ys=new float[LIMIT];
    private final float[] anchorX=new float[SLOTS],anchorY=new float[SLOTS];
    private final float[] grabX=new float[SLOTS],grabY=new float[SLOTS];
    private final boolean[] held=new boolean[CAMERA+3];
    private final ControlMap layout;
    private final Receiver sink;
    private final float left,top,right,bottom,cx,cy,unit;
    private float cursorX,cursorY, filteredX,filteredY, lastX,lastY;
    private boolean absoluteKnown=false;
    private int count,buttons;
    private long when;

    public PointerEngine(ControlMap profile,int l,int t,int w,int h,Receiver receiver){
        if(w<2||h<2||l<0||t<0)throw new IllegalArgumentException("Janela inválida");
        layout=profile.copy();sink=receiver;
        left=l;top=t;right=l+w-1;bottom=t+h-1;unit=Math.min(w,h);
        cursorX=cx=l+w*.5f;cursorY=cy=t+h*.5f;
        for(int i=0;i<SLOTS;i++){
            anchorX[i]=clamp(l+layout.x[i]*w,left,right);
            anchorY[i]=clamp(t+layout.y[i]*h,top,bottom);
        }
    }
    public int contacts(){return count;}
    public boolean mapped(int key){return layout.binding(key)>=0;}
    public void key(int code,boolean down,long stamp){
        int binding=layout.binding(code);
        if(binding<0||held[binding]==down)return;
        when=stamp; held[binding]=down;
        if(binding<4){walk();return;}
        int slot=binding-3;
        int kind=layout.kind[slot];
        if(!down){ if(kind!=TOGGLE)end(slot); return; }
        if(kind==TOGGLE && index(slot)>=0){end(slot);return;}
        if(slot==QUICK && index(ATTACK)>=0)return;
        grabX[slot]=grabY[slot]=0;
        if(!start(slot))return;
        if(kind==TAP)end(slot);
        else if(kind==AIM && !layout.drag && aim(slot))send(MOTION);
    }
    public void wheel(int sign,long stamp){
        if(sign==0)return;
        int code=sign>0?WHEEL_UP:WHEEL_DOWN;
        key(code,true,stamp);key(code,false,stamp);
    }
    public void mouse(float x,float y,int mask,long stamp){
        if(!Float.isFinite(x)||!Float.isFinite(y))return;
        float dx=absoluteKnown?x-lastX:0,dy=absoluteKnown?y-lastY:0;
        lastX=x;lastY=y;absoluteKnown=true;
        update(dx,dy,x-cx,y-cy,mask,stamp,false);
    }
    public void relative(float dx,float dy,int mask,long stamp){
        if(!Float.isFinite(dx)||!Float.isFinite(dy))return;
        update(dx,dy,0,0,mask,stamp,true);
    }
    private void update(float dx,float dy,float ax,float ay,int mask,long stamp,boolean relative){
        when=stamp;
        float factor=1;
        if(dx!=0||dy!=0){
            if(layout.accelerate)factor+=Math.min(1f,(Math.abs(dx)+Math.abs(dy))*.012f);
            if(layout.smooth>0){
                float k=layout.smooth*.92f;
                dx=filteredX=filteredX*k+dx*(1-k);
                dy=filteredY=filteredY*k+dy*(1-k);
            }
        }
        float hx=layout.horizontal,vy=layout.vertical*(layout.invert?-1:1);
        dx*=hx*factor;dy*=vy*factor;
        if(relative){
            // Bound the virtual stick radially so returning from a long sweep
            // never requires travelling back from beyond the display.
            float vx=cursorX-cx+dx,vy2=cursorY-cy+dy;
            float max=unit*.29f,dist=(float)Math.sqrt(vx*vx+vy2*vy2);
            float k=dist>max?max/dist:1;
            cursorX=cx+vx*k;cursorY=cy+vy2*k;
        }else{
            float k=absoluteKnown?layout.smooth*.92f:0;
            cursorX=cx+(cursorX-cx)*k+ax*hx*(1-k);
            cursorY=cy+(cursorY-cy)*k+ay*vy*(1-k);
        }
        boolean changed=false;
        for(int i=0;i<count;i++){
            int slot=ids[i];
            if(slot==MOVE)continue;
            int kind=layout.kind[slot];
            if(kind==DRAG||kind==AIM && layout.drag){
                grabX[slot]=clamp(grabX[slot]+dx,-unit,unit);
                grabY[slot]=clamp(grabY[slot]+dy,-unit,unit);
            }
            if(kind==AIM||kind==DRAG)changed|=aim(slot);
        }
        if(changed)send(MOTION);
        if(dx!=0||dy!=0){
            if(layout.fps)look(CAMERA,dx,dy);
            for(int s=1;s<CAMERA;s++)if(layout.enabled[s]&&layout.kind[s]==LOOK&&held[s+3])look(s,dx,dy);
        }
        int flips=buttons^mask;
        for(int bit=1;bit<=16;bit<<=1)if((flips&bit)!=0&&(mask&bit)==0)key(-bit,false,stamp);
        for(int bit=1;bit<=16;bit<<=1)if((flips&bit)!=0&&(mask&bit)!=0)key(-bit,true,stamp);
        buttons=mask;
    }
    private void look(int slot,float dx,float dy){
        float g=layout.gain[slot]*layout.sensitivity;
        int i=index(slot);
        if(i>=0 && (Math.abs(xs[i]+dx*g-anchorX[slot])>unit*.225f ||
                    Math.abs(ys[i]+dy*g-anchorY[slot])>unit*.225f ||
                    xs[i]+dx*g<left || xs[i]+dx*g>right || ys[i]+dy*g<top || ys[i]+dy*g>bottom)){
            end(slot);i=-1;
        }
        if(i<0){ if(!start(slot))return; i=index(slot); }
        if(position(i,xs[i]+dx*g,ys[i]+dy*g))send(MOTION);
    }
    public void liftCamera(long stamp){when=stamp;end(CAMERA);}
    public void cancel(long stamp){
        when=stamp;
        try{ if(count>0)send(CANCEL); }
        finally{count=0;buttons=0;absoluteKnown=false;filteredX=filteredY=0;
            cursorX=cx;cursorY=cy;java.util.Arrays.fill(held,false);}
    }
    private void walk(){
        int a=(held[RIGHT]?1:0)-(held[LEFT]?1:0);
        int b=(held[DOWN]?1:0)-(held[UP]?1:0);
        if(a==0&&b==0){end(MOVE);return;}
        if(index(MOVE)<0&&!start(MOVE))return;
        float length=unit*layout.walkRadius*((a!=0&&b!=0)?.70710678f:1f);
        if(position(index(MOVE),anchorX[MOVE]+a*length,anchorY[MOVE]+b*length))send(MOTION);
    }
    private boolean aim(int slot){
        int i=index(slot);
        if(i<0)return false;
        boolean drag=layout.drag||layout.kind[slot]==DRAG;
        float a=drag?grabX[slot]:cursorX-cx,b=drag?grabY[slot]:cursorY-cy;
        float distance=(float)Math.sqrt(a*a+b*b);
        float scale=layout.sensitivity*layout.gain[slot]*(drag?1f:layout.aimRadius/.26f);
        if(distance<=unit*layout.dead)scale=0;
        else scale=Math.min(scale,layout.aimRadius*unit/distance);
        return position(i,anchorX[slot]+a*scale,anchorY[slot]+b*scale);
    }
    private boolean start(int slot){
        if(index(slot)>=0||count==LIMIT)return false;
        int i=count++;ids[i]=slot;xs[i]=anchorX[slot];ys[i]=anchorY[slot];
        send(i==0?PRESS:JOIN|(i<<8));return true;
    }
    private static float clamp(float value,float low,float high) {
        return Math.max(low,Math.min(high,value));
    }
    private boolean position(int i,float x,float y) {
        x=clamp(x,left,right); y=clamp(y,top,bottom);
        if(Math.abs(xs[i]-x)<.23f && Math.abs(ys[i]-y)<.23f) return false;
        xs[i]=x; ys[i]=y; return true;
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
