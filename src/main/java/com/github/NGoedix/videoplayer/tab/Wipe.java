package com.github.NGoedix.videoplayer.tab;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Motion;
import net.minecraft.client.gui.GuiGraphics;

/**
 * How far the list has opened. Every line uncovers from left to right a moment after the one above it, which makes the
 * edge of the whole wipe a diagonal; it leaves the same way backwards, from wherever it had got to.
 *
 * @param closedAt when the key was released, -1 while it is held
 */
record Wipe(long now, long openedAt, long closedAt) {

    private static final long STEP_MS = 13, LINE_MS = 280;

    /** 0..1 for the line with this index, counted from the top. */
    float line(int index) {
        long seen = closedAt < 0 ? now : Math.min(now, closedAt);
        float in = Motion.out(Motion.progress(seen, openedAt, index * STEP_MS, LINE_MS));
        return closedAt < 0 ? in : in * (1f - Motion.in(Motion.progress(now, closedAt, 0, TabBoard.EXIT_MS)));
    }

    /** Linear 0..1 of something that starts a while after the list does. */
    float after(long delay, long duration) {
        return Motion.progress(now, openedAt, delay, duration);
    }

    /** Alpha of a line: only reduced motion fades, otherwise the edge does the work. */
    float alpha(float p) {
        return Motion.reduced() ? p : 1f;
    }

    /** Clips to the uncovered part of a box; pair with {@link Draw#unclip}. */
    void clip(GuiGraphics g, int x, int y, int w, int h, float p) {
        Draw.clip(g, x, y, Motion.reduced() ? w : Math.round(w * p), h);
    }
}
