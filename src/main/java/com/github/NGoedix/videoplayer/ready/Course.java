package com.github.NGoedix.videoplayer.ready;

import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

/**
 * The course: a line that steps up and down past the eight stations to a finish flag, white dashes ahead of the walker
 * and gold behind. Only geometry and drawing; who walks when is up to {@link ReadyScreen}.
 */
final class Course {

    private static final int STATIONS = Check.Station.values().length;
    private static final int MARGIN = 20;
    /** From this size on the pictures and the names are drawn larger. */
    static final int BIG = 60;

    private static final Identifier BARS_FULL = bars("ping_5"), BARS_LOW = bars("ping_2");

    static final int RED = 0xC2403A, AMBER = 0xC27A14;

    private int width, middle, size, drop;
    private float pitch;

    /** @param size edge of a station's tile */
    void place(int width, int middle, int size) {
        this.width = width;
        this.middle = middle;
        this.size = size;
        this.drop = Math.round(size * 0.4f);
        this.pitch = (width - 2f * MARGIN) / (STATIONS + 1f);
    }

    /** Height of the whole course with both lines of lettering. */
    static int height(int size) {
        return size + Math.round(size * 0.4f) + words(size);
    }

    /** Room for the lettering under a tile: big tiles carry a big name. */
    static int words(int size) {
        return size >= BIG ? 33 : 24;
    }

    int x(int station) {
        return Math.round(MARGIN + pitch * (station + 0.5f));
    }

    int y(int station) {
        return middle - drop / 2 + (station % 2 == 0 ? 0 : drop);
    }

    int flagX() {
        return Math.round(MARGIN + pitch * (STATIONS + 0.7f));
    }

    /** Where a walker ends up: at the flag, or short of it when there is something to fix. */
    float end(boolean ready) {
        return ready ? flagX() - (picture() + face()) / 2f - 5 : x(STATIONS - 1) + (size + face()) / 2f + 8;
    }

    /** Edge of the pictures on the tiles and of the flag. */
    private int picture() {
        return size >= BIG ? 48 : size >= 34 ? 32 : 16;
    }

    /** Edge of the walker's face. */
    int face() {
        return size >= BIG ? 32 : size >= 34 ? 24 : 16;
    }

    /** Height of the line at any point along it. */
    float lineY(float at) {
        int i = 0;
        while (i < STATIONS && at > x(i)) i++;
        if (i == 0) return y(0);
        float from = y(i - 1), to = i == STATIONS ? y(STATIONS) : y(i);
        float bend = (x(i - 1) + (i == STATIONS ? flagX() : x(i))) / 2f - drop / 2f;
        return Motion.lerp(from, to, Ink.clamp01((at - bend) / drop));
    }

    /** The station under the pointer, or -1. */
    int hit(double mx, double my) {
        for (int i = 0; i < STATIONS; i++) {
            if (Math.abs(mx - x(i)) <= pitch / 2f && my >= y(i) - size / 2f - 3 && my <= y(i) + size / 2f + words(size)) return i;
        }
        return -1;
    }

    void line(GuiGraphics g, float walked, float alpha) {
        int ahead = Ink.a(alpha * 0.55f, Ink.WHITE);
        for (int x = Math.max(0, Math.round(walked / 10f) * 10); x < flagX(); x += 10) stroke(g, x, x + 6, 1f, 0f, ahead);
        stroke(g, -4, walked, 2.5f, 0f, Ink.a(alpha, Ink.GOLD_OUTLINE));
        stroke(g, -4, walked, 1.5f, 0f, Ink.a(alpha, Ink.GOLD));
        stroke(g, -4, walked, 0.5f, -1f, Ink.a(alpha, Ink.GOLD_LIGHT));
    }

