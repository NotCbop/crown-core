package com.github.NGoedix.videoplayer.events;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.Teams;
import com.github.NGoedix.videoplayer.web.EventInfo;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The events as bunting: one rope per season between gold pegs, a pennant per event in the champions' colour. Runs off
 * both sides of the screen; drag it, scroll it or step through it.
 */
final class PennantLine {

    private static final int SAG = 6;
    private static final int GAP = 5;
    private static final int CLICK = 3;

    private static final class Pennant {
        final EventInfo event;
        final int x;
        final String number, day;
        final Motion.Glide lift = new Motion.Glide(280f, 0f);

        Pennant(EventInfo event, int x) {
            this.event = event;
            this.x = x;
            this.number = EventText.number(event);
            this.day = EventText.day(event);
        }
    }

    /** A season's rope from peg to peg. */
    private record Rope(String first, String second, int from, int to) {}

    private final Consumer<EventInfo> chosen;
    private final List<Pennant> pennants = new ArrayList<>();
    private final List<Rope> ropes = new ArrayList<>();
    private final Motion.Glide scroll = new Motion.Glide(420f, 0f);
    private List<EventInfo> events = List.of();
    private float target;
    private int content, y, screen, w, h;
    private boolean dragging;
    /** How far the pointer went while it was down: a hand is never quite still during a click. */
    private double dragged;

    PennantLine(Consumer<EventInfo> chosen) {
        this.chosen = chosen;
    }

    /** Where the rope is; returns the first free y below the pennants. */
    int place(int y, int screenWidth, boolean small) {
        boolean resized = this.screen != screenWidth || this.w != (small ? 32 : 42);
        this.y = y;
        this.screen = screenWidth;
        this.w = small ? 32 : 42;
        this.h = small ? 34 : 50;
        if (resized) hang();
        return y + SAG + h + 5;
    }

    /** @param oldestFirst the events in the order they hang */
    void show(List<EventInfo> oldestFirst) {
        if (events.equals(oldestFirst)) return;
        events = List.copyOf(oldestFirst);
        hang();
    }

    private void hang() {
        pennants.clear();
        ropes.clear();
        int x = 18, from = x;
        String group = null;
        for (EventInfo e : events) {
            String its = EventText.group(e);
            if (!its.equals(group)) {
                if (group != null) {
                    x += 7;
                    rope(group, from, x);
                    from = x;
                }
                group = its;
                x += 11 + labelWidth(its) + 7;
            }
            pennants.add(new Pennant(e, x));
            x += w + GAP;
        }
        if (group != null) rope(group, from, x + 7);
        content = x + 7 + 18;
    }

    private void rope(String group, int from, int to) {
        int cut = group.lastIndexOf(' ');
        ropes.add(new Rope(cut < 0 ? group : group.substring(0, cut), cut < 0 ? "" : group.substring(cut + 1), from, to));
    }

    private static int labelWidth(String group) {
        int cut = group.lastIndexOf(' ');
        return cut < 0 ? Type.width(Type.title(group))
                : Math.max(Type.width(Type.title(group.substring(0, cut))), Type.width(Type.title(group.substring(cut + 1))));
    }

    /** Brings an event to the middle of the screen. */
    void reveal(String id, boolean atOnce) {
        for (Pennant p : pennants) {
            if (!p.event.id().equals(id)) continue;
            target = bounded(p.x + w / 2f - screen / 2f);
            if (atOnce) scroll.snap(target);
        }
    }

    private float bounded(float v) {
        return Math.max(0f, Math.min(content - screen, v));
    }

    void paint(GuiGraphics g, String selected, Hits hits, long opened, long now) {
        float shift = Math.round(scroll.to(target = bounded(target)));
        if (content < screen) shift = 0;
        for (Rope r : ropes) paintRope(g, r, shift, Motion.out(Motion.progress(now, opened, 80, 600)));
        int nth = 0;
        for (Pennant p : pennants) {
            float x = p.x - shift;
            if (x + w < -4 || x > screen + 4) continue;
            float in = Motion.out(Motion.progress(now, opened, 140 + nth++ * 28L, 520));
            boolean over = hits.add(x, y, w, h + SAG, () -> {}, null) && !dragging;
            boolean on = p.event.id().equals(selected);
            float lift = p.lift.to(on ? 1f : over ? 0.5f : 0f);
            g.pose().pushMatrix();
            g.pose().translate(x, y + sagAt(p.x + w / 2) + (Motion.reduced() ? 0f : (in - 1f) * 26f + lift * 3f));
            pennant(g, p, on, in);
            g.pose().popMatrix();
        }
        for (Rope r : ropes) {
            Kit.diamond(g, Math.round(r.from - shift) - 4, y - 4, 9, 1f);
            Kit.diamond(g, Math.round(r.to - shift) - 4, y - 4, 9, 1f);
        }
    }

    private int sagAt(int x) {
        for (Rope r : ropes) {
            if (x < r.from || x > r.to) continue;
            float t = (x - r.from) / (float) (r.to - r.from);
            return Math.round(4f * t * (1f - t) * SAG);
        }
        return 0;
    }

