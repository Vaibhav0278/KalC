package com.flickcalc.app;

/** Which way a finger moved. No Android dependencies. */
public final class Flick {
    public static final int CENTER = 0, LEFT = 1, UP = 2, RIGHT = 3, DOWN = 4;

    private Flick() {}

    public static int direction(float dx, float dy, float threshold) {
        if (dx * dx + dy * dy < threshold * threshold) return CENTER;
        if (Math.abs(dx) > Math.abs(dy)) return dx < 0 ? LEFT : RIGHT;
        return dy < 0 ? UP : DOWN;
    }
}
