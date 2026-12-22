package dev.oryx.map;

/** Normalize paired DOWN/BUTTON_PRESS and BUTTON_RELEASE/UP events. Some
 * mouse drivers report zero or incomplete masks on captured motion. */
public final class ButtonState {
    private int held;
    public void reset(){held=0;}
    public int update(int action,int state,int changed) {
        int mask=state & 31;
        int button=changed & 31;
        switch(action) {
            case 0: // DOWN
                held=mask!=0 ? mask : (held==0 ? 1 : held);
                break;
            case 11: // BUTTON_PRESS
                held |= mask|button;
                break;
            case 12: // BUTTON_RELEASE
                held=button!=0 ? held & ~button : mask;
                break;
            case 1: // UP (last button)
            case 3: // CANCEL
                held=0;
                break;
            case 2: // MOVE
                if(mask!=0)held=mask;
                break;
            case 7: // HOVER_MOVE
                held=mask;
                break;
            default:
                break;
        }
        return held;
    }
}
