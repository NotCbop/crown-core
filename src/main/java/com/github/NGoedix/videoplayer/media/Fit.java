package com.github.NGoedix.videoplayer.media;

/**
 * How big a picture is drawn and how many pixels are kept of it. Big pictures are scaled down once, to exactly the
 * screen pixels they cover, which looks far better than letting the graphics card skip pixels every frame.
 *
 * @param w      size on screen in GUI pixels
 * @param px     size of the texture
 * @param smooth false for small pixel art, which is enlarged in whole steps
 */
record Fit(float w, float h, int px, int py, boolean smooth) {

    /** Up to this size a picture counts as pixel art. */
    private static final int PIXEL_ART = 256;

    /** The largest size of a {@code srcW x srcH} picture that fits a box in GUI pixels. */
    static Fit of(int srcW, int srcH, float boxW, float boxH, float guiScale) {
        float k = Math.min(boxW * guiScale / srcW, boxH * guiScale / srcH);
        if (k > 1f && Math.max(srcW, srcH) <= PIXEL_ART) {
            float steps = (float) Math.floor(k) / guiScale;
            return new Fit(srcW * steps, srcH * steps, srcW, srcH, false);
        }
        k = Math.min(k, 2f);
        int w = Math.max(1, Math.round(srcW * k / guiScale)), h = Math.max(1, Math.round(srcH * k / guiScale));
        if (k >= 1f) return new Fit(w, h, srcW, srcH, true);
        return new Fit(w, h, Math.clamp(Math.round(w * guiScale), 1, srcW), Math.clamp(Math.round(h * guiScale), 1, srcH), true);
    }

    /** The same place on screen with fewer pixels behind it, for animations that would fill the memory. */
    Fit within(long pixels) {
        long have = (long) px * py;
        if (have <= pixels) return this;
        double k = Math.sqrt(pixels / (double) have);
        return new Fit(w, h, Math.max(1, (int) (px * k)), Math.max(1, (int) (py * k)), true);
    }
}
