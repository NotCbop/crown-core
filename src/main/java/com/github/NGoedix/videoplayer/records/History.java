package com.github.NGoedix.videoplayer.records;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * The last results of one measure as dots on a line, the newest on the right. Up is always better, also for times and
 * places. The best one is a gold diamond, and the level it set runs on as the bar to beat.
 */
final class History {

    private final Track track;
    private final List<Mark> runs;
    private final int rgb;
    private final long low;
    private final long high;
    private final int best;
    private int x, y, w, h;

    History(Track track, int gameRgb) {
        this.track = track;
        // A game may file its result while this is open; the scale below only fits what it was made for.
        this.runs = List.copyOf(track.runs());
        this.rgb = Ink.light(gameRgb, 0.25f);
        long lo = track.best().value(), hi = lo;
        int at = -1;
        for (int i = 0; i < runs.size(); i++) {
            long v = runs.get(i).value();
            lo = Math.min(lo, v);
            hi = Math.max(hi, v);
            if (v == track.best().value()) at = i;
        }
        low = lo;
        high = hi;
        best = at;
    }

    void place(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
    }

    /** The first few results already reach well into the field, later ones move closer together. */
    private float dotX(int i) {
        float step = runs.size() < 2 ? 0f : (w - 24f) / Math.max(3, runs.size() - 1);
        return Math.round(x + w - 12 - (runs.size() - 1 - i) * step);
    }

    private float dotY(long value) {
        float t = high == low ? 0.75f : (value - low) / (float) (high - low);
        if (high != low && (track.kind == Kind.FASTEST || track.kind == Kind.PLACE)) t = 1f - t;
        return Math.round(y + h - 20 - t * (h - (labelled() ? 48 : 34)));
    }

    /** @param p 0..1 while the line is being drawn in */
    void draw(GuiGraphics g, float p, float alpha) {
        Kit.well(g, x, y, w, h, Ink.NIGHT, alpha);
        int floor = y + h - 14;
        g.fill(x + 6, floor, x + w - 6, floor + 1, Ink.a(alpha * 0.5f, Ink.light(Ink.NIGHT, 0.3f)));
        bar(g, p * alpha);
        float shown = p * (runs.size() - 1);
        for (int i = 0; i < runs.size() - 1 && i < shown; i++) segment(g, i, Math.min(1f, shown - i), floor, alpha);
        for (int i = 0; i < runs.size(); i++) if (i != best && i <= shown + 0.01f) dot(g, i, alpha);
        if (best >= 0 && best <= shown + 0.01f) {
            Kit.diamond(g, (int) dotX(best) - 5, (int) dotY(runs.get(best).value()) - 5, 11, alpha);
        }
        if (labelled()) for (int i = 0; i < runs.size(); i++) if (i <= shown + 0.01f) label(g, i, alpha);
        dates(g, floor + 4, alpha);
    }

    private boolean labelled() {
        return h >= 90;
    }

    /** The value at a dot, on the side the line leaves free. When dots stand close only the best and the last have one. */
    private void label(GuiGraphics g, int i, float alpha) {
        long v = runs.get(i).value();
        Component text = Type.title(track.kind.words(v));
        boolean last = i == runs.size() - 1, key = i == best || last;
        if (!key && (runs.size() > 1 && dotX(1) - dotX(0) < Type.width(text) + 9 || i > 0 && runs.get(i - 1).value() == v)) return;
        if (last && i != best && best == i - 1 && dotX(i) - dotX(best) < Type.width(text) + 9) return;
        float dx = dotX(i), dy = dotY(v);
        float before = i == 0 ? dy : dotY(runs.get(i - 1).value()), after = last ? dy : dotY(runs.get(i + 1).value());
        boolean valley = i != best && before < dy && after < dy;
        int align = valley || i == best || before == after ? Type.CENTER : after < dy ? Type.RIGHT : before < dy ? Type.LEFT : Type.CENTER;
        float half = Type.width(text) / 2f, tx = align == Type.RIGHT ? dx + 1 : align == Type.LEFT ? dx - 1 : dx;
        if (align == Type.CENTER) tx = Math.max(x + 4 + half, Math.min(tx, x + w - 4 - half));
        else if (align == Type.LEFT && tx + 2 * half > x + w - 4) {
            tx = x + w - 4;
            align = Type.RIGHT;
        }
        // The last value would sit on the dashed level of the best one.
        boolean onBar = i > best && Math.abs(dy - 9 - dotY(track.best().value())) < 8 && dy + 16 < y + h - 14;
        Type.on(g, text, tx, valley || onBar ? dy + 6 : dy - (i == best ? 17 : 13), Ink.a(alpha, i == best ? Ink.GOLD : Ink.CREAM), Ink.INK, align);
    }