    private void paintRope(GuiGraphics g, Rope r, float shift, float in) {
        int from = Math.round(r.from - shift), to = Math.round(from + (r.to - r.from) * in);
        int x = Math.max(from, -2), end = Math.min(to, screen + 2);
        Draw.begin();
        while (x < end) {
            int sag = sagAt(x + Math.round(shift)), run = x + 1;
            while (run < end && sagAt(run + Math.round(shift)) == sag) run++;
            Draw.fill(g, x, y + sag + 1, run, y + sag + 2, Ink.a(0.45f, Ink.dark(Ink.DEEP, 0.5f)));
            Draw.fill(g, x, y + sag, run, y + sag + 1, Ink.solid(Ink.CREAM));
            x = run;
        }
        Draw.end(g);
        int lx = from + 11, ly = y + sagAt(r.from + 24) + 6;
        Type.on(g, Type.title(r.first), lx, ly, Ink.a(in, Ink.CREAM), Ink.DEEP, Type.LEFT);
        Type.on(g, Type.title(r.second), lx, ly + 11, Ink.a(in, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.LEFT);
    }

    private void pennant(GuiGraphics g, Pennant p, boolean on, float alpha) {
        EventInfo e = p.event;
        String champion = e.dodgebolt() == null ? "" : e.dodgebolt().winner();
        int rgb = !e.played() ? Ink.NIGHT : champion.isEmpty() ? Ink.ROYAL : Teams.look(champion).rgb();
        if (on) cloth(g, -2, 0, w + 4, h + 3, Ink.a(alpha, Ink.GOLD_OUTLINE), Ink.a(alpha, Ink.GOLD_OUTLINE));
        int edge = Ink.a(alpha, on ? Ink.GOLD : Ink.dark(rgb, 0.62f));
        cloth(g, on ? -1 : 0, 0, on ? w + 2 : w, on ? h + 1 : h, edge, edge);
        cloth(g, 1, 1, w - 2, h - 3, Ink.a(alpha, Ink.light(rgb, 0.08f)), Ink.a(alpha, Ink.dark(rgb, 0.16f)));
        g.fill(1, 1, w - 1, 2, Ink.a(alpha, on ? Ink.GOLD_EDGE : Ink.light(rgb, 0.4f)));
        Draw.quad(g, Ink.a(alpha * 0.2f, Ink.light(rgb, 0.7f)), w * 0.62f, 2, w * 0.95f, 2, w * 0.62f, h * 0.7f, w * 0.29f, h * 0.7f);
        boolean small = h < 40;
        int text = Ink.textOn(rgb);
        if (p.number.isEmpty()) Icon.large(g, "crown", w / 2f - 8, 3, alpha);
        else Type.draw(g, Type.title(p.number), w / 2f, small ? 3 : 5, 2f, Ink.a(alpha, text), text == Ink.CREAM ? Ink.shadowOn(rgb) : Ink.light(rgb, 0.4f), Type.CENTER);
        if (!small) Type.on(g, Type.title(p.day), w / 2f + 0.5f, 24, Ink.a(alpha, text), rgb, Type.CENTER);
        int ey = small ? 20 : 34;
        if (!champion.isEmpty()) {
            // The head has the cloth's own colour, so it gets a dark badge to stand out on.
            int badge = Ink.a(alpha, Ink.dark(rgb, 0.62f));
            Kit.cut(g, w / 2 - 7, ey - 2, 14, 13, 3, Kit.ALL, badge, badge);
            Teams.emblem(g, champion, e.theme(), w / 2f - 4.5f, ey, 9, false, alpha);
        } else if (!e.theme().isEmpty()) {
            List<String> heads = EventText.mascots(e.theme());
            for (int i = 0; i < 3; i++) Teams.emblem(g, heads.get(i), e.theme(), w / 2f - 14 + i * 9.5f, ey - (i == 1 ? 0 : 1), 9, false, alpha);
        }
    }

    /** A flag that ends in a stepped point. */
    private static void cloth(GuiGraphics g, int x, int y, int w, int h, int top, int bottom) {
        int tip = w / 4, body = h - tip;
        Draw.begin();
        Draw.rect(g, x, y, w, body, top, bottom);
        for (int r = 0; r < tip; r++) {
            int in = (r + 1) * 2 - 1;
            Draw.fill(g, x + in, y + body + r, x + w - in, y + body + r + 1, bottom);
        }
        Draw.end(g);
    }

    // ---- input ----

    boolean over(double my) {
        return my >= y - 6 && my < y + SAG + h + 3;
    }

    boolean press(double my) {
        dragging = over(my);
        dragged = 0;
        return dragging;
    }

    boolean drag(double dx) {
        if (!dragging) return false;
        dragged += Math.abs(dx);
        if (dragged < CLICK) return true;
        target = bounded(target - (float) dx);
        scroll.snap(target);
        return true;
    }

    /** Letting go without having dragged is a click on the pennant there. */
    void release(double mx) {
        if (dragging && dragged < CLICK) {
            for (Pennant p : pennants) {
                float x = p.x - (content < screen ? 0f : scroll.get());
                if (mx >= x && mx < x + w) chosen.accept(p.event);
            }
        }
        dragging = false;
    }

    void wheel(double amount) {
        target = bounded(target - (float) amount * (w + GAP) * 1.5f);
    }

    /** The event {@code by} places further along the rope, null at its ends. */
    EventInfo step(String from, int by) {
        for (int i = 0; i < events.size(); i++) {
            if (!events.get(i).id().equals(from)) continue;
            int to = i + by;
            return to < 0 || to >= events.size() ? null : events.get(to);
        }
        return null;
    }
}
