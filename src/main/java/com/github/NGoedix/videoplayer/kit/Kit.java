package com.github.NGoedix.videoplayer.kit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * The surfaces everything Crown is made of, taken from the event's team cards: enamel panels with cut corners and
 * light facets, gold plates with a maroon outline and two glints, white broken linework, slanted team strips.
 * Coordinates are whole GUI pixels; animate by moving {@code g.pose()}.
 */
public final class Kit {

    public static final int TL = 1, TR = 2, BR = 4, BL = 8;
    /** The usual cut: top right and bottom left. */
    public static final int DIAGONAL = TR | BL;
    public static final int BOTTOM = BL | BR;
    public static final int TOP = TL | TR;
    public static final int ALL = 15;
    public static final int NONE = 0;

    private Kit() {}

    // ---- the basic silhouette ----

    /** A box whose chosen corners are cut off in pixel steps of {@code c}, filled with a vertical gradient. */
    public static void cut(GuiGraphics g, int x, int y, int w, int h, int c, int corners, int topArgb, int bottomArgb) {
        if (w <= 0 || h <= 0) return;
        c = Math.max(0, Math.min(c, Math.min(w, h) / 2));
        if (c == 0 || corners == 0) {
            Draw.rect(g, x, y, w, h, topArgb, bottomArgb);
            return;
        }
        Draw.begin();
        boolean flat = topArgb == bottomArgb;
        for (int r = 0; r < c; r++) {
            int in = c - r;
            int l = (corners & TL) != 0 ? in : 0, rr = (corners & TR) != 0 ? in : 0;
            int col = flat ? topArgb : lerp(topArgb, bottomArgb, r / (float) h);
            Draw.fill(g, x + l, y + r, x + w - rr, y + r + 1, col);
            l = (corners & BL) != 0 ? in : 0;
            rr = (corners & BR) != 0 ? in : 0;
            col = flat ? topArgb : lerp(topArgb, bottomArgb, (h - 1 - r) / (float) h);
            Draw.fill(g, x + l, y + h - 1 - r, x + w - rr, y + h - r, col);
        }
        int mid = h - 2 * c;
        if (mid > 0) {
            Draw.rect(g, x, y + c, w, mid,
                    flat ? topArgb : lerp(topArgb, bottomArgb, c / (float) h),
                    flat ? topArgb : lerp(topArgb, bottomArgb, (h - c) / (float) h));
        }
        Draw.end(g);
    }

    // ---- enamel ----

    /** The standard enamel panel: 3 px diagonal cut, outline, facets, soft drop shadow. */
    public static void panel(GuiGraphics g, int x, int y, int w, int h, int rgb, float alpha) {
        panel(g, x, y, w, h, rgb, alpha, 3, DIAGONAL, true);
    }

    public static void panel(GuiGraphics g, int x, int y, int w, int h, int rgb, float alpha, int c, int corners, boolean facets) {
        if (alpha <= 0.01f || w < 4 || h < 4) return;
        Draw.begin();
        int shade = Ink.a(alpha * 0.26f, 0x050914);
        cut(g, x + 1, y + 2, w, h, c + 1, corners, shade, shade);
        int line = Ink.a(alpha, Ink.dark(rgb, 0.70f));
        cut(g, x, y, w, h, c + 1, corners, line, line);
        cut(g, x + 1, y + 1, w - 2, h - 2, c, corners, Ink.a(alpha, Ink.light(rgb, 0.06f)), Ink.a(alpha, Ink.dark(rgb, 0.12f)));
        if (facets) facets(g, x + 1, y + 1, w - 2, h - 2, rgb, alpha, c, corners);
        // inner bevel: a lit top edge and a shaded underside
        int tl = (corners & TL) != 0 ? c : 0, tr = (corners & TR) != 0 ? c : 0;
        int bl = (corners & BL) != 0 ? c : 0, br = (corners & BR) != 0 ? c : 0;
        Draw.fill(g, x + 1 + tl, y + 1, x + w - 1 - tr, y + 2, Ink.a(alpha * 0.85f, Ink.light(rgb, 0.34f)));
        Draw.fill(g, x + 1 + bl, y + h - 2, x + w - 1 - br, y + h - 1, Ink.a(alpha * 0.8f, Ink.dark(rgb, 0.34f)));
        Draw.end(g);
    }

