package dev.oryx.map;

interface ITouch {
    int open(boolean lab, int screen, int left, int top, int width, int height, IBinder client) = 1;
    boolean frame(int action, int count, in int[] ids, in float[] xs, in float[] ys, long stamp) = 2;
    void close() = 3;
    void destroy() = 16777114;
}
