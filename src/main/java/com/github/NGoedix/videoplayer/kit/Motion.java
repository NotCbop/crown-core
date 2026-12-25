package com.github.NGoedix.videoplayer.kit;

import com.github.NGoedix.videoplayer.settings.CrownConfig;
import net.minecraft.util.Util;

/** Calm, broadcast-style motion: long ease-outs, short exits, no bounce. All times in milliseconds. */
public final class Motion {

    private Motion() {}

    public static long now() {
        return Util.getMillis();
    }

    /** The player asked for less movement: things should appear in place with a short fade. */
    public static boolean reduced() {
        return CrownConfig.reducedMotion.get();
    }

    /** Linear progress 0..1 of something that began at {@code start}, waits {@code delay} and lasts {@code duration}. */
    public static float progress(long now, long start, long delay, long duration) {
        if (reduced()) {
            delay = 0;
            duration = Math.min(duration, 120);
        }
        return Ink.clamp01((now - start - delay) / (float) Math.max(1, duration));
    }

    /** The standard entrance curve: fast start, very long settle. */
    public static float out(float t) {
        float q = 1f - t;
        return 1f - q * q * q * q;
    }

    public static float outCubic(float t) {
        float q = 1f - t;
        return 1f - q * q * q;
    }

    public static float in(float t) {
        return t * t * t;
    }

    public static float inOut(float t) {
        return t < 0.5f ? 4f * t * t * t : 1f - (float) Math.pow(-2f * t + 2f, 3) / 2f;
    }

    public static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }

    public static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /** Pixels still to travel for a slide-in ({@code distance} at p = 0, 0 at p = 1); nothing in reduced motion. */
    public static float slide(float p, float distance) {
        return reduced() ? 0f : (1f - out(p)) * distance;
    }

    /** A value that glides to its target at the same pace whatever the frame rate. */
    public static final class Glide {
        private final float tauMs;
        private float value;
        private float target;
        private long last;
        private boolean started;
        private boolean fades;

        /** @param settleMs roughly how long it takes to arrive */
        public Glide(float settleMs) {
            this.tauMs = settleMs / 4f;
        }

        public Glide(float settleMs, float initial) {
            this(settleMs);
            snap(initial);
        }

        public void snap(float v) {
            value = target = v;
            started = true;
            last = now();
        }

        public float to(float newTarget) {
            if (!started) snap(newTarget);
            target = newTarget;
            return get();
        }

        /** {@link #to} for an opacity: with reduced motion it still takes a moment, since fading in place is not movement. */
        public float fade(float newTarget) {
            fades = true;
            return to(newTarget);
        }

        public float get() {
            long now = now();
            float dt = now - last;
            last = now;
            if (dt <= 0f) return value;
            boolean calm = reduced();
            if (calm && !fades || dt > 1000f) {
                value = target;
            } else {
                value += (target - value) * (1f - (float) Math.exp(-dt / (calm ? Math.min(tauMs, 30f) : tauMs)));
                if (Math.abs(target - value) < 0.002f) value = target;
            }
            return value;
        }

        public float target() {
            return target;
        }

        public boolean moving() {
            return Math.abs(target - value) > 0.002f;
        }
    }
}
