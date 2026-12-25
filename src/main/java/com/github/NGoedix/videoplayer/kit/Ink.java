package com.github.NGoedix.videoplayer.kit;

/** Crown's colours and the few bits of colour maths the kit needs. Colours are 0xRRGGBB; {@link #a} makes them ARGB. */
public final class Ink {

    // The gold ramp of the event's own plates.
    public static final int GOLD_OUTLINE = 0x4A1508;
    public static final int GOLD_EDGE = 0xFFFBEA;
    public static final int GOLD_LIGHT = 0xFFF27A;
    public static final int GOLD = 0xFFD21A;
    public static final int GOLD_WARM = 0xF9B80F;
    public static final int GOLD_UNDER = 0xD9780A;
    public static final int GOLD_DEEP = 0xA34E06;

    public static final int ROYAL = 0x1F62E0;
    public static final int BRIGHT = 0x3F86FF;
    public static final int DEEP = 0x123C9C;
    public static final int NIGHT = 0x14224A;
    public static final int INK = 0x0B1430;

    public static final int WHITE = 0xFFFFFF;
    public static final int CREAM = 0xFFF9E8;
    public static final int PAPER = 0xFBEFD0;
    public static final int PAPER_INK = 0x5A2A12;

    public static final int GOOD = 0x7BE04B;
    public static final int BAD = 0xFF5A4D;
    public static final int WARN = 0xFFB02E;

    private Ink() {}

    /** ARGB from an alpha (0..1) and an RGB. */
    public static int a(float alpha, int rgb) {
        int v = Math.round(clamp01(alpha) * 255f);
        return (v << 24) | (rgb & 0xFFFFFF);
    }

    public static int solid(int rgb) {
        return 0xFF000000 | rgb;
    }

    /** Blend of two RGBs, t = 0 gives {@code from}. */
    public static int mix(int from, int to, float t) {
        t = clamp01(t);
        int r = Math.round(((from >> 16) & 255) + (((to >> 16) & 255) - ((from >> 16) & 255)) * t);
        int g = Math.round(((from >> 8) & 255) + (((to >> 8) & 255) - ((from >> 8) & 255)) * t);
        int b = Math.round((from & 255) + ((to & 255) - (from & 255)) * t);
        return (r << 16) | (g << 8) | b;
    }

    /** Lighter enamel: towards white, keeping the colour. */
    public static int light(int rgb, float amount) {
        return mix(rgb, 0xFFFFFF, amount);
    }

    /** Darker enamel: multiplied down and pulled a little towards blue, the way the team cards shade. */
    public static int dark(int rgb, float amount) {
        float k = 1f - clamp01(amount);
        int r = Math.round(((rgb >> 16) & 255) * k * (1f - 0.10f * amount));
        int g = Math.round(((rgb >> 8) & 255) * k * (1f - 0.06f * amount));
        int b = Math.round(Math.min(255f, (rgb & 255) * k + 14f * amount));
        return (r << 16) | (g << 8) | b;
    }

    /** Hard text shadow that belongs to the surface behind the text. */
    public static int shadowOn(int surface) {
        return dark(surface, 0.62f);
    }

    /** Secondary text: a pale tint of the surface it sits on, never grey. */
    public static int quietOn(int surface) {
        return mix(light(surface, 0.72f), CREAM, 0.12f);
    }

    /** Perceived brightness 0..1, to choose between white and dark lettering. */
    public static float luma(int rgb) {
        return (0.299f * ((rgb >> 16) & 255) + 0.587f * ((rgb >> 8) & 255) + 0.114f * (rgb & 255)) / 255f;
    }

    /** Lettering colour for a surface: warm white, or deep maroon on yellow/gold/paper. */
    public static int textOn(int surface) {
        return luma(surface) > 0.74f ? GOLD_OUTLINE : CREAM;
    }

    public static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }
}
