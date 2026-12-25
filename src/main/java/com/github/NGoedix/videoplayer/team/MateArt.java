package com.github.NGoedix.videoplayer.team;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState.Status;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Draws teammates: the framed face, the hearts that run out of it and the name tab behind it. Everything is laid out
 * from the panel's outer edge inwards, so that it can be mirrored for the right side of the screen.
 */
final class MateArt {

    /** Side of a framed face. */
    static final int FRAME = 22;
    /** Room for a face and its longest tab. */
    static final int WIDTH = 118;

    private static final int FACE = 16;
    private static final int TAB_H = 12;
    private static final int GAUGE_X = 25, GAUGE_Y = 14, GAUGE_H = 7;
    /** Ten hearts, whatever a heart is worth. */
    private static final float GAUGE_W = 40f;
    private static final int TICK = 4;

    private static final int HEART = 0xEE2B32;
    private static final int LOW_EDGE = 0xFF4238, LOW_BODY = 0x6E0B17;
    private static final int ICE = 0x8EDCFA;
    private static final int GROOVE = 0x190A16;
    private static final int GREY_FACE = 0x4A5470;

    private final GuiGraphics g;
    private final int team;
    private final boolean flip;
    private final long now;

    MateArt(GuiGraphics g, int teamRgb, boolean flip, long now) {
        this.g = g;
        this.team = teamRgb;
        this.flip = flip;
        this.now = now;
    }

    /** Where something {@code w} wide starts that lies {@code x} from the outer edge. */
    private int at(int x, int w) {
        return flip ? WIDTH - x - w : x;
    }

    // ---- faces and hearts ----

    /** One row of the panel: 22 high, at 0,0. */
    void row(Mate m, float alpha) {
        float gauge = m.gauge.get();
        int tabY = Math.round((1f - gauge) * (FRAME - TAB_H) / 2f);
        chip(m, tabY, alpha);
        tab(m, tabY, alpha);
        if (gauge > 0.02f) gauge(m, gauge, alpha);
        frame(m, at(0, FRAME), 0, alpha);
        if (gauge > 0.02f) heart(m, at(18, 9), 13, alpha * gauge);
    }

    void frame(Mate m, int x, int y, float alpha) {
        float out = m.out.get(), low = m.low.get(), ice = m.ice.get();
        int body = Ink.mix(team, Ink.NIGHT, out * 0.8f);
        body = Ink.mix(Ink.mix(body, LOW_BODY, low), ICE, ice);
        int edge = m.who.isMe() ? Ink.mix(Ink.GOLD, Ink.GOLD_DEEP, out) : Ink.dark(body, 0.7f);
        edge = Ink.mix(edge, LOW_EDGE, low);
        int shade = Ink.a(alpha * 0.26f, 0x050914);
        Kit.cut(g, x + 1, y + 2, FRAME, FRAME, 3, corners(), shade, shade);
        Kit.cut(g, x, y, FRAME, FRAME, 3, corners(), Ink.a(alpha, edge), Ink.a(alpha, edge));
        Kit.cut(g, x + 1, y + 1, FRAME - 2, FRAME - 2, 2, corners(),
                Ink.a(alpha, Ink.light(body, 0.10f)), Ink.a(alpha, Ink.dark(body, 0.14f)));
        int cutLeft = flip ? 3 : 1, cutRight = flip ? 1 : 3;
        g.fill(x + cutLeft, y + 1, x + FRAME - cutRight, y + 2, Ink.a(alpha, Ink.light(body, 0.42f)));

        int tint = Ink.mix(Ink.WHITE, GREY_FACE, out);
        tint = Ink.mix(Ink.mix(tint, ICE, ice * 0.75f), 0xFF7A70, m.flash(now) * (1f - out) * 0.8f);
        Heads.draw(g, m.who.id(), m.who.shownName(), x + 3, y + 3, FACE, Ink.a(alpha, tint));
        mark(m, x, y, alpha, out, ice);
    }

    /** The one picture that says why a face is not simply a face. */
    private void mark(Mate m, int x, int y, float alpha, float out, float ice) {
        Status s = m.who.status();
        if (out > 0.02f) {
            String icon = s == Status.OFFLINE ? "disconnect" : s == Status.SPECTATING ? "eye" : "cross";
            Icon.sized(g, icon, x + 5, y + 5, 12f, alpha * out);
        }
        if (s == Status.DONE) Icon.sized(g, "flag", flip ? x - 3 : x + 13, y + 12, 12f, alpha);
        if (ice > 0.02f) Icon.sized(g, "ice", flip ? x - 3 : x + 13, y - 3, 12f, alpha * ice);
    }

    private int corners() {
        return flip ? Kit.TL | Kit.BR : Kit.DIAGONAL;
    }