    /** A piece of the line; bends are cut upright so the pieces meet without gaps. */
    private void stroke(GuiGraphics g, float from, float to, float half, float shift, int argb) {
        float at = from;
        while (at < to) {
            float next = Math.min(to, nextBend(at));
            float y0 = lineY(at) + shift, y1 = lineY(next) + shift;
            Draw.quad(g, argb, at, y0 - half, at, y0 + half, next, y1 + half, next, y1 - half);
            at = next;
        }
    }

    private float nextBend(float at) {
        for (int i = 0; i < STATIONS; i++) {
            float bend = (x(i) + (i == STATIONS - 1 ? flagX() : x(i + 1))) / 2f - drop / 2f;
            if (at < bend) return bend;
            if (at < bend + drop) return bend + drop;
        }
        return width;
    }

    /**
     * @param done  0..1, how far this station's verdict has come up; before that it only waits
     * @param light 0..1, pointed at
     */
    void station(GuiGraphics g, int i, Check check, float done, float light, float alpha) {
        int cx = x(i), cy = y(i), left = cx - size / 2, top = cy - size / 2;
        int waiting = Ink.DEEP;
        int rgb = Ink.mix(waiting, colour(check.level()), done);
        // One flash of light as the walker checks it off.
        rgb = Ink.light(rgb, 0.25f * (done > 0f && !Motion.reduced() ? 1f - done : 0f) + 0.14f * light);
        Kit.panel(g, left, top, size, size, rgb, alpha, 3, Kit.DIAGONAL, size > 30);
        float cell = picture();
        icon(g, check.station(), check.level(), cx - cell / 2f, cy - cell / 2f, cell, alpha * Motion.lerp(0.5f, 1f, done));
        int mark = size >= 34 ? 16 : 9;
        String badge = badge(check.level());
        if (badge != null && done > 0f) {
            Icon.sized(g, badge, left + size - mark * 0.6f, top - mark * 0.4f + Motion.slide(done, -5f), mark, alpha * done);
        }
        int ty = top + size + 4;
        int room = Math.round(pitch) - 3;
        int letters = size >= BIG && Type.width(Type.title(check.station().label)) * 2 <= room ? 2 : 1;
        Type.draw(g, Type.fit(check.station().label, Type.TITLE, room), cx, ty, letters, Ink.a(alpha, Ink.WHITE), Ink.shadowOn(Ink.ROYAL), Type.CENTER);
        if (Type.width(Type.body(check.value())) <= room + 2) {
            Type.on(g, Type.body(check.value()), cx, ty + (letters == 2 ? 21 : 11), Ink.a(alpha * done, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.CENTER);
        }
    }

    void flag(GuiGraphics g, float alpha) {
        float cell = picture();
        Icon.sized(g, "flag", flagX() - cell / 2f, y(STATIONS) - cell / 2f - 1, cell, alpha);
    }

    /** The station's picture; the connection shows the bars of the player list, as full as they are there. */
    static void icon(GuiGraphics g, Check.Station station, Check.Level level, float x, float y, float cell, float alpha) {
        if (station != Check.Station.CONNECTION) {
            Icon.sized(g, station.icon, x, y, cell, alpha);
            return;
        }
        boolean slow = level == Check.Level.NOTE || level == Check.Level.FIX;
        Art.crisp(g, slow ? BARS_LOW : BARS_FULL, x, y, 10, 8, cell, cell, Ink.a(level == Check.Level.SKIP ? alpha * 0.4f : alpha, Ink.WHITE));
    }

    private static Identifier bars(String name) {
        return Identifier.withDefaultNamespace("textures/gui/sprites/icon/" + name + ".png");
    }

    static int colour(Check.Level level) {
        return switch (level) {
            case OK -> Ink.BRIGHT;
            case NOTE -> AMBER;
            case FIX -> RED;
            case SKIP -> Ink.DEEP;
        };
    }

    private static String badge(Check.Level level) {
        return switch (level) {
            case OK -> "check";
            case NOTE -> "warning";
            case FIX -> "warning_red";
            case SKIP -> null;
        };
    }
}
