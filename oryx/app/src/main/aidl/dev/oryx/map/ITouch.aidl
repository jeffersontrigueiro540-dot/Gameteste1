package dev.oryx.map;

interface ITouch {
    int open(String pkg, int expectedUid, int screen, int left, int top, int width, int height, IBinder client) = 1;
    boolean frame(int action, int count, in int[] ids, in float[] xs, in float[] ys, long stamp, boolean follow, float nextX, float nextY) = 2;
    void close() = 3;
    int[] focusedBounds(String pkg, int expectedUid) = 4;
    void destroy() = 16777114;
}