    /** The cards' light: one broad lighter beam falling down-left and two darker bottom corners. */
    public static void facets(GuiGraphics g, float x, float y, float w, float h, int rgb, float alpha, int c, int corners) {
        Draw.begin();
        int beam = Ink.a(alpha * 0.16f, Ink.light(rgb, 0.65f));
        float lean = Math.min(h * 0.55f, w * 0.22f);
        float bx = x + w * 0.50f, bw = w * 0.26f;
        Draw.quad(g, beam, bx + lean, y, bx + bw + lean, y, bx + bw - lean * 0.2f, y + h, bx - lean * 0.2f, y + h);
        int low = Ink.a(alpha * 0.30f, Ink.dark(rgb, 0.45f));
        float tri = Math.min(h * 0.6f, 40f), run = Math.min(w * 0.16f, 60f);
        float cb = (corners & BR) != 0 ? c : 0;
        Draw.poly(g, low, x + w, y + h - tri, x + w, y + h - cb, x + w - cb, y + h, x + w - run, y + h);
        cb = (corners & BL) != 0 ? c : 0;
        Draw.poly(g, low, x, y + h - tri * 0.7f, x + run * 0.8f, y + h, x + cb, y + h, x, y + h - cb);
        Draw.end(g);
    }

    /** A sunken field inside a panel, for lists and inputs. */
    public static void well(GuiGraphics g, int x, int y, int w, int h, int rgb, float alpha) {
        Draw.begin();
        int deep = Ink.dark(rgb, 0.36f);
        cut(g, x, y, w, h, 2, DIAGONAL, Ink.a(alpha, Ink.dark(rgb, 0.52f)), Ink.a(alpha, deep));
        Draw.fill(g, x + 1, y + h - 1, x + w - 1, y + h, Ink.a(alpha * 0.5f, Ink.light(rgb, 0.18f)));
        Draw.end(g);
    }

    // ---- gold ----

    /** The hanging gold plate of the team cards: square on top, both bottom corners cut. */
    public static void plate(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        plate(g, x, y, w, h, alpha, BOTTOM, -1f);
    }

    /**
     * @param corners which corners are cut ({@link #BOTTOM} hangs from an edge, {@link #TOP} sits on one)
     * @param glint   0..1 while a light sweep crosses it once, -1 at rest
     */
    public static void plate(GuiGraphics g, int x, int y, int w, int h, float alpha, int corners, float glint) {
        if (alpha <= 0.01f || w < 6 || h < 5) return;
        Draw.begin();
        int c = Math.max(1, Math.min(4, h / 3));
        int line = Ink.a(alpha, Ink.GOLD_OUTLINE);
        cut(g, x, y, w, h, c + 1, corners, line, line);
        cut(g, x + 1, y + 1, w - 2, h - 2, c, corners, Ink.a(alpha, Ink.GOLD), Ink.a(alpha, Ink.GOLD_WARM));
        int ix = x + 1, iy = y + 1, iw = w - 2, ih = h - 2;
        int under = h >= 12 ? 2 : 1;
        // resting glints: a thin and a wide diagonal, leaning like the brand's
        float lean = ih - 1 - under;
        float from = ix + c + 1, room = iw - 2 * c - 2 - lean;
        int light = Ink.a(alpha, Ink.GOLD_LIGHT);
        if (room > 6f) {
            float thin = Math.max(2f, lean * 0.35f), wide = Math.max(4f, lean * 0.9f);
            band(g, from + room * 0.14f, iy + 1, thin, lean, light, from, ix + iw - c - 1);
            band(g, from + room * 0.30f, iy + 1, wide, lean, light, from, ix + iw - c - 1);
        }
        if (glint >= 0f && glint <= 1f) {
            float bx = from - lean * 2f + glint * (iw + lean * 3f);
            band(g, bx, iy + 1, lean * 1.3f, lean, Ink.a(alpha * 0.85f, Ink.WHITE), from, ix + iw - c - 1);
        }
        int tl = (corners & TL) != 0 ? c : 0, tr = (corners & TR) != 0 ? c : 0;
        int bl = (corners & BL) != 0 ? c : 0, br = (corners & BR) != 0 ? c : 0;
        Draw.fill(g, ix + tl, iy, ix + iw - tr, iy + 1, Ink.a(alpha, Ink.GOLD_EDGE));
        for (int i = 0; i < under; i++) {
            int in = Math.max(0, Math.max(bl, br) - i);
            Draw.fill(g, ix + (bl > 0 ? in : 0), iy + ih - 1 - i, ix + iw - (br > 0 ? in : 0), iy + ih - i, Ink.a(alpha, i == 0 ? Ink.GOLD_UNDER : 0xF0960C));
        }
        Draw.fill(g, ix, iy + 1 + tl, ix + 1, iy + ih - under - bl, Ink.a(alpha * 0.9f, 0xFFE98A));
        Draw.fill(g, ix + iw - 1, iy + 1 + tr, ix + iw, iy + ih - under - br, Ink.a(alpha * 0.9f, 0xF2A21A));
        Draw.end(g);
    }

