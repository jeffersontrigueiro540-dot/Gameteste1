package dev.oryx.map;

/** Window-relative layout. Physical key codes are Android KeyEvent values.
 * Negative bindings correspond to MotionEvent button masks. */
public final class ControlMap {
    public static final int UP=0, LEFT=1, DOWN=2, RIGHT=3, FIRE=4, SUPER=5, GADGET=6, HYPER=7;
    public static final int MOVE=0, ATTACK=1, SPECIAL=2, ACCESSORY=3, CHARGE=4, SLOTS=5;
    public final int[] keys = {51,29,47,32,-1,-2,45,33}; // W A S D M1 M2 Q E
    public final float[] x = {.155f,.873f,.758f,.912f,.794f};
    public final float[] y = {.716f,.685f,.803f,.452f,.514f};
    public float sensitivity=1f, walkRadius=.112f, aimRadius=.105f;
    public boolean drag=false;

    public ControlMap copy() {
        ControlMap c = new ControlMap();
        System.arraycopy(keys,0,c.keys,0,keys.length);
        System.arraycopy(x,0,c.x,0,SLOTS);
        System.arraycopy(y,0,c.y,0,SLOTS);
        c.sensitivity=sensitivity; c.walkRadius=walkRadius; c.aimRadius=aimRadius; c.drag=drag;
        return c;
    }
    public int binding(int code) {
        for(int i=0;i<keys.length;i++) if(keys[i]==code) return i;
        return -1;
    }
    public void assign(int index,int code) {
        if(code==0) return;
        int old=binding(code);
        if(old>=0) keys[old]=keys[index];
        keys[index]=code;
    }
}
