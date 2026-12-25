package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/**
 * The Dodgebolt floor as seen from the stands: the arena's own markings, one block is 4 x 2 px, seven sizes. It keeps
 * its own idea of the current size so that a step the server announces first blinks and then drops away, like the
 * blocks do ({@code shrinkArena} in games/dodgebolt/main.sk: five blinks of 12 ticks each).
 */
final class DodgeboltCourt {

    /** One block on the picture. */
    static final int CELL_W = 4, CELL_H = 2;
    /** The front edge of the floor. */
    static final int THICK = 3;

    /** Half extents in blocks per size, measured in the arena's thirteen floor templates. */
    private static final int[] HALF_X = {16, 14, 12, 11, 10, 9, 8};
    private static final int[] HALF_Z = {14, 12, 10, 9, 8, 7, 6};
    static final int LAST_LEVEL = HALF_X.length - 1;

    /** Far left quarter of the floor, far row first, up to the block before the centre line: o team, x dark. */
    private static final String[] PLAN = {
            "ooooooooooooooo.",
            "o.............o.",
            "o.............o.",
            "o.....ooo.....o.",
            "o....o...o....o.",
            "o....o.o.o....o.",
            "o....o...o....o.",
            "oooo..ooo.....o.",
            "o..o..........o.",
            "o..ooo.......o..",
            "o.o...o......o..",
            "o.o.o.o......o..",
            "o.o...oo.xxx.o..",
            "o..ooo.ox...xo..",
            "ooo....ox.x.xo.."
    };

    private static final long BLINK_MS = 3000, DROP_MS = 520;
    private static final int ICE = 0xEEF3F8, MARK = 0x2B3147, PIT = 0x2E0A18, LAVA = 0xA5320F;

    /** One run of marking in blocks, counted from the centre line outwards ({@code x}) and from the far edge ({@code z}). */
    private record Mark(int x, int z, int w, int h, boolean team) {}

    private static final List<List<Mark>> MARKS = new ArrayList<>();

    static {
        for (int level = 0; level <= LAST_LEVEL; level++) MARKS.add(marks(level));
    }

    private int level = -1;
    private int from;
    private long blinkAt, changedAt;
    private boolean blinking;

    /** Called every frame with the size the server is at (0 = whole). */
    void follow(int target, long now) {
        target = Math.max(0, Math.min(LAST_LEVEL, target));
        if (level < 0) {
            level = from = target;
            return;
        }
        if (target < level) {
            from = level;
            level = target;
            changedAt = now;
            blinking = false;
        } else if (target > level && !blinking) {
            blinking = true;
            blinkAt = now;
        }
        if (blinking && now - blinkAt >= BLINK_MS) {
            blinking = false;
            from = level++;
            changedAt = now;
        }
    }

    void forget() {
        level = -1;
        blinking = false;
    }

    boolean shrinking() {
        return blinking;
    }

    /** Where nobody can stand any more; used to keep faces without a known position on the ice. */
    float keepX(float x) {
        float room = HALF_X[Math.max(0, level)] - 1.5f;
        return Math.max(-room, Math.min(room, x));
    }

    float keepZ(float z) {
        float room = HALF_Z[Math.max(0, level)] - 1f;
        return Math.max(-room, Math.min(room, z));
    }

    /** Width in px of the floor right now, for whatever covers it. */
    int halfWidth() {
        return halfW(Math.max(0, level));
    }

    int halfHeight() {
        return halfH(Math.max(0, level));
    }

    /**
     * @param cx,cy the middle of the court
     * @param left  colour of the team on the left, {@code right} of the other
     */
    void draw(GuiGraphics g, int cx, int cy, int left, int right, float alpha, long now) {
        int at = Math.max(0, level);
        float p = Motion.progress(now, changedAt, 0, DROP_MS);
        boolean falling = p < 1f && from < at, rising = p < 1f && from > at;
        if (falling) {
            float drop = Motion.reduced() ? 0f : Motion.in(p) * 7f;
            g.pose().pushMatrix();
            g.pose().translate(0f, drop);
            floor(g, cx, cy, from, left, right, alpha * (1f - p));
            g.pose().popMatrix();
        }
        if (rising) {
            floor(g, cx, cy, from, left, right, alpha);
            floor(g, cx, cy, at, left, right, alpha * Motion.out(p));
        } else {
            floor(g, cx, cy, at, left, right, alpha);
        }
        if (blinking && at < LAST_LEVEL) blink(g, cx, cy, at, alpha, now);
    }