    /** One leaning band of light, trimmed to stay inside {@code minX..maxX}. */
    private static void band(GuiGraphics g, float x, float y, float w, float h, int argb, float minX, float maxX) {
        float bl = clamp(x, minX, maxX), br = clamp(x + w, minX, maxX);
        float tl = clamp(x + h, minX, maxX), tr = clamp(x + w + h, minX, maxX);
        if (br - bl < 0.2f && tr - tl < 0.2f) return;
        Draw.quad(g, argb, tl, y, bl, y + h, br, y + h, tr, y);
    }

    /** Dark maroon lettering for gold plates. */
    public static void plateText(GuiGraphics g, Component text, float x, float y, float alpha, int align) {
        Type.draw(g, text, x, y, 1f, Ink.a(alpha, Ink.GOLD_OUTLINE), Ink.GOLD_LIGHT, align);
    }

    /** A plate sized to its title, hanging at {@code x,y}; returns its width. Height is 15. */
    public static int titlePlate(GuiGraphics g, String title, int x, int y, float alpha, float glint) {
        Component t = Type.title(title);
        int w = Type.width(t) + 18;
        plate(g, x, y, w, 15, alpha, BOTTOM, glint);
        plateText(g, t, x + 9, y + 3, alpha, Type.LEFT);
        return w;
    }

    // ---- strips, bars, trim ----

    /**
     * A row: solid colour with a slanted right end (pixel steps), lit top edge and dark underside. The team's row,
     * a list entry, a name tag.
     */
    public static void strip(GuiGraphics g, int x, int y, int w, int h, int rgb, float alpha, int slant) {
        if (alpha <= 0.01f || w <= 0 || h <= 0) return;
        Draw.begin();
        int top = Ink.a(alpha, Ink.light(rgb, 0.05f)), bottom = Ink.a(alpha, Ink.dark(rgb, 0.10f));
        for (int r = 0; r < h; r++) {
            int in = Math.round(slant * r / (float) Math.max(1, h - 1));
            int col = r == 0 ? Ink.a(alpha, Ink.light(rgb, 0.32f)) : r == h - 1 ? Ink.a(alpha, Ink.dark(rgb, 0.38f))
                    : lerp(top, bottom, r / (float) h);
            Draw.fill(g, x, y + r, x + w - in, y + r + 1, col);
        }
        Draw.end(g);
    }

