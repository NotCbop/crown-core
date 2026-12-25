package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import net.minecraft.client.gui.GuiGraphics;

/**
 * The team's hourglass. The caps are the ones of the pack's Sands of Time icon; each bulb holds exactly 120 grains,
 * one for every second a full glass lasts, so the picture is the number.
 */
final class SandsOfTimeGlass {

    static final int WIDTH = 36, HEIGHT = 70;
    static final int GRAINS = 120;

    /** Grains per row, from the cap to the neck. */
    private static final int[] ROWS = {14, 14, 14, 14, 14, 14, 12, 10, 8, 4, 2};
    private static final int COLS = 14, CELL = 2, CAP = 12, NECK = 2;
    private static final int GLASS_X = (WIDTH - COLS * CELL) / 2;

    /** When a cell runs empty (upper bulb) or fills up (lower bulb): lower ranks hold sand first. */
    private static final int[][] UPPER = ranks(-0.4f), LOWER = ranks(0.4f);

    private static final int SAND = 0xF3B342, SAND_LIGHT = 0xFFE651, SAND_DARK = 0xD08F2E;
    private static final int GLASS = 0x1590AC, GLASS_LIGHT = 0x57EFFF, RIM = 0x002133;

    private SandsOfTimeGlass() {}

    /**
     * Orders the cells of a bulb by height above its lowest point, tilted by {@code slope} so that the upper sand
     * sinks in the middle and the lower sand piles up there. Rows count from the cap in both bulbs.
     */
    private static int[][] ranks(float slope) {
        boolean lower = slope > 0;
        int[][] rank = new int[ROWS.length][COLS];
        float[][] key = new float[ROWS.length][COLS];
        for (int r = 0; r < ROWS.length; r++) {
            for (int c = 0; c < COLS; c++) {
                float middle = Math.abs(c - (COLS - 1) / 2f);
                key[r][c] = (lower ? r : ROWS.length - 1 - r) + middle * slope + c * 0.001f;
            }
        }
        for (int r = 0; r < ROWS.length; r++) {
            for (int c = 0; c < COLS; c++) {
                int before = 0;
                for (int r2 = 0; r2 < ROWS.length; r2++) {
                    for (int c2 = 0; c2 < COLS; c2++) {
                        if (inside(r2, c2) && (key[r2][c2] < key[r][c] || key[r2][c2] == key[r][c] && r2 < r)) before++;
                    }
                }
                rank[r][c] = inside(r, c) ? before : Integer.MAX_VALUE;
            }
        }
        return rank;
    }

    private static boolean inside(int row, int col) {
        int side = (COLS - ROWS[row]) / 2;
        return col >= side && col < COLS - side;
    }

    /**
     * @param sand   seconds left; everything above 120 is a full glass
     * @param danger 0..1, how red the sand has turned
     * @param falls  the sand is running
     */
    static void draw(GuiGraphics g, int x, int y, float sand, float danger, boolean falls, float alpha, long now) {
        int grains = Math.max(0, Math.min(GRAINS, Math.round(sand)));
        int gx = x + GLASS_X, top = y + CAP, neck = top + ROWS.length * CELL, low = neck + NECK;
        Draw.begin();
        glass(g, gx, top, neck, low, alpha);
        int body = Ink.mix(SAND, 0xF2603A, danger), light = Ink.mix(SAND_LIGHT, 0xFFA05A, danger), dark = Ink.mix(SAND_DARK, 0xB93A22, danger);
        for (int r = 0; r < ROWS.length; r++) {
            sandRow(g, gx, top + r * CELL, UPPER, r, r - 1, grains, body, light, dark, alpha);
            sandRow(g, gx, low + (ROWS.length - 1 - r) * CELL, LOWER, r, r + 1, GRAINS - grains, body, light, dark, alpha);
        }
        if (falls && grains > 0) stream(g, gx + COLS * CELL / 2 - 1, neck - CELL, low, GRAINS - grains, body, light, alpha, now);
        shine(g, gx, top, low, alpha);
        Draw.end(g);
        cap(g, x, y, 0, alpha);
        cap(g, x, y + HEIGHT - CAP, 12, alpha);
    }