    private void heart(Mate m, int x, int y, float alpha) {
        String full = m.frozen() ? "heart_frozen" : m.gold > 0f ? "heart_gold" : m.health + m.gold > 1f ? "heart" : "heart_half";
        Icon.draw(g, "heart_empty", x, y, alpha);
        if (m.health > 0f) Icon.draw(g, full, x, y, alpha);
    }

    /** Ten slanted hearts in a dark groove: red for health, a lit run for what was just lost, gold on the end. */
    private void gauge(Mate m, float open, float alpha) {
        float perPoint = GAUGE_W / Math.max(20f, m.room.get());
        float goldRun = Math.min(20f, m.goldFill.get() * perPoint);
        int room = Math.round(m.room.get() * perPoint * open);
        int end = Math.round((m.room.get() * perPoint + goldRun) * open);
        int fill = Math.min(room, points(m.fill.get(), perPoint));
        int trail = Math.min(room, Math.round(m.trail.get() * perPoint));
        int body = Ink.mix(HEART, ICE, m.ice.get());
        int lost = Ink.mix(0xFFC9A0, Ink.WHITE, m.flash(now));
        Draw.begin();
        for (int r = 0; r < GAUGE_H; r++) {
            boolean rim = r == 0 || r == GAUGE_H - 1;
            run(r, -4, end + (rim ? 0 : 1), Ink.a(alpha, GROOVE));
            if (rim) continue;
            run(r, 0, fill, Ink.a(alpha, shade(body, r)));
            run(r, fill, trail, Ink.a(alpha, lost));
            run(r, room, end, Ink.a(alpha, shade(Ink.GOLD, r)));
            for (int t = TICK; t < end; t += TICK) run(r, t - 1, t, Ink.a(alpha * 0.55f, GROOVE));
        }
        Draw.end(g);
    }

    /** A sliver of health still shows as a pixel. */
    private static int points(float health, float perPoint) {
        return health <= 0f ? 0 : Math.max(1, Math.round(health * perPoint));
    }

    private static int shade(int rgb, int row) {
        return row == 1 ? Ink.light(rgb, 0.45f) : row >= GAUGE_H - 2 ? Ink.dark(rgb, 0.28f) : rgb;
    }

    /** One pixel row of the slanted gauge, from {@code a} to {@code b} along it. */
    private void run(int row, int a, int b, int argb) {
        if (b <= a) return;
        int x = at(GAUGE_X + (GAUGE_H - 1 - row) / 2 + a, b - a);
        Draw.fill(g, x, GAUGE_Y + row, x + b - a, GAUGE_Y + row + 1, argb);
    }

    // ---- what slides out from behind the face ----

    private void tab(Mate m, int y, float alpha) {
        float p = m.tab.get();
        if (p <= 0.02f) return;
        String icon = switch (m.note) {
            case HURT, LOW -> m.health > 0f ? m.frozen() ? "heart_frozen" : "heart" : "skull";
            case KILL -> "kills";
            case OUT -> "skull";
            default -> null;
        };
        String count = switch (m.note) {
            case HURT, LOW -> m.health > 0f ? hearts(m.health + m.gold) : "";
            case KILL -> Integer.toString(m.noteCount);
            default -> "";
        };
        Component number = Type.title(count);
        int side = (icon == null ? 0 : 13) + (count.isEmpty() ? 0 : 2 + Type.width(number));
        Component name = Type.fit(m.who.shownName(), Type.TITLE, WIDTH - FRAME - 13 - side);
        int nameW = Type.width(name);
        int w = Math.round(m.tabWidth.to(nameW + side + 13));
        int surface = Ink.mix(team, Ink.dark(team, 0.45f), m.out.get());
        int ink = Ink.a(alpha, Ink.textOn(surface));
        int x = tongue(y, w, p, surface, alpha);
        int from = flip ? x + 8 : x + 5;
        Type.on(g, name, from, y + 2, ink, surface, Type.LEFT);
        if (icon != null) Icon.draw(g, icon, from + nameW + 4, y + 1, alpha);
        if (!count.isEmpty()) Type.on(g, number, from + nameW + 15, y + 2, ink, surface, Type.LEFT);
        endTongue();
    }

    /** Quiet and dark: the server's word for them, or how far away they are. */
    private void chip(Mate m, int y, float alpha) {
        float p = m.chip.get();
        if (p <= 0.02f) return;
        boolean walk = m.extra.isEmpty();
        if (walk && m.metres < 0) return;
        String words = walk ? m.metres + " m" : Character.toUpperCase(m.extra.charAt(0)) + m.extra.substring(1);
        Component text = Type.fit(words, Type.TITLE, WIDTH - FRAME - 26);
        int arrow = walk ? 11 : 0;
        int surface = Ink.mix(Ink.dark(team, 0.62f), Ink.NIGHT, 0.5f);
        int x = tongue(y, Type.width(text) + arrow + 13, p, surface, alpha);
        int from = flip ? x + 8 : x + 5;
        int ink = Ink.a(alpha, Ink.quietOn(m.frozen() ? ICE : team));
        if (walk) arrow(from + 4, y + 6, m.bearing, ink);
        Type.on(g, text, from + arrow, y + 2, ink, surface, Type.LEFT);
        endTongue();
    }