    /** The strip's mirror image: slanted left end, for right-aligned pieces. */
    public static void stripLeft(GuiGraphics g, int x, int y, int w, int h, int rgb, float alpha, int slant) {
        if (alpha <= 0.01f || w <= 0 || h <= 0) return;
        Draw.begin();
        int top = Ink.a(alpha, Ink.light(rgb, 0.05f)), bottom = Ink.a(alpha, Ink.dark(rgb, 0.10f));
        for (int r = 0; r < h; r++) {
            int in = Math.round(slant * r / (float) Math.max(1, h - 1));
            int col = r == 0 ? Ink.a(alpha, Ink.light(rgb, 0.32f)) : r == h - 1 ? Ink.a(alpha, Ink.dark(rgb, 0.38f))
                    : lerp(top, bottom, r / (float) h);
            Draw.fill(g, x + in, y + r, x + w, y + r + 1, col);
        }
        Draw.end(g);
    }

    /** A filled gauge in a sunken groove. {@code value} 0..1; the fill keeps a lit lip at its leading edge. */
    public static void gauge(GuiGraphics g, int x, int y, int w, int h, float value, int rgb, int surface, float alpha) {
        Draw.begin();
        int groove = Ink.a(alpha, Ink.dark(surface, 0.58f));
        cut(g, x, y, w, h, 1, ALL, groove, groove);
        float fill = Ink.clamp01(value) * (w - 2);
        if (fill >= 0.5f) {
            Draw.rect(g, x + 1, y + 1, fill, h - 2, Ink.a(alpha, Ink.light(rgb, 0.22f)), Ink.a(alpha, Ink.dark(rgb, 0.12f)));
            Draw.rect(g, x + 1, y + 1, fill, 1, Ink.a(alpha * 0.7f, Ink.light(rgb, 0.6f)));
            Draw.rect(g, x + 1 + Math.max(0f, fill - 1f), y + 1, Math.min(1f, fill), h - 2, Ink.a(alpha, Ink.light(rgb, 0.7f)));
        }
        Draw.end(g);
    }

    /** Small gold diamonds, {@code filled} of {@code total} (rounds won, lives left); returns the width used. */
    public static int pips(GuiGraphics g, int x, int y, int total, int filled, float alpha, int surface) {
        total = Math.min(total, 100);
        Draw.begin();
        for (int i = 0; i < total; i++) {
            if (i < filled) {
                diamond(g, x + i * 8, y, 7, alpha);
            } else {
                rhombus(g, x + i * 8, y, 7, Ink.a(alpha, Ink.dark(surface, 0.55f)));
                rhombus(g, x + i * 8 + 1, y + 1, 5, Ink.a(alpha, Ink.dark(surface, 0.3f)));
            }
        }
        Draw.end(g);
        return Math.max(0, total * 8 - 1);
    }

    /** Pixel-stepped diamond of an odd size in one colour. */
    public static void rhombus(GuiGraphics g, int x, int y, int size, int argb) {
        Draw.begin();
        int half = size / 2;
        for (int r = 0; r < size; r++) {
            int in = Math.abs(half - r);
            Draw.fill(g, x + in, y + r, x + size - in, y + r + 1, argb);
        }
        Draw.end(g);
    }

    /** Gold diamond with a maroon edge, any odd size from 7. */
    public static void diamond(GuiGraphics g, int x, int y, int size, float alpha) {
        Draw.begin();
        rhombus(g, x, y, size, Ink.a(alpha, Ink.GOLD_OUTLINE));
        rhombus(g, x + 1, y + 1, size - 2, Ink.a(alpha, Ink.GOLD_UNDER));
        int half = size / 2;
        for (int r = 1; r <= half; r++) {
            int in = half - r + 1;
            Draw.fill(g, x + in, y + r, x + size - in, y + r + 1, Ink.a(alpha, r == half ? Ink.GOLD : Ink.GOLD_WARM));
            Draw.fill(g, x + in, y + r, x + half + 1, y + r + 1, Ink.a(alpha, Ink.GOLD_LIGHT));
        }
        Draw.end(g);
    }

