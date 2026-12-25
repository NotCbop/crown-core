package com.github.NGoedix.videoplayer.tab;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** One team's strip of the ladder. Keeps what has to move smoothly: its place on screen, its coins, who went out. */
final class Rung {

    /** What a frame knows about all rungs. {@code playing} is false in the hub, where nobody can be out. */
    record Look(Plan plan, boolean hidden, boolean playing, boolean hearts, boolean kills, Crowd crowd, Words words) {}

    /** Between one player's name and the next face. */
    private static final int GAP = 6;

    private final Motion.Glide y = new Motion.Glide(620f);
    private final Motion.Glide coins = new Motion.Glide(700f);
    private final Motion.Glide gain = new Motion.Glide(700f);
    private final Motion.Glide beaten = new Motion.Glide(400f);
    private final Map<UUID, Motion.Glide> out = new HashMap<>();

    void snap(float top, CrownState.Team t) {
        y.snap(top);
        coins.snap(t.coins());
        gain.snap(t.game());
    }

    void glideTo(float top) {
        y.to(top);
    }

    float top() {
        return y.get();
    }

    boolean climbing() {
        return y.target() < y.get() - 1f;
    }

    boolean settled() {
        return Math.abs(y.target() - y.get()) < 1.5f;
    }

    /** Draws at 0,0 of the current pose. */
    void draw(GuiGraphics g, CrownState.Team t, List<CrownState.Player> players, boolean own, Look look, float a) {
        Plan plan = look.plan();
        int h = plan.rungH() + (own ? plan.ownExtra() : 0);
        boolean gone = look.playing() && !players.isEmpty() && players.stream().noneMatch(p -> inPlay(p.status()));
        int rgb = Ink.mix(t.rgb(), Ink.dark(t.rgb(), 0.48f), beaten.to(gone ? 1f : 0f));
        if (!look.hidden()) placeTag(g, t.place(), rgb, own, h, a);
        surface(g, plan.w(), h, rgb, own, a);
        int emblem = own ? 24 : 16;
        Teams.emblem(g, t, 12 - emblem / 2f, (h - emblem) / 2f, emblem, gone, a);
        if (plan.nameW() > 0) name(g, t, players, rgb, own, look, h, a);
        int n = Math.min(players.size(), plan.cells());
        if (own) {
            for (int i = 0; i < n; i++) ownPlayer(g, players.get(i), plan.cellsX() + i * plan.cellW(), h, rgb, look, a);
        } else {
            line(g, players, n, h, rgb, look, a);
        }
        if (!look.hidden()) score(g, t, rgb, own, plan, h, a);
    }

    private static boolean inPlay(CrownState.Status s) {
        return s == CrownState.Status.ALIVE || s == CrownState.Status.DONE;
    }

    /** Your own rung is edged in gold with a diamond in the cut, the others are plain enamel. */
    private static void surface(GuiGraphics g, int w, int h, int rgb, boolean own, float a) {
        int shade = Ink.a(a * 0.30f, 0x050914);
        Draw.begin();
        Draw.quad(g, shade, 2, h, 2, h + 2, w - Plan.SLANT, h + 2, w - Plan.SLANT + 1, h);
        if (own) goldEdged(g, w, h, rgb, a);
        else Kit.strip(g, 0, 0, w, h, rgb, a, Plan.SLANT);
        Draw.end(g);
    }

    private static void goldEdged(GuiGraphics g, int w, int h, int rgb, float a) {
        band(g, -3, -3, w + 6, h + 6, Ink.a(a, Ink.GOLD_OUTLINE), Ink.a(a, Ink.GOLD_OUTLINE));
        band(g, -2, -2, w + 4, h + 4, Ink.a(a, Ink.GOLD_LIGHT), Ink.a(a, Ink.GOLD_WARM));
        band(g, 0, 0, w, h, Ink.a(a, Ink.light(rgb, 0.05f)), Ink.a(a, Ink.dark(rgb, 0.14f)));
        Kit.facets(g, 0, 0, w - Plan.SLANT, h, rgb, a, 0, Kit.NONE);
        Draw.fill(g, 0, h - 1, w - Plan.SLANT, h, Ink.a(a * 0.7f, Ink.dark(rgb, 0.45f)));
    }