    private static void glass(GuiGraphics g, int gx, int top, int neck, int low, float alpha) {
        int rim = Ink.a(alpha, RIM), fill = Ink.a(alpha, GLASS), deep = Ink.a(alpha, Ink.dark(GLASS, 0.25f));
        for (int r = 0; r < ROWS.length; r++) {
            int in = (COLS - ROWS[r]) / 2 * CELL, w = ROWS[r] * CELL;
            int up = top + r * CELL, down = low + (ROWS.length - 1 - r) * CELL;
            Draw.fill(g, gx + in - 2, up, gx + in + w + 2, up + CELL, rim);
            Draw.fill(g, gx + in - 2, down, gx + in + w + 2, down + CELL, rim);
            Draw.fill(g, gx + in, up, gx + in + w, up + CELL, fill);
            Draw.fill(g, gx + in, down, gx + in + w, down + CELL, deep);
        }
        int mid = gx + COLS * CELL / 2;
        Draw.fill(g, mid - 4, neck, mid + 4, low, rim);
        Draw.fill(g, mid - 1, neck, mid + 1, low, deep);
    }

    /** One row of grains as few rectangles: the sand itself, a lit surface, a dark grain here and there. */
    private static void sandRow(GuiGraphics g, int gx, int y, int[][] rank, int row, int above, int grains,
                                int body, int light, int dark, float alpha) {
        int from = -1;
        for (int c = 0; c <= COLS; c++) {
            boolean sand = c < COLS && rank[row][c] < grains;
            if (sand && from < 0) from = c;
            if (!sand && from >= 0) {
                Draw.fill(g, gx + from * CELL, y, gx + c * CELL, y + CELL, Ink.a(alpha, body));
                from = -1;
            }
            if (!sand) continue;
            boolean open = above < 0 || above >= ROWS.length || rank[above][c] >= grains;
            if (open) Draw.fill(g, gx + c * CELL, y, gx + (c + 1) * CELL, y + 1, Ink.a(alpha, light));
        }
        for (int c = 0; c < COLS; c++) {
            if ((row * 5 + c * 3) % 11 == 0 && rank[row][c] < grains) {
                Draw.fill(g, gx + c * CELL, y + 1, gx + c * CELL + 1, y + 2, Ink.a(alpha, dark));
            }
        }
    }

    /** The thread of sand from the neck down to the pile. */
    private static void stream(GuiGraphics g, int x, int from, int low, int pile, int body, int light, float alpha, long now) {
        int end = low + ROWS.length * CELL;
        for (int r = 0; r < ROWS.length; r++) {
            if (LOWER[r][COLS / 2] < pile) end = low + (ROWS.length - 1 - r) * CELL;
        }
        if (end <= from) return;
        Draw.fill(g, x, from, x + 2, end, Ink.a(alpha, body));
        if (Motion.reduced()) return;
        float step = (now % 180L) / 180f * 6f;
        for (float gy = from + step; gy < end - 1; gy += 6f) Draw.rect(g, x, gy, 2f, 2f, Ink.a(alpha, light));
    }

    private static void shine(GuiGraphics g, int gx, int top, int low, float alpha) {
        Draw.fill(g, gx + 2, top + 2, gx + 4, top + 9, Ink.a(alpha * 0.8f, Ink.WHITE));
        Draw.fill(g, gx + 2, top + 10, gx + 4, top + 12, Ink.a(alpha * 0.8f, Ink.WHITE));
        Draw.fill(g, gx + 24, top + 3, gx + 26, top + 10, Ink.a(alpha * 0.55f, GLASS_LIGHT));
        Draw.fill(g, gx + 2, low + 12, gx + 4, low + 18, Ink.a(alpha * 0.45f, Ink.WHITE));
    }

    /** A wooden cap: 4 rows of the icon, 3 GUI pixels to the texel. */
    private static void cap(GuiGraphics g, int x, int y, int v, float alpha) {
        Draw.image(g, Art.pack("_fonts/game_icons/game_sands_of_time"), x, y, WIDTH, CAP, 2, v, 12, 4, 16, 16, Ink.a(alpha, Ink.WHITE));
    }
}
