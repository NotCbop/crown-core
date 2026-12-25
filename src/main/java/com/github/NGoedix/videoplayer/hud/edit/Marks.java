package com.github.NGoedix.videoplayer.hud.edit;

import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import net.minecraft.client.gui.GuiGraphics;

/** The linework around and between elements, borrowed from the team cards: broken lines, gold corners, diamonds. */
final class Marks {

    /** How far outside an element its marks sit. */
    private static final int OUT = 3;
    private static final int SHADE = 0x050914;

    private Marks() {}

    /** A guide across the whole screen that stays a moment after its element has left it. */
    static final class Guide {
        private final boolean vertical;
        private final Motion.Glide shown = new Motion.Glide(180f, 0f);
        private float line;

        Guide(boolean vertical) {
            this.vertical = vertical;
        }

        /** @param at where the element sticks right now, or null */
        void draw(GuiGraphics g, Float at) {
            if (at != null) line = at;
            float a = shown.to(at != null ? 1f : 0f);
            if (a < 0.03f) return;
            int across = vertical ? g.guiWidth() : g.guiHeight(), along = vertical ? g.guiHeight() : g.guiWidth();
            int c = Math.max(0, Math.min(across - 1, Math.round(line)));
            for (int i = 6; i < along - 6; i += 44) {
                dash(g, c, i, Math.min(28, along - 6 - i), a);
                if (i + 38 < along - 6) dash(g, c, i + 32, 6, a);
            }
            int half = 3, d = Math.max(0, Math.min(across - 7, c - half));
            Kit.diamond(g, vertical ? d : 0, vertical ? 0 : d, 7, a);
            Kit.diamond(g, vertical ? d : along - 7, vertical ? along - 7 : d, 7, a);
        }

        private void dash(GuiGraphics g, int c, int from, int length, float a) {
            int shade = Ink.a(0.45f * a, SHADE), white = Ink.a(a, Ink.WHITE);
            if (vertical) {
                g.fill(c + 1, from + 1, c + 2, from + length + 1, shade);
                g.fill(c, from, c + 1, from + length, white);
            } else {
                g.fill(from + 1, c + 1, from + length + 1, c + 2, shade);
                g.fill(from, c, from + length, c + 1, white);
            }
        }
    }

    /** Selected: gold corners to pull (when it has a size) joined by broken gold lines, orange where it is in the way. */
    static void selected(GuiGraphics g, Element e, float p, boolean warn, int hotCorner) {
        int x0 = Math.round(e.x) - OUT, y0 = Math.round(e.y) - OUT;
        int x1 = Math.round(e.x + e.w) + OUT, y1 = Math.round(e.y + e.h) + OUT;
        broken(g, x0, y0, x1, y1, Ink.a(p, warn ? Ink.WARN : Ink.GOLD), p, p);
        int[] corners = {Kit.TL, Kit.TR, Kit.BL, Kit.BR};
        for (int i = 0; i < 4 && e.sizable(); i++) {
            int push = i == hotCorner ? 1 : 0;
            int cx = (i & 1) == 0 ? x0 - 1 - push : x1 - 6 + push, cy = (i & 2) == 0 ? y0 - 1 - push : y1 - 6 + push;
            Kit.corner(g, cx, cy, corners[i], p);
        }
        if (!e.sizable()) {
            Kit.diamond(g, x0 - 3, (y0 + y1) / 2 - 3, 7, p);
            Kit.diamond(g, x1 - 4, (y0 + y1) / 2 - 3, 7, p);
        }
    }

    /** Under the mouse, or in the way without being selected: just the corners, quietly. */
    static void hinted(GuiGraphics g, Element e, float p, int rgb) {
        int x0 = Math.round(e.x) - OUT, y0 = Math.round(e.y) - OUT;
        int x1 = Math.round(e.x + e.w) + OUT, y1 = Math.round(e.y + e.h) + OUT;
        int c = Ink.a(p, rgb), shade = Ink.a(0.5f * p, SHADE);
        int l = Math.min(7, Math.round(e.w / 3f)), t = Math.min(5, Math.round(e.h / 3f));
        for (int i = 0; i < 4; i++) {
            boolean left = (i & 1) == 0, top = (i & 2) == 0;
            int hx = left ? x0 : x1 - l, hy = top ? y0 : y1 - 1;
            int vx = left ? x0 : x1 - 1, vy = top ? y0 : y1 - t;
            g.fill(hx + 1, hy + 1, hx + l + 1, hy + 2, shade);
            g.fill(vx + 1, vy + 1, vx + 2, vy + t + 1, shade);
            g.fill(hx, hy, hx + l, hy + 1, c);
            g.fill(vx, vy, vx + 1, vy + t, c);
        }
    }

    static void warning(GuiGraphics g, Element e, float p) {
        Icon.draw(g, "warning_orange", Math.round(e.x + e.w) - 6, Math.round(e.y) - 8, p);
    }

    /** Switched off: a closed eye on the ghost of the piece. */
    static void hidden(GuiGraphics g, Element e, float p) {
        if (!e.fades()) g.fill(Math.round(e.x), Math.round(e.y), Math.round(e.x + e.w), Math.round(e.y + e.h), Ink.a(0.66f * p, Ink.NIGHT));
        Icon.large(g, "eye_off", Math.round(e.x + e.w / 2f) - 8, Math.round(e.y + e.h / 2f) - 8, p);
    }

    /** Each side as one long and one short dash, never meeting at the corners. */
    private static void broken(GuiGraphics g, int x0, int y0, int x1, int y1, int argb, float alpha, float grow) {
        int w = x1 - x0, h = y1 - y0, shade = Ink.a(0.5f * alpha, SHADE);
        int longW = Math.round((w - 24) * 0.62f * grow), longH = Math.round((h - 24) * 0.62f * grow);
        if (longW > 3) {
            sideH(g, x0 + 10, y0, longW, argb, shade);
            sideH(g, x0 + 10 + longW + 4, y0, 5, argb, shade);
            sideH(g, x1 - 10 - longW, y1 - 1, longW, argb, shade);
            sideH(g, x1 - 10 - longW - 9, y1 - 1, 5, argb, shade);
        }
        if (longH > 3) {
            sideV(g, x1 - 1, y0 + 10, longH, argb, shade);
            sideV(g, x0, y1 - 10 - longH, longH, argb, shade);
        }
    }

    private static void sideH(GuiGraphics g, int x, int y, int w, int argb, int shade) {
        g.fill(x + 1, y + 1, x + w + 1, y + 2, shade);
        g.fill(x, y, x + w, y + 1, argb);
    }

    private static void sideV(GuiGraphics g, int x, int y, int h, int argb, int shade) {
        g.fill(x + 1, y + 1, x + 2, y + h + 1, shade);
        g.fill(x, y, x + 1, y + h, argb);
    }
}