    /** Gold corner triangle, 7 px. {@code corner} is one of {@link #TL} {@link #TR} {@link #BR} {@link #BL}. */
    public static void corner(GuiGraphics g, int x, int y, int corner, float alpha) {
        Draw.begin();
        int size = 7;
        for (int r = 0; r < size; r++) {
            boolean top = corner == TL || corner == TR;
            int len = top ? size - r : r + 1;
            boolean left = corner == TL || corner == BL;
            int x0 = left ? x : x + size - len;
            Draw.fill(g, x0, y + r, x0 + len, y + r + 1, Ink.a(alpha, Ink.GOLD_OUTLINE));
            boolean edge = top ? r == 0 : r == size - 1;
            if (!edge && len > 2) {
                int in0 = left ? x0 + 1 : x0 + 1, in1 = x0 + len - 1;
                Draw.fill(g, in0, y + r, in1, y + r + 1, Ink.a(alpha, top ? Ink.GOLD : Ink.GOLD_WARM));
            }
        }
        Draw.end(g);
    }

    /**
     * The team cards' white linework around an area: broken lines, a cut top-right corner, gold triangles and one
     * diamond. {@code p} 0..1 draws the lines on.
     */
    public static void frame(GuiGraphics g, int x, int y, int w, int h, float alpha, float p) {
        if (alpha <= 0.01f || w < 60 || h < 40) return;
        Draw.begin();
        int white = Ink.a(alpha, Ink.WHITE);
        float k = Motion.out(Ink.clamp01(p));
        int cutSize = 9;
        int r = x + w, b = y + h;
        // top: long dash, small dash, ... , long dash into the cut corner
        lineH(g, x + 14, y, Math.round((w * 0.32f) * k), white);
        slash(g, x + 14 + Math.round(w * 0.32f) + 3, y, white, k);
        int tr = Math.round(w * 0.30f * k);
        lineH(g, r - cutSize - tr, y, tr, white);
        slash(g, r - cutSize - Math.round(w * 0.30f) - 9, y, white, k);
        // the cut
        for (int i = 0; i < Math.round(cutSize * k); i++) Draw.fill(g, r - cutSize + i, y + i, r - cutSize + i + 2, y + i + 2, white);
        // sides
        int side = Math.round((h - 34) * k);
        Draw.fill(g, x, y + 14, x + 2, y + 14 + side, white);
        Draw.fill(g, r - 2, y + cutSize, r, y + cutSize + Math.round((h - 30) * k), white);
        Draw.fill(g, x, b - 16, x + 2, b - 11, white);
        Draw.fill(g, r - 2, b - 16, r, b - 11, white);
        // bottom
        int bot = Math.round(w * 0.24f * k);
        lineH(g, x + 11, b - 2, bot, white);
        slash(g, x + 11 + Math.round(w * 0.24f) + 3, b - 2, white, k);
        lineH(g, r - 11 - bot, b - 2, bot, white);
        slash(g, r - 11 - Math.round(w * 0.24f) - 9, b - 2, white, k);
        diamond(g, x - 4, y - 4, 11, alpha * k);
        corner(g, x, b - 7, BL, alpha * k);
        corner(g, r - 7, b - 7, BR, alpha * k);
        corner(g, r - 7, y, TR, alpha * k);
        Draw.end(g);
    }

    private static void lineH(GuiGraphics g, int x, int y, int w, int argb) {
        if (w > 0) Draw.fill(g, x, y, x + w, y + 2, argb);
    }

    private static void slash(GuiGraphics g, int x, int y, int argb, float k) {
        if (k < 0.6f) return;
        Draw.fill(g, x, y, x + 5, y + 1, argb);
        Draw.fill(g, x + 1, y + 1, x + 6, y + 2, argb);
    }

    /** ARGB blend. */
    public static int lerp(int from, int to, float t) {
        int a = Math.round((from >>> 24) + ((to >>> 24) - (from >>> 24)) * t);
        return (a << 24) | Ink.mix(from & 0xFFFFFF, to & 0xFFFFFF, t);
    }

    private static float clamp(float v, float min, float max) {
        return v < min ? min : Math.min(v, Math.max(min, max));
    }
}