    /** A box with the rungs' slanted right end. */
    private static void band(GuiGraphics g, int x, int y, int w, int h, int top, int bottom) {
        Draw.begin();
        for (int r = 0; r < h; r++) {
            int in = Math.round(Plan.SLANT * r / (float) (h - 1));
            Draw.fill(g, x, y + r, x + w - in, y + r + 1, Kit.lerp(top, bottom, r / (float) h));
        }
        Draw.end(g);
    }

    /** Medals for the first three, a tab with the number for the rest; both stick out on the left. */
    private static void placeTag(GuiGraphics g, int place, int rgb, boolean own, int h, float a) {
        if (place >= 1 && place <= 3) {
            Icon.place(g, place, own ? -19 : -16, (h - 16) / 2f, a, rgb);
            return;
        }
        int th = own ? 17 : Math.min(15, h - 2), y = (h - th) / 2;
        Component n = Type.title(Integer.toString(place));
        if (own) {
            Kit.plate(g, -19, y, 22, th, a, Kit.TL | Kit.BL, -1f);
            Kit.plateText(g, n, -10, y + (th - 8) / 2, a, Type.CENTER);
        } else {
            int tab = Ink.dark(rgb, 0.58f);
            int c = Ink.a(a, tab);
            Kit.cut(g, -14, y, 18, th, 3, Kit.TL | Kit.BL, c, c);
            Type.on(g, n, -6, y + (th - 8) / 2, Ink.a(a, Ink.CREAM), tab, Type.CENTER);
        }
    }

    private static void name(GuiGraphics g, CrownState.Team t, List<CrownState.Player> players, int rgb, boolean own, Look look, int h, float a) {
        Component name = look.words().fit(t.name(), Type.TITLE, look.plan().nameW() - 8);
        int y = (h - 8) / 2;
        if (own) {
            String line = "Your team";
            if (look.playing()) {
                long in = players.stream().filter(p -> inPlay(p.status())).count();
                line = in == 0 ? "All out" : in + " still in";
            }
            y -= 6;
            quiet(g, look.words().fit(line, Type.TITLE, look.plan().nameW() - 8), Plan.NAME_X + 1, y + 12, rgb, a, Type.LEFT);
        }
        print(g, name, Plan.NAME_X + (own ? 1 : 0), y, rgb, a, Type.LEFT);
    }

    /** The strip's main lettering: warm white with a hard shadow, plain maroon on yellow, where a lit edge only blurs. */
    private static void print(GuiGraphics g, Component c, float x, float y, int rgb, float a, int align) {
        int ink = Ink.textOn(rgb);
        if (ink == Ink.CREAM) Type.on(g, c, x, y, Ink.a(a, ink), rgb, align);
        else Type.plain(g, c, x, y, Ink.a(a, ink), align);
    }

    /** Lettering that steps back: a pale tint, or a thinner maroon on yellow. */
    private static void quiet(GuiGraphics g, Component c, float x, float y, int rgb, float a, int align) {
        if (Ink.textOn(rgb) == Ink.CREAM) Type.on(g, c, x, y, Ink.a(a, Ink.mix(Ink.quietOn(rgb), Ink.CREAM, 0.5f)), rgb, align);
        else Type.plain(g, c, x, y, Ink.a(a, Ink.mix(Ink.GOLD_OUTLINE, rgb, 0.32f)), align);
    }

    // ---- people ----

    /** Darkens a face that is out, a little at a time. */
    private float gone(CrownState.Player p) {
        boolean is = p.status() == CrownState.Status.OUT;
        return out.computeIfAbsent(p.id(), id -> new Motion.Glide(400f, is ? 1f : 0f)).to(is ? 1f : 0f);
    }