    /** A slanted strip on its way out from behind the face; draws inside it are clipped until {@link #endTongue}. */
    private int tongue(int y, int w, float p, int surface, float alpha) {
        int hidden = FRAME - 4;
        Draw.clip(g, at(hidden, WIDTH - hidden), y - 1, WIDTH - hidden, TAB_H + 3);
        g.pose().pushMatrix();
        float back = (1f - p) * (w + 4);
        g.pose().translate(flip ? back : -back, 0f);
        int x = at(FRAME, w);
        int body = flip ? x : x - 4;
        if (flip) {
            Kit.stripLeft(g, body + 1, y + 2, w + 4, TAB_H - 1, 0x050914, alpha * 0.26f, 5);
            Kit.stripLeft(g, body, y, w + 4, TAB_H, surface, alpha, 5);
        } else {
            Kit.strip(g, body, y + 2, w + 5, TAB_H - 1, 0x050914, alpha * 0.26f, 5);
            Kit.strip(g, body, y, w + 4, TAB_H, surface, alpha, 5);
        }
        return x;
    }

    private void endTongue() {
        g.pose().popMatrix();
        Draw.unclip(g);
    }

    private void arrow(float cx, float cy, float turn, int argb) {
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().rotate(turn);
        Draw.poly(g, argb, 0f, -4f, 3.5f, 3f, 0f, 1.2f);
        Draw.poly(g, argb, 0f, -4f, 0f, 1.2f, -3.5f, 3f);
        g.pose().popMatrix();
    }

    /** 7 health points -> "3.5" hearts, rounded up to the half. */
    private static String hearts(float points) {
        int halves = (int) Math.ceil(points - 0.001f);
        return halves % 2 == 0 ? Integer.toString(halves / 2) : halves / 2 + ".5";
    }

    // ---- the compact line ----

    static final int CELL = 25;
    private static final int RAIL_TOP = 13;

    static int lineWidth(int mates) {
        return mates * CELL + 8;
    }

    /** The slanted rail the faces of the compact line stand on. {@code hearts} 0..1 makes room for the gauges. */
    static void rail(GuiGraphics g, int w, int rgb, float hearts, boolean flip, float alpha) {
        int h = 11 + Math.round(6f * hearts), dark = Ink.dark(rgb, 0.42f);
        if (flip) {
            Kit.stripLeft(g, 1, RAIL_TOP + 2, w, h, 0x050914, alpha * 0.26f, 6);
            Kit.stripLeft(g, 0, RAIL_TOP, w, h, dark, alpha, 6);
        } else {
            Kit.strip(g, 1, RAIL_TOP + 2, w, h, 0x050914, alpha * 0.26f, 6);
            Kit.strip(g, 0, RAIL_TOP, w, h, dark, alpha, 6);
        }
    }

    /** One face of the compact line with its hearts underneath. */
    void cell(Mate m, int x, float hearts, float alpha) {
        frame(m, x, 0, alpha);
        if (hearts <= 0.02f) return;
        float up = m.gauge.get(), a = alpha * hearts * up;
        int y = FRAME + 1, w = FRAME - 2;
        Kit.cut(g, x, y, FRAME, 5, 1, Kit.ALL, Ink.a(a, GROOVE), Ink.a(a, GROOVE));
        float per = w / Math.max(1f, m.room.get());
        int fill = points(m.fill.get(), per), trail = Math.round(m.trail.get() * per);
        int gold = Math.min(w, Math.round(m.goldFill.get() * per));
        int body = Ink.mix(HEART, ICE, m.ice.get());
        Draw.rect(g, x + 1, y + 1, fill, 3, Ink.a(a, Ink.light(body, 0.2f)), Ink.a(a, Ink.dark(body, 0.2f)));
        if (trail > fill) g.fill(x + 1 + fill, y + 1, x + 1 + trail, y + 4, Ink.a(a, Ink.mix(0xFFC9A0, Ink.WHITE, m.flash(now))));
        if (gold > 0) g.fill(x + 1, y + 1, x + 1 + gold, y + 2, Ink.a(a, Ink.GOLD));
    }

    static float entrance(Mate m, int seat, long now) {
        return Motion.out(Motion.progress(now, m.bornAt, seat * 45L, 460));
    }
}
