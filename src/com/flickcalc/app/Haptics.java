package com.flickcalc.app;

import android.content.Context;
import android.os.Vibrator;

/**
 * Vibration feedback. VibrationEffect is newer than the platform jar this project
 * compiles against, so it is reached through reflection (present on every Android 8+).
 */
final class Haptics {
    static final int OFF = 0, LIGHT = 1, MEDIUM = 2, STRONG = 3;

    // Pulse length (ms) and power (1 to 255) for Off, Light, Medium, Strong. Android's preset
    // click effects have a fixed, gentle strength, so the pulses are spelled out instead.
    // Phones without power control ignore the second number, so the length grows too.
    private static final long[] TAP_MILLIS = {0, 18, 28, 45};
    private static final int[] TAP_POWER = {0, 160, 230, 255};
    private static final long[] TICK_MILLIS = {0, 12, 20, 30};
    private static final int[] TICK_POWER = {0, 130, 200, 255};

    private final Vibrator vibrator;
    int level = MEDIUM;

    Haptics(Context context) {
        vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
    }

    boolean available() {
        return vibrator != null && vibrator.hasVibrator();
    }

    /** A key went down. */
    void tap() {
        play(TAP_MILLIS[level], TAP_POWER[level]);
    }

    /** The finger crossed into a flick direction, or a held delete repeated. */
    void tick() {
        play(TICK_MILLIS[level], TICK_POWER[level]);
    }

    /** Two pulses for an error. */
    void error() {
        if (level == OFF || !available()) return;
        long[] timings = {0, 60, 80, 90};
        int[] power = {0, TAP_POWER[level], 0, TAP_POWER[level]};
        try {
            Class<?> effect = Class.forName("android.os.VibrationEffect");
            Object e = effect.getMethod("createWaveform", long[].class, int[].class, int.class)
                    .invoke(null, timings, power, -1);
            Vibrator.class.getMethod("vibrate", effect).invoke(vibrator, e);
        } catch (Exception ex) {
            vibrator.vibrate(timings, -1);
        }
    }

    private void play(long millis, int power) {
        if (level == OFF || !available()) return;
        try {
            Class<?> effect = Class.forName("android.os.VibrationEffect");
            Object e = effect.getMethod("createOneShot", long.class, int.class)
                    .invoke(null, millis, power);
            Vibrator.class.getMethod("vibrate", effect).invoke(vibrator, e);
        } catch (Exception ex) {
            vibrator.vibrate(millis);
        }
    }
}
