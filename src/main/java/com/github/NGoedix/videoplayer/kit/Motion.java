package com.github.NGoedix.videoplayer.kit;

import net.minecraft.util.Util;

/** Calm, broadcast-style motion: long ease-outs, short exits, no bounce. All times in milliseconds. */
public final class Motion {

    private Motion() {}

    public static long now() {
        return Util.getMillis();
    }

    /** Linear progress 0..1 of something that began at {@code start}, waits {@code delay} and lasts {@code duration}. */
    public static float progress(long now, long start, long delay, long duration) {
        return Ink.clamp01((now - start - delay) / (float) Math.max(1, duration));
    }

    /** The standard entrance curve: fast start, very long settle. */
    public static float out(float t) {
        float q = 1f - t;
        return 1f - q * q * q * q;
    }

    public static float inOut(float t) {
        return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
    }

    public static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /** A value that glides to its target at the same pace whatever the frame rate. */
    public static final class Glide {
        private final float tauMs;
        private float value;
        private long last = now();

        /** @param settleMs roughly how long it takes to arrive */
        public Glide(float settleMs, float initial) {
            tauMs = settleMs / 4f;
            value = initial;
        }

        public float to(float target) {
            long now = now();
            float dt = now - last;
            last = now;
            if (dt > 1000f) {
                value = target;
            } else if (dt > 0f) {
                value += (target - value) * (1f - (float) Math.exp(-dt / tauMs));
                if (Math.abs(target - value) < 0.002f) value = target;
            }
            return value;
        }
    }
}
