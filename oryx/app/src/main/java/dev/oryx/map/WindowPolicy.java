package dev.oryx.map;

/** Rules shared by phone, desktop windows and external displays. */
public final class WindowPolicy {
    private WindowPolicy() {}

    /** Clip freeform windows to the visible area. On DeX a maximized game's
     * shadow or border can start outside the display. */
    public static int[] visible(int left,int top,int right,int bottom,int width,int height) {
        if (width<=0 || height<=0) return null;
        left=Math.max(left,0);
        top=Math.max(top,0);
        right=Math.min(right,width);
        bottom=Math.min(bottom,height);
        if (right<=left || bottom<=top || right-left<100 || bottom-top<100) return null;
        return new int[]{left,top,right,bottom};
    }

    // Focus and active touch are distinct. Never substitute an arbitrary
    // background window for a matching foreground window.
    public static int priority(boolean focused,boolean active,boolean conflict,
                               boolean current,boolean launch) {
        if(conflict || !(focused || active)) return -1;
        return (focused?8:0)+(active?4:0)+(current?2:0)+(launch?1:0);
    }

    public static boolean blocksInput(boolean focused,int width,int height,int densityDpi) {
        // A hardware keyboard may leave a collapsed IME strip on the display.
        return focused || (width>0 && height>0 && (long)height*160 >= 72L*densityDpi);
    }
}
