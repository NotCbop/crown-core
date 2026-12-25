package com.github.NGoedix.videoplayer.events;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * What can be clicked or pointed at in a painted page. Painters report their parts while they draw them, so what reacts is
 * always what is on screen, also in the middle of a glide.
 */
final class Hits {

    /** One line of a card: a name and what belongs at its end. */
    record Line(String left, String right) {}

    /** The little card beside the pointer. */
    record Tip(String title, int rgb, List<Line> lines) {}

    private record Area(float x, float y, float w, float h, Runnable click) {}

    private final List<Area> areas = new ArrayList<>();
    private double mouseX, mouseY;
    private Supplier<Tip> tip;
    private boolean pointing;

    void begin(double x, double y) {
        areas.clear();
        mouseX = x;
        mouseY = y;
        tip = null;
        pointing = false;
    }

    /**
     * @param click null for something that only explains itself
     * @param about null, or makes the card shown while the pointer is here
     * @return is the pointer here?
     */
    boolean add(float x, float y, float w, float h, Runnable click, Supplier<Tip> about) {
        boolean over = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
        if (click != null) areas.add(new Area(x, y, w, h, click));
        if (over) {
            tip = about;
            pointing = click != null;
        }
        return over;
    }

    /** The same for a part of a scrolled list: what sticks out of {@code window} does not react. */
    boolean within(Box window, float x, float y, float w, float h, Runnable click, Supplier<Tip> about) {
        float top = Math.max(y, window.y()), bottom = Math.min(y + h, window.bottom());
        return bottom > top && add(x, top, w, bottom - top, click, about);
    }

    boolean click(double x, double y) {
        for (int i = areas.size() - 1; i >= 0; i--) {
            Area a = areas.get(i);
            if (x < a.x || x >= a.x + a.w || y < a.y || y >= a.y + a.h) continue;
            a.click.run();
            return true;
        }
        return false;
    }

    /** A number on its way to a new value; the last coin does not crawl. */
    static int counted(Motion.Glide shown, int target) {
        float v = shown.to(target);
        return Math.abs(v - target) < 2f ? target : Math.round(v);
    }

    void paintTip(GuiGraphics g, int width, int height) {
        if (pointing) g.requestCursor(CursorTypes.POINTING_HAND);
        Tip t = tip == null ? null : tip.get();
        if (t == null) return;
        Component title = Type.title(t.title());
        int w = Type.width(title);
        for (Line l : t.lines()) w = Math.max(w, lineWidth(l));
        w += 16;
        int h = t.lines().isEmpty() ? 17 : 21 + t.lines().size() * 11;
        int x = (int) Math.min(mouseX + 10, width - w - 4);
        int y = (int) (mouseY + 14 + h > height ? mouseY - h - 6 : mouseY + 14);
        g.nextStratum();
        Kit.panel(g, Math.max(4, x), Math.max(4, y), w, h, Ink.NIGHT, 1f, 3, Kit.DIAGONAL, false);
        x = Math.max(4, x) + 8;
        y = Math.max(4, y) + 5;
        Type.on(g, title, x, y, Ink.solid(Ink.light(t.rgb(), 0.25f)), Ink.NIGHT, Type.LEFT);
        y += 13;
        for (Line l : t.lines()) {
            Type.on(g, Type.body(l.left()), x, y, Ink.solid(Ink.quietOn(Ink.NIGHT)), Ink.NIGHT, Type.LEFT);
            Type.on(g, Type.title(l.right()), x + w - 16, y, Ink.solid(Ink.CREAM), Ink.NIGHT, Type.RIGHT);
            y += 11;
        }
    }

    private static int lineWidth(Line l) {
        int right = Type.width(Type.title(l.right()));
        return Type.width(Type.body(l.left())) + (right > 0 ? right + 14 : 0);
    }
}
