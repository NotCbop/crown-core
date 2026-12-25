package com.github.NGoedix.videoplayer.loading;

import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix3x2f;

/**
 * A game's checker pattern on a leaning band. {@link Games.Game#drawChecker} fills upright boxes and clips them; a band
 * that climbs across the screen needs the pattern itself to lean, so it is drawn through a sheared pose instead.
 */
final class Checker {

    /** The pack's strip is 8 animation frames of 32x32 below each other; only the first is used, so it repeats cleanly. */
    private static final int FRAME = 32, SHEET_H = 256;
    private static final int CELL = 8;

    private Checker() {}

    /**
     * @param climb how far the band drops per pixel to the right (negative climbs)
     * @param lean  how far a row moves to the right per pixel further down
     * @param size  screen size of one texel
     */
    static void band(GuiGraphics g, Games.Game game, int rgb, float x, float y, int w, int h, float climb, float lean,
                     int size, float scroll, int argb) {
        if (w <= 0 || h <= 0 || (argb >>> 24) == 0) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().mul(new Matrix3x2f(1f, climb, lean, 1f, 0f, 0f));
        g.pose().scale(size, size);
        int cols = Math.ceilDiv(w, size), rows = Math.ceilDiv(h, size);
        if (game != null && !game.strip().isEmpty()) {
            for (int top = 0; top < rows; top += FRAME) {
                int part = Math.min(FRAME, rows - top);
                g.blit(RenderPipelines.GUI_TEXTURED, Art.pack("games/" + game.strip() + "_anim"), 0, top, scroll, 0f,
                        cols, part, cols, part, FRAME, SHEET_H, argb);
            }
        } else {
            squares(g, rgb, cols, rows, scroll, argb);
        }
        g.pose().popMatrix();
    }

    /** The same pattern in the game's colour, for the finale and unknown games, which have no strip in the pack. */
    private static void squares(GuiGraphics g, int rgb, int cols, int rows, float scroll, int tint) {
        float alpha = (tint >>> 24) / 255f, light = (tint & 255) / 255f;
        Draw.rect(g, 0, 0, cols, rows, Ink.a(alpha, Ink.mix(0, rgb, light)));
        int dark = Ink.a(alpha, Ink.mix(0, Ink.dark(rgb, 0.22f), light));
        float shift = scroll % (2 * CELL);
        for (int row = 0; row * CELL < rows; row++) {
            for (float cx = (row % 2) * CELL - shift; cx < cols; cx += 2 * CELL) {
                float from = Math.max(0f, cx), to = Math.min(cols, cx + CELL);
                if (to > from) Draw.rect(g, from, row * CELL, to - from, Math.min(CELL, rows - row * CELL), dark);
            }
        }
    }
}
