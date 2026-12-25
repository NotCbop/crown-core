package com.github.NGoedix.videoplayer.kit.widget;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Scrolling for a painted list: call {@link #begin} before drawing the rows (at y + 0 upwards, unscrolled) and
 * {@link #end} after. Forward the screen's wheel and drag events. The thumb is a gold diamond on a thin groove.
 */
public final class Scroll {

    private int x, y, w, h, content;
    private float target;
    private final Motion.Glide offset = new Motion.Glide(260f, 0f);
    private boolean dragging;

    /** Clips to the area and shifts what follows; returns the current offset (whole rows outside it can be skipped). */
    public float begin(GuiGraphics g, int x, int y, int w, int h, int contentHeight) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.content = contentHeight;
        target = Math.max(0f, Math.min(max(), target));
        float o = offset.to(Math.round(target)); // rests on whole pixels, or lettering goes uneven
        Draw.clip(g, x, y, w, h);
        g.pose().pushMatrix();
        g.pose().translate(0f, -o);
        return o;
    }

    public void end(GuiGraphics g, float alpha) {
        g.pose().popMatrix();
        Draw.unclip(g);
        if (max() <= 0) return;
        int gx = x + w + 4;
        Draw.rect(g, gx + 2, y + 2, 2, h - 4, Ink.a(alpha * 0.8f, Ink.dark(Ink.DEEP, 0.45f)));
        g.pose().pushMatrix();
        g.pose().translate(gx, y + target / max() * (h - 7));
        Kit.diamond(g, 0, 0, 7, alpha);
        g.pose().popMatrix();
    }

    private float max() {
        return Math.max(0, content - h);
    }

    /** Is the pointer over the list? (Rows outside the clip must not react.) */
    public boolean over(double mouseX, double mouseY) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    /** Pointer y in the list's own coordinates, as the list is drawn right now (also while it still glides). */
    public double inside(double mouseY) {
        return mouseY + offset.get();
    }

    public boolean wheel(double mouseX, double mouseY, double amount) {
        if (!over(mouseX, mouseY) && !(mouseX >= x + w && mouseX < x + w + 14)) return false;
        target = Math.max(0f, Math.min(max(), target - (float) amount * 28f));
        return max() > 0;
    }

    public boolean press(double mouseX, double mouseY) {
        dragging = max() > 0 && mouseX >= x + w + 1 && mouseX < x + w + 14 && mouseY >= y && mouseY < y + h;
        if (dragging) drag(mouseY);
        return dragging;
    }

    public boolean drag(double mouseY) {
        if (!dragging) return false;
        target = (float) Math.max(0, Math.min(max(), (mouseY - y - 3.5) / Math.max(1, h - 7) * max()));
        return true;
    }

    public void release() {
        dragging = false;
    }

    /** Brings a row into view, e.g. for keyboard selection. */
    public void show(int rowY, int rowH) {
        if (rowY < target) target = rowY;
        else if (rowY + rowH > target + h) target = rowY + rowH - h;
    }

    public void toTop() {
        target = 0f;
    }
}
