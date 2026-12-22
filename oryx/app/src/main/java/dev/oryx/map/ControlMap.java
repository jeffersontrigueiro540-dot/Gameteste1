package dev.oryx.map;

import java.util.Arrays;

/** Stable IDs are also Android pointer ids. At most ten fingers are down at once.
 * Slots 5 and 23 are a linked quick shot and a mouse-driven camera. */
public final class ControlMap {
    public static final int UP=0, LEFT=1, DOWN=2, RIGHT=3, FIRE=4, SUPER=5, GADGET=6, HYPER=7;
    public static final int MOVE=0, ATTACK=1, SPECIAL=2, ACCESSORY=3, CHARGE=4, QUICK=5,
        CAMERA=23, SLOTS=24, LIMIT=10;
    public static final int HOLD=0, TAP=1, AIM=2, DRAG=3, TOGGLE=4, LOOK=5;
    public static final int WHEEL_UP=-32, WHEEL_DOWN=-64;
    public final int[] keys=new int[CAMERA+3], kind=new int[SLOTS];
    public final float[] x=new float[SLOTS], y=new float[SLOTS], size=new float[SLOTS],
        opacity=new float[SLOTS], gain=new float[SLOTS];
    public final boolean[] enabled=new boolean[SLOTS];
    public float sensitivity=1f, walkRadius=.112f, aimRadius=.105f, horizontal=1f, vertical=1f,
        smooth=0, dead=0;
    public boolean drag=false, invert=false, accelerate=false, fps=false, capture=true,
        reticle=false, fast=true, invisible=false, telemetry=false, showKeys=false;
    public int crossSize=12, crossColor=0;
    public boolean xbox=false, altTriggers=false, startCursor=false;
    public int cursorStyle=0,cursorSize=24,cursorColor=0,minTouchMs=0;
    public float cursorSpeed=1f;
    public static final int ALT_RT=54, ALT_LT=50; // Z, V

