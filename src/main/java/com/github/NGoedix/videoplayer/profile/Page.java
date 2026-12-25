package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.client.gui.GuiGraphics;

/** One page of the album, painted from its own top left corner. */
abstract class Page {

    static final int W = 204, H = 204;

    protected final Album album;

    protected Page(Album album) {
        this.album = album;
    }

    abstract String title();

    /** Colour of the paper. */
    abstract int paper();

    /**
     * Everything on the page. Only called with a known career.
     *
     * @param mx mouse on this page, far away while it is elsewhere or the page is turning
     */
    abstract void paint(GuiGraphics g, float mx, float my, long now);

    /** The card for whatever is under the mouse, null for nothing. */
    Tip tip(float mx, float my) {
        return null;
    }

    /** The page lies open and still for the first time. */
    void arrived(long now) {}

    /** Something new waits here; the divider shows it. */
    boolean news() {
        return false;
    }

    /** Paper with the team cards' light and corners; {@code left} pages have their fold on the right. */
    final void surface(GuiGraphics g, boolean left) {
        int rgb = paper();
        int corners = left ? Kit.TL | Kit.BL : Kit.TR | Kit.BR;
        Kit.cut(g, 0, 0, W, H, 4, corners, Ink.solid(Ink.light(rgb, 0.05f)), Ink.solid(Ink.dark(rgb, 0.10f)));
        Kit.facets(g, 0, 0, W, H, rgb, 1f, 4, corners);
        int fold = Ink.a(0.30f, Ink.dark(rgb, 0.75f)), none = Ink.a(0f, Ink.dark(rgb, 0.75f));
        if (left) Draw.rectH(g, W - 14, 0, 14, H, none, fold);
        else Draw.rectH(g, 0, 0, 14, H, fold, none);
    }

    final void heading(GuiGraphics g, String right) {
        Kit.titlePlate(g, title(), 12, -3, 1f, -1f);
        if (!right.isEmpty()) Type.on(g, Type.body(right), W - 14, 7, Ink.solid(Ink.quietOn(paper())), paper(), Type.RIGHT);
    }

    static boolean in(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }
}
