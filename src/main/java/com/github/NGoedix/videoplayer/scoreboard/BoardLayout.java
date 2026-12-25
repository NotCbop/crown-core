package com.github.NGoedix.videoplayer.scoreboard;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * Where the player put the scoreboard and how big they made it ({@link BoardEditScreen}, saved by
 * {@link BoardToggle}).
 * <p>
 * The place is kept as an anchor, not as pixels: {@code anchorX} 0 is against the left edge, 1 against the right one,
 * and in between the box sits that far along the room it has (the same for {@code anchorY}). The box changes size all
 * the time (another game, more lines), and this way it grows away from the edge it is nearest to, can never end up off
 * the screen, and stays put when the window is resized. The default (1, 0.5) is the right edge, centred.
 */
@Environment(EnvType.CLIENT)
public final class BoardLayout {

    public static final float MIN_SCALE = 0.5f;
    public static final float MAX_SCALE = 3f;
    /** Gap kept between the box and the edge of the screen. */
    public static final int MARGIN = 2;

    public static float scale = 1f;
    public static float anchorX = 1f;
    public static float anchorY = 0.5f;

    private BoardLayout() {}

    public static void reset() {
        scale = 1f;
        anchorX = 1f;
        anchorY = 0.5f;
    }

    public static void setScale(float value) {
        // whole percents: nothing finer can be told apart, and it keeps the saved file readable
        scale = Math.round(clamp(value, MIN_SCALE, MAX_SCALE) * 100f) / 100f;
    }

    /** Left edge of a box {@code w} wide (already scaled). */
    static float x(int guiW, float w) {
        return MARGIN + anchorX * (guiW - 2 * MARGIN - w);
    }

    /** Top edge of a box {@code h} high (already scaled); never off the top on a small window. */
    static float y(int guiH, float h) {
        return Math.max(MARGIN, MARGIN + anchorY * (guiH - 2 * MARGIN - h));
    }

    /** Sets the anchor that puts a box of this (scaled) size with its top left corner at {@code left}, {@code top}. */
    static void place(float left, float top, float w, float h, int guiW, int guiH) {
        float roomX = guiW - 2 * MARGIN - w;
        float roomY = guiH - 2 * MARGIN - h;
        if (roomX > 0.5f) anchorX = clamp((left - MARGIN) / roomX, 0f, 1f);
        if (roomY > 0.5f) anchorY = clamp((top - MARGIN) / roomY, 0f, 1f);
    }

    /** It was never moved, so it may make room by itself. */
    static boolean atHome() {
        return anchorX == 1f && anchorY == 0.5f;
    }

    /** The player has the box in the middle of the left side, where the team panel would go. */
    public static boolean middleLeft() {
        return anchorX < 0.34f && anchorY > 0.15f && anchorY < 0.85f;
    }

    /** The player has the box in the bottom right corner, where the games' own panels would go. */
    public static boolean bottomRight() {
        return anchorX > 0.66f && anchorY > 0.75f;
    }

    static float clamp(float v, float min, float max) {
        return v < min ? min : (v > max ? max : v);
    }
}