    /** The rim that is about to go, glowing five times. */
    private void blink(GuiGraphics g, int cx, int cy, int at, float alpha, long now) {
        float wave = Motion.reduced() ? 0.6f : 0.5f - 0.5f * (float) Math.cos((now - blinkAt) / (double) BLINK_MS * Math.PI * 10.0);
        int argb = Ink.a(alpha * (0.15f + 0.65f * wave), 0xFF7A1F);
        int w = halfW(at), h = halfH(at), iw = halfW(at + 1), ih = halfH(at + 1);
        g.fill(cx - w, cy - h, cx + w, cy - ih, argb);
        g.fill(cx - w, cy + ih, cx + w, cy + h, argb);
        g.fill(cx - w, cy - ih, cx - iw, cy + ih, argb);
        g.fill(cx + iw, cy - ih, cx + w, cy + ih, argb);
    }

    private static int halfW(int level) {
        return HALF_X[level] * CELL_W + CELL_W / 2;
    }

    private static int halfH(int level) {
        return HALF_Z[level] * CELL_H + CELL_H / 2;
    }

    private static void floor(GuiGraphics g, int cx, int cy, int level, int left, int right, float alpha) {
        if (alpha <= 0.01f) return;
        int w = halfW(level), h = halfH(level);
        Draw.begin();
        Draw.fill(g, cx - w, cy + h, cx, cy + h + THICK, Ink.a(alpha, Ink.dark(left, 0.42f)));
        Draw.fill(g, cx, cy + h, cx + w, cy + h + THICK, Ink.a(alpha, Ink.dark(right, 0.42f)));
        Draw.fill(g, cx - w, cy + h + THICK - 1, cx + w, cy + h + THICK, Ink.a(alpha * 0.35f, 0x14050B));
        Draw.fill(g, cx - w, cy - h, cx, cy + h, Ink.a(alpha, Ink.mix(ICE, left, 0.20f)));
        Draw.fill(g, cx, cy - h, cx + w, cy + h, Ink.a(alpha, Ink.mix(ICE, right, 0.20f)));
        int l = Ink.a(alpha, Ink.mix(left, ICE, 0.08f)), r = Ink.a(alpha, Ink.mix(right, ICE, 0.08f)), dark = Ink.a(alpha, MARK);
        for (Mark m : MARKS.get(level)) {
            int near = CELL_W / 2 + m.x * CELL_W, far = near + m.w * CELL_W;
            int top = cy - h + m.z * CELL_H, bottom = top + m.h * CELL_H;
            Draw.fill(g, cx - far, top, cx - near, bottom, m.team ? l : dark);
            Draw.fill(g, cx + near, top, cx + far, bottom, m.team ? r : dark);
        }
        Draw.fill(g, cx - CELL_W / 2, cy - h, cx + CELL_W / 2, cy + h, dark);
        Draw.fill(g, cx - w, cy - h, cx + w, cy - h + 1, Ink.a(alpha * 0.55f, Ink.WHITE));
        Draw.end(g);
    }

    /** The lava pit under the floor. */
    static void pit(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        Kit.cut(g, x, y, w, h, 3, Kit.DIAGONAL, Ink.a(alpha, PIT), Ink.a(alpha, LAVA));
    }

    /** Joins the plan's cells into as few rectangles as it takes: first along x, then downwards. */
    private static List<Mark> marks(int level) {
        int hx = HALF_X[level], hz = HALF_Z[level], rows = hz * 2 + 1;
        char[][] cells = new char[rows][hx];
        for (int r = 0; r < rows; r++) {
            int z = Math.abs(r - hz);
            for (int x = 0; x < hx; x++) cells[r][x] = PLAN[PLAN.length - 1 - z].charAt(15 - x);
        }
        List<Mark> out = new ArrayList<>();
        for (int r = 0; r < rows; r++) {
            for (int x = 0; x < hx; x++) {
                char c = cells[r][x];
                if (c == '.') continue;
                int down = 1;
                while (r + down < rows && cells[r + down][x] == c) down++;
                int along = 1;
                while (x + along < hx && cells[r][x + along] == c) along++;
                int w = along >= down ? along : 1, h = along >= down ? 1 : down;
                for (int i = 0; i < h; i++) for (int k = 0; k < w; k++) cells[r + i][x + k] = '.';
                out.add(new Mark(x, r, w, h, c == 'o'));
            }
        }
        return List.copyOf(out);
    }
}