    /** The level of the best, dashed from there to the right edge. */
    private void bar(GuiGraphics g, float alpha) {
        int by = (int) dotY(track.best().value());
        for (int bx = best < 0 ? x + 6 : (int) dotX(best) + 8; bx < x + w - 6; bx += 7) {
            g.fill(bx, by, Math.min(bx + 4, x + w - 6), by + 1, Ink.a(alpha * 0.8f, Ink.GOLD_WARM));
        }
    }

    private void segment(GuiGraphics g, int i, float part, int floor, float alpha) {
        float x0 = dotX(i), y0 = dotY(runs.get(i).value()), x1 = dotX(i + 1), y1 = dotY(runs.get(i + 1).value());
        x1 = Motion.lerp(x0, x1, part);
        y1 = Motion.lerp(y0, y1, part);
        int top = Ink.a(alpha * 0.34f, rgb), bottom = Ink.a(alpha * 0.06f, rgb);
        Draw.quad(g, x0, y0, top, x0, floor, bottom, x1, floor, bottom, x1, y1, top);
        Draw.line(g, x0, y0, x1, y1, 2f, Ink.a(alpha, rgb));
    }

    private void dot(GuiGraphics g, int i, float alpha) {
        int dx = (int) dotX(i), dy = (int) dotY(runs.get(i).value());
        Kit.rhombus(g, dx - 3, dy - 3, 7, Ink.a(alpha, Ink.INK));
        Kit.rhombus(g, dx - 2, dy - 2, 5, Ink.a(alpha, Ink.CREAM));
    }

    private void dates(GuiGraphics g, int ty, float alpha) {
        int quiet = Ink.a(alpha, Ink.quietOn(Ink.NIGHT));
        if (runs.isEmpty()) return;
        Component last = Type.body(Wording.when(runs.getLast().at()));
        int lastX = x + w - 6 - Type.width(last);
        Type.on(g, last, lastX, ty, quiet, Ink.INK, Type.LEFT);
        if (runs.size() < 2) return;
        String began = Wording.when(runs.getFirst().at());
        if (began.equals(last.getString())) return;
        Component first = Type.body(began);
        float fx = Math.max(x + 6, dotX(0) - 6);
        if (fx + Type.width(first) + 10 < lastX) Type.on(g, first, fx, ty, quiet, Ink.INK, Type.LEFT);
    }

    /** The result nearest to the pointer, or -1. */
    int at(double mouseX, double mouseY) {
        if (mouseX < x || mouseX >= x + w || mouseY < y || mouseY >= y + h) return -1;
        int found = -1;
        double near = 14;
        for (int i = 0; i < runs.size(); i++) {
            double d = Math.abs(dotX(i) - mouseX);
            if (d < near) {
                near = d;
                found = i;
            }
        }
        return found;
    }

    /** The result under the pointer: its value, when and where. */
    void tip(GuiGraphics g, int i, float alpha) {
        Mark m = runs.get(i);
        Component value = Type.title(track.kind.words(m.value()));
        Component where = Type.body(Wording.when(m.at()) + (m.map().isEmpty() ? "" : ", " + m.map()));
        int tw = Math.max(Type.width(value), Type.width(where)) + 16, dx = (int) dotX(i), dy = (int) dotY(m.value());
        int tx = Math.max(x + 2, Math.min(x + w - tw - 2, dx - tw / 2));
        int ty = dy - 36 < y - 12 ? dy + 10 : dy - 36;
        Kit.panel(g, tx, ty, tw, 27, Ink.ROYAL, alpha, 3, Kit.DIAGONAL, false);
        Type.on(g, value, tx + 8, ty + 5, Ink.a(alpha, i == best ? Ink.GOLD_LIGHT : Ink.WHITE), Ink.ROYAL, Type.LEFT);
        Type.on(g, where, tx + 8, ty + 15, Ink.a(alpha, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.LEFT);
    }
}