    private static void face(GuiGraphics g, CrownState.Player p, int x, int y, int size, int rgb, float gone, float a) {
        if (p.status() == CrownState.Status.OFFLINE) {
            int line = Ink.a(a * 0.8f, Ink.dark(rgb, 0.5f));
            g.fill(x, y, x + size, y + 1, line);
            g.fill(x, y + size - 1, x + size, y + size, line);
            g.fill(x, y + 1, x + 1, y + size - 1, line);
            g.fill(x + size - 1, y + 1, x + size, y + size - 1, line);
            return;
        }
        int frame = Ink.a(a, Ink.dark(rgb, 0.62f));
        Kit.cut(g, x - 1, y - 1, size + 2, size + 2, 1, Kit.ALL, frame, frame);
        Heads.draw(g, p.id(), p.name(), x, y, size, Ink.a(a, Ink.mix(Ink.WHITE, 0x4A5470, gone)));
    }

    /** Lettering of somebody who is out or away sinks into the strip instead of standing on it. */
    private static void playerName(GuiGraphics g, Component name, CrownState.Player p, int x, int y, int rgb, float gone, float a) {
        int sunk = Ink.luma(rgb) < 0.46f ? Ink.mix(rgb, Ink.CREAM, 0.58f) : Ink.dark(rgb, 0.72f), ink = Ink.textOn(rgb);
        if (p.status() == CrownState.Status.OFFLINE || gone > 0.99f) Type.plain(g, name, x, y, Ink.a(a, sunk), Type.LEFT);
        else if (gone > 0.01f) Type.plain(g, name, x, y, Ink.a(a, Ink.mix(ink, sunk, gone)), Type.LEFT);
        else print(g, name, x, y, rgb, a, Type.LEFT);
    }

    /** The names stand in columns; a long one borrows room from its neighbours, and only what is left over is cut. */
    private void line(GuiGraphics g, List<CrownState.Player> players, int n, int h, int rgb, Look look, float a) {
        Plan plan = look.plan();
        int[] wide = new int[n];
        int total = -GAP;
        for (int i = 0; i < n; i++) {
            CrownState.Player p = players.get(i);
            wide[i] = 11 + Type.width(look.words().fit(p.shownName(), Type.TITLE, plan.w())) + (flagged(p, look) ? 11 : 0);
            total += wide[i] + GAP;
        }
        for (int over = total - (plan.cellsEnd() - plan.cellsX()); over > 0; over--) {
            int widest = 0;
            for (int i = 1; i < n; i++) if (wide[i] > wide[widest]) widest = i;
            wide[widest]--;
        }
        int[] at = new int[n];
        for (int i = 0; i < n; i++) at[i] = Math.max(plan.cellsX() + i * plan.cellW(), i == 0 ? 0 : at[i - 1] + wide[i - 1] + GAP);
        for (int i = n - 1, end = plan.cellsEnd(); i >= 0; end = at[i--] - GAP) at[i] = Math.min(at[i], end - wide[i]);
        for (int i = 0; i < n; i++) player(g, players.get(i), at[i], wide[i], h, rgb, look, a);
    }

    private static boolean flagged(CrownState.Player p, Look look) {
        return look.playing() && p.status() == CrownState.Status.DONE;
    }

    private void player(GuiGraphics g, CrownState.Player p, int x, int w, int h, int rgb, Look look, float a) {
        float gone = gone(p);
        face(g, p, x, (h - 8) / 2, 8, rgb, gone, a);
        boolean done = flagged(p, look);
        int room = w - 11 - (done ? 11 : 0);
        Component name = look.words().fit(p.shownName(), Type.TITLE, room);
        playerName(g, name, p, x + 11, (h - 8) / 2, rgb, gone, a);
        if (done) Icon.draw(g, "flag", x + 13 + Type.width(name), (h - 9) / 2f, a);
    }

