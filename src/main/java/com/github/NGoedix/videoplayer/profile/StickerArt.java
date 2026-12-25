package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import net.minecraft.client.gui.GuiGraphics;

/** Draws stickers: the printed outline that waits for one, and the sticker stuck a little beside it. */
final class StickerArt {

    static final int STICK_MS = 340;

    private StickerArt() {}

    /** The empty place: a dent in the page with a pale, see-through print of what belongs there. */
    static void outline(GuiGraphics g, Sticker s, float x, float y, float w, float h, int page, float lit) {
        draw(g, s, x, y - 1f, w, h, Ink.a(0.55f, Ink.dark(page, 0.55f)));
        draw(g, s, x, y, w, h, Ink.a(0.50f + 0.25f * lit, Ink.light(page, 0.78f)));
    }

    /**
     * @param p    0..1 of being pressed on: it comes down from above the page and settles, 1 = stuck
     * @param lift 0..1 while pointed at: the corner of the page's light goes further under it
     */
    static void stuck(GuiGraphics g, Sticker s, float x, float y, float w, float h, float p, float lift) {
        if (p <= 0f) return;
        float down = Motion.reduced() ? 1f : Motion.out(p), high = 1f - down;
        float alpha = Math.min(1f, p * 4f);
        float cx = x + w / 2f + leanX(s), cy = y + h / 2f + leanY(s);
        float scale = 1f + high * 0.7f;
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().scale(scale, scale);
        float under = 1f + lift + high * 7f;
        draw(g, s, -w / 2f + under * 0.5f, -h / 2f + under, w, h, Ink.a(alpha * (0.34f - 0.2f * high), 0x050914));
        draw(g, s, -w / 2f, -h / 2f - lift, w, h, Ink.a(alpha, Ink.WHITE));
        g.pose().popMatrix();
    }

    private static void draw(GuiGraphics g, Sticker s, float x, float y, float w, float h, int argb) {
        Art.crisp(g, Art.pack(s.path()), x, y, s.w(), s.h(), w, h, argb);
    }

    /** Nobody sticks one exactly on its outline; the same sticker is always off by the same whole pixels. */
    private static int leanX(Sticker s) {
        return Math.floorMod(s.id().hashCode() * 31, 5) - 2;
    }

    private static int leanY(Sticker s) {
        return Math.floorMod(s.id().hashCode() / 7, 4) - 2;
    }
}