    public ControlMap(){
        System.arraycopy(new int[]{51,29,47,32,-1,-2,45,33,62},0,keys,0,9);
        System.arraycopy(new float[]{.155f,.873f,.758f,.912f,.794f},0,x,0,5);
        System.arraycopy(new float[]{.716f,.685f,.803f,.452f,.514f},0,y,0,5);
        Arrays.fill(size,1f); Arrays.fill(opacity,1f); Arrays.fill(gain,1f);
        Arrays.fill(enabled,0,QUICK+1,true);
        kind[ATTACK]=kind[SPECIAL]=AIM;
        kind[ACCESSORY]=DRAG; kind[QUICK]=TAP;
        kind[CAMERA]=LOOK; x[CAMERA]=.67f; y[CAMERA]=.40f;
        link();
    }
    public void link(){ x[QUICK]=x[ATTACK]; y[QUICK]=y[ATTACK]; enabled[CAMERA]=fps; }
    public void fpsPreset(){
        fps=true; capture=true; reticle=true; minTouchMs=32;
        kind[ATTACK]=kind[SPECIAL]=kind[ACCESSORY]=HOLD;
        enabled[QUICK]=false; keys[QUICK+3]=0;
        int jump=add(-1); assign(jump+3,62); x[jump]=.925f; y[jump]=.37f;
        link();
    }
    private void pad(int slot,int key,int px,int py){
        enabled[slot]=true;
        if(slot!=MOVE && slot!=CAMERA)keys[slot+3]=key;
        x[slot]=px/1536f; y[slot]=py/725f;
        size[slot]=(slot>=12 && slot<=15)?.68f:.88f;
    }
    /** Normalized centres for the wide landscape touch layout. */
    public void xboxPreset(){
        restore(new ControlMap());
        fps=true; xbox=true; altTriggers=true; minTouchMs=42;
        enabled[QUICK]=false;keys[QUICK+3]=0;
        kind[ATTACK]=kind[SPECIAL]=kind[ACCESSORY]=HOLD;
        walkRadius=.082f;aimRadius=.082f;
        pad(MOVE,0,397,363);
        pad(ATTACK,-1,1462,267);  // RT
        pad(SPECIAL,-2,166,266);  // LT
        pad(ACCESSORY,45,301,133);pad(CHARGE,33,1328,133);
        pad(6,62,1232,453); pad(7,46,1141,362); // A, X
        pad(8,31,1323,362); pad(9,34,1232,272); // B, Y
        pad(10,59,303,595); pad(11,113,1328,595);
        pad(12,19,621,545);pad(13,20,621,630);
        pad(14,21,578,587);pad(15,22,664,587);
        pad(CAMERA,0,1008,588);
        link();
    }
    public int alternate(int code){
        if(!xbox || !altTriggers || binding(code)>=0)return -1;
        if(code==ALT_RT && enabled[ATTACK])return FIRE;
        if(code==ALT_LT && enabled[SPECIAL])return SUPER;
        return -1;
    }
    public boolean cursorShortcut(){
        // Keep existing bindings, including modifier combinations, intact.
        for(int k:keys)if(k>0 && k%1000==140)return false;
        return true;
    }
    public ControlMap copy(){ ControlMap m=new ControlMap(); m.restore(this);return m; }
    public void restore(ControlMap c){
        System.arraycopy(c.keys,0,keys,0,keys.length);
        System.arraycopy(c.enabled,0,enabled,0,SLOTS);
        System.arraycopy(c.kind,0,kind,0,SLOTS);
        for(int i=0;i<SLOTS;i++){
            x[i]=c.x[i];y[i]=c.y[i];size[i]=c.size[i];opacity[i]=c.opacity[i];gain[i]=c.gain[i];
        }
        sensitivity=c.sensitivity;walkRadius=c.walkRadius;aimRadius=c.aimRadius;drag=c.drag;
        horizontal=c.horizontal;vertical=c.vertical;smooth=c.smooth;dead=c.dead;
        invert=c.invert;accelerate=c.accelerate;fps=c.fps;capture=c.capture;
        reticle=c.reticle;fast=c.fast;invisible=c.invisible;telemetry=c.telemetry;
        showKeys=c.showKeys;
        xbox=c.xbox;altTriggers=c.altTriggers;startCursor=c.startCursor;
        cursorStyle=c.cursorStyle;cursorSize=c.cursorSize;cursorColor=c.cursorColor;
        cursorSpeed=c.cursorSpeed; minTouchMs=c.minTouchMs;
        crossSize=c.crossSize;crossColor=c.crossColor;link();
    }
    public boolean present(int i){return i<4 ? enabled[0] : enabled[i-3];}
    public int binding(int code){
        if(code==0)return -1;
        for(int i=0;i<keys.length;i++) if(keys[i]==code && present(i))return i;
        return -1;
    }
    public int resolve(int code,int mods){
        if(code>0 && mods!=0 && binding(code+mods)>=0)return code+mods;
        return code;
    }
    public void assign(int index,int code){
        if(code==0 || !present(index))return;
        int old=binding(code);
        if(old>=0)keys[old]=keys[index];
        keys[index]=code;
    }
    public void remove(int slot){
        enabled[slot]=false;
        if(slot==CAMERA)fps=false;
        else if(slot==MOVE)Arrays.fill(keys,0,4,0);
        else keys[slot+3]=0;
    }
    public int spare(){
        for(int k:new int[]{34,46,31,42,54,52,50,30,48,35,36,37,38,39,40,41,43,44,49,53,55,56,69,70,76,66,62})
            if(binding(k)<0 && alternate(k)<0)return k;
        for(int k=7;k<=16;k++)if(binding(k)<0 && alternate(k)<0)return k;
        return 0;
    }
    public int add(int source){
        for(int i=QUICK+1;i<CAMERA;i++) if(!enabled[i]){
            enabled[i]=true; keys[i+3]=spare();
            kind[i]=source>0 ? kind[source]:HOLD;
            gain[i]=source>=0 ? gain[source]:1;
            size[i]=source>=0 ? size[source]:1;
            opacity[i]=source>=0 ? opacity[source]:1;
            x[i]=source>=0 ? x[source]+(x[source]>.83f?-.10f:.10f):.31f+((i-6)%5)*.087f;
            y[i]=source>=0 ? y[source]+(y[source]>.80f?-.12f:.12f):.31f+((i-6)/5)*.17f;
            return i;
        }
        return -1;
    }
}