    /** A teammate: a big face with everything beside it, or a small one with everything under it when it is narrow. */
    private void ownPlayer(GuiGraphics g, CrownState.Player p, int x, int h, int rgb, Look look, float a) {
        float gone = gone(p);
        boolean narrow = look.plan().cellW() < 66;
        int lines = look.hearts() ? 3 : 2, line = lines == 3 ? 10 : 11;
        int y = (h - (lines - 1) * line - 8) / 2;
        int bars = p.status() == CrownState.Status.OFFLINE ? 0 : look.crowd().bars(p.id());
        int room = look.plan().cellW() - 5, nameX = x + (narrow ? 11 : 20), tx = narrow ? x : nameX;
        boolean below = lines == 3 && !narrow && bars > 0;
        if (narrow) {
            face(g, p, x, y, 8, rgb, gone, a);
            if (look.hearts() && bars > 0) Icon.draw(g, "ping_" + bars, x + room - 10, y + line, a);
        } else {
            face(g, p, x, below ? y : (h - 16) / 2, 16, rgb, gone, a);
            if (below) Icon.draw(g, "ping_" + bars, x + 3, y + 20, a);
        }
        playerName(g, look.words().fit(p.shownName(), Type.TITLE, x + room - nameX), p, nameX, y, rgb, gone, a);
        if (look.hearts()) condition(g, p, tx, y + line, x + room - tx - (narrow ? 12 : 0), rgb, look, a);
        facts(g, p, tx, y + (lines - 1) * line, x + room - tx, rgb, look.hearts() ? 0 : bars, look, a);
    }

    /** Hearts as a bar, or the word for why there are none. */
    private static void condition(GuiGraphics g, CrownState.Player p, int x, int y, int room, int rgb, Look look, float a) {
        CrownState.Vital v = CrownState.vital(p.id());
        String word = switch (p.status()) {
            case OUT -> "Out";
            case DONE -> "Finished";
            case OFFLINE -> "Offline";
            default -> v == null ? "" : null;
        };
        if (word != null) {
            quiet(g, look.words().fit(word, Type.TITLE, room), x, y, rgb, a, Type.LEFT);
            return;
        }
        boolean gold = v.absorption() > 0.5f;
        Icon.draw(g, v.extra() != null && (v.extra().startsWith("frozen") || v.extra().startsWith("warming")) ? "heart_frozen" : gold ? "heart_gold" : "heart", x - 1, y - 1, a);
        float full = v.health() / Math.max(1f, v.max());
        Kit.gauge(g, x + 10, y + 1, Math.min(44, room - 10), 5, full, full < 0.3f ? Ink.WARN : 0xF23B3B, rgb, a);
    }

    private static void facts(GuiGraphics g, CrownState.Player p, int x, int y, int room, int rgb, int bars, Look look, float a) {
        int cx = x, end = x + room;
        if (look.kills()) cx = fact(g, "kills", p.kills(), cx, y, end, rgb, a);
        if (!look.hidden()) cx = fact(g, "coin", look.playing() ? p.game() : p.coins(), cx, y, end, rgb, a);
        if (bars > 0 && cx + 10 <= end) Icon.draw(g, "ping_" + bars, cx, y, a);
    }

    private static int fact(GuiGraphics g, String icon, long n, int x, int y, int end, int rgb, float a) {
        Component text = Type.title(Type.number(n));
        int w = 10 + Type.width(text);
        if (x + w > end) return x;
        Icon.draw(g, icon, x - 1, y - 1, a);
        print(g, text, x + 10, y, rgb, a, Type.LEFT);
        return x + w + 5;
    }

    // ---- coins ----

    private void score(GuiGraphics g, CrownState.Team t, int rgb, boolean own, Plan plan, int h, float a) {
        int right = plan.right();
        String total = Type.number(Math.round(coins.to(t.coins())));
        long now = Math.round(gain.to(t.game()));
        boolean gains = plan.gainW() > 0 && !plan.tight() && now != 0;
        int column;
        if (own && plan.bigOwn()) {
            Type.gold(g, total, right, (h - 16) / 2f, 2, a, Type.RIGHT);
            column = right - Type.width(Type.title(Type.number(t.coins()))) * 2 - 8;
        } else {
            Icon.draw(g, "coin", right - 9, (h - 8) / 2f - 1, a);
            print(g, Type.title(total), right - 11, (h - 8) / 2f, rgb, a, Type.RIGHT);
            column = right - plan.coinW() - 5;
        }
        if (gains) quiet(g, Type.title(Type.signed(now)), column, (h - 8) / 2f, rgb, a, Type.RIGHT);
    }
}
