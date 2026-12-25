package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * One half of the duel: the team's enamel, its animal, its name and its blocks in the centre. The server's own bar
 * already shows who is still standing. The right half is the left one turned around the middle of the card, so both have exactly the same room.
 */
final class BattleBoxSide {

    /** How far the seam leans to each side of the middle. */
    private static final int LEAN = 8;
    private static final int CUT = 3;
    private static final int HEAD = 32;
    private static final int NAME_ROOM = 64;
    private static final long WIPE_MS = 620;
    /** Height of the window a score rolls in. */
    private static final int ROLL = 32;

    private final boolean right;
    private final int w, top, h;

    private CrownState.Team team, was;
    private boolean known;
    private long changedAt;
    private Component name = Component.empty();
    private boolean beaten;
    private int blocks, blocksWas;
    private long blocksAt;
    private final Motion.Glide dim = new Motion.Glide(700f, 0f);
    private final Motion.Glide lead = new Motion.Glide(500f, 0f);
    private final Motion.Glide crown = new Motion.Glide(500f, 0f);

    BattleBoxSide(boolean right, int w, int top, int h) {
        this.right = right;
        this.w = w;
        this.top = top;
        this.h = h;
    }

    static float seamX(int w, int top, int h, float y) {
        return w / 2f + LEAN * (1f - 2f * (y - top) / h);
    }

    /**
     * @param shown  null for the empty half of a break round
     * @param won   1 won, -1 lost, 0 neither
     */
    void show(CrownState.Team shown, int placed, int theirs, int won, long now) {
        String id = shown == null ? "" : shown.id(), old = team == null ? "" : team.id();
        if (!known || !id.equals(old)) {
            was = team;
            changedAt = known ? now : now - 10_000;
            known = true;
            name = shown == null ? Component.empty() : name(shown.name());
            dim.snap(0f);
            crown.snap(0f);
            blocks = blocksWas = placed;
            blocksAt = 0;
        }
        team = shown;
        if (placed != blocks) {
            blocksWas = blocks;
            blocks = placed;
            blocksAt = now;
        }
        boolean winner = won > 0;
        beaten = won < 0;
        dim.to(beaten ? 1f : 0f);
        crown.to(winner ? 1f : 0f);
        lead.to(winner || won == 0 && placed > theirs ? 1f : 0f);
    }

    boolean occupied() {
        return team != null;
    }

    /** Seasonal names can be long ("Cerulean Candy Canes"): the colour already says the first word. */
    private static Component name(String s) {
        int space = s.indexOf(' ');
        if (space > 0 && Type.width(Type.title(s)) > NAME_ROOM) s = s.substring(space + 1);
        return Type.fit(s, Type.TITLE, NAME_ROOM);
    }

    // ---- enamel ----

    void surface(GuiGraphics g, float alpha, long now) {
        float p = Motion.reduced() ? 1f : Motion.out(Motion.progress(now, changedAt, 0, WIPE_MS));
        if (p < 1f) enamel(g, was, 0f, alpha, 0f);
        enamel(g, team, (1f - p) * (w / 2f + LEAN), alpha, dim.get());
    }

    /** @param away how far the half still is from the seam, on its way in from the card's edge */
    private void enamel(GuiGraphics g, CrownState.Team t, float away, float alpha, float dimmed) {
        int base = t == null ? Games.of("bb").rgb() : t.rgb();
        int rgb = Ink.dark(base, 0.52f * dimmed);
        float shift = right ? away : -away;
        shape(g, 0, shift, Ink.a(alpha, Ink.dark(rgb, 0.70f)), Ink.a(alpha, Ink.dark(rgb, 0.70f)));
        shape(g, 1, shift, Ink.a(alpha, Ink.light(rgb, 0.06f)), Ink.a(alpha, Ink.dark(rgb, 0.12f)));
        float settled = Ink.clamp01(1f - away / 20f) * alpha;
        if (settled <= 0f) return;
        if (t == null) checker(g, settled);
        else facets(g, rgb, settled);
        int lit = Ink.a(settled * 0.85f, Ink.light(rgb, 0.34f)), low = Ink.a(settled * 0.8f, Ink.dark(rgb, 0.34f));
        int seam = (int) seamX(w, top, h, right ? top : top + h);
        if (right) {
            g.fill(seam, top + 1, w - 1 - CUT, top + 2, lit);
            g.fill(seam - 2 * LEAN, top + h - 2, w - 1, top + h - 1, low);
        } else {
            g.fill(1, top + 1, seam + 2 * LEAN, top + 2, lit);
            g.fill(1 + CUT, top + h - 2, seam, top + h - 1, low);
        }
    }

    private void shape(GuiGraphics g, int in, float shift, int from, int to) {
        float y0 = top + in, y1 = top + h - in;
        float edge = right ? w - in : in;
        float s0 = toward(seamX(w, top, h, y0) + shift, edge), s1 = toward(seamX(w, top, h, y1) + shift, edge);
        int cut = CUT + 1 - in;
        if (right) {
            int x = Math.min(w - in, (int) Math.ceil(s0));
            Draw.quad(g, s0, y0, from, s1, y1, to, x, y1, to, x, y0, from);
            Kit.cut(g, x, top + in, w - in - x, h - 2 * in, cut, Kit.TR, from, to);
        } else {
            int x = Math.max(in, (int) Math.floor(s1));
            Draw.quad(g, x, y0, from, x, y1, to, s1, y1, to, s0, y0, from);
            Kit.cut(g, in, top + in, x - in, h - 2 * in, cut, Kit.BL, from, to);
        }
    }

    private float toward(float x, float edge) {
        return right ? Math.min(x, edge) : Math.max(x, edge);
    }

    /** A beam of light along the seam and a dark outer corner, turned around for the other half. */
    private void facets(GuiGraphics g, int rgb, float alpha) {
        int beam = Ink.a(alpha * 0.16f, Ink.light(rgb, 0.65f));
        int low = Ink.a(alpha * 0.30f, Ink.dark(rgb, 0.45f));
        float y0 = top + 1, y1 = top + h - 1;
        turned(g, beam, 60, y0, 44, y1, 20, y1, 36, y0);
        turned(g, low, 1, y1 - 26, 1, y1 - CUT, 1 + CUT, y1, 30, y1);
    }

    private void turned(GuiGraphics g, int argb, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3) {
        if (right) {
            float yy = 2 * top + h;
            Draw.quad(g, argb, w - x0, yy - y0, w - x1, yy - y1, w - x2, yy - y2, w - x3, yy - y3);
        } else {
            Draw.quad(g, argb, x0, y0, x1, y1, x2, y2, x3, y3);
        }
    }

    /** Nobody to fight this round: the half wears the game's own pattern and logo. */
    private void checker(GuiGraphics g, float alpha) {
        int x = w / 2 - LEAN;
        Games.Game game = Games.of("bb");
        Draw.clip(g, x, top + 1 + CUT, w - 1 - x, h - 2 - CUT);
        game.drawChecker(g, x, top + 1, w - 1 - x, h - 2, 0f, alpha);
        Draw.unclip(g);
        game.drawLogo(g, w / 2f + 3, top + 5, 74, 45, alpha);
    }

    // ---- what stands on it ----

    void content(GuiGraphics g, float alpha, float versus, long now) {
        if (team == null) return;
        float p = Motion.progress(now, changedAt, 220, 420);
        if (p <= 0f) return;
        float a = alpha * p, slide = Motion.slide(p, 14f);
        g.pose().pushMatrix();
        g.pose().translate(right ? slide : -slide, 0f);
        int surface = Ink.dark(team.rgb(), 0.52f * dim.get());
        animal(g, a, versus);
        score(g, a * Ink.clamp01(1f - versus * 1.5f), surface, now);
        Type.on(g, name, right ? w - 7 : 7, top + 41, Ink.a(a, beaten ? Ink.quietOn(surface) : Ink.textOn(surface)), surface,
                right ? Type.RIGHT : Type.LEFT);
        g.pose().popMatrix();
    }

    /** Close to the seam before the fight, back in its corner once the score needs the room. */
    private void animal(GuiGraphics g, float alpha, float versus) {
        float x = 5f + 15f * versus, y = top + 7;
        if (right) x = w - x - HEAD;
        float gone = dim.get();
        Teams.emblem(g, team, x, y, HEAD, false, alpha * (1f - gone));
        if (gone > 0f) Teams.emblem(g, team, x, y, HEAD, true, alpha * gone);
        float c = crown.get();
        if (c > 0.02f) Icon.large(g, "crown", x + 8, y - 11 - (1f - c) * 6f, alpha * c);
    }

    /** Rolls to the next number like a counter, inside its own window so nothing has to fade. */
    private void score(GuiGraphics g, float alpha, int surface, long now) {
        if (alpha < 0.02f) return;
        int x = right ? w - 57 : 57, y = top + 9;
        float k = Motion.reduced() ? 1f : Motion.outCubic(Motion.progress(now, blocksAt, 0, 360));
        int argb = Ink.a(alpha, Ink.mix(Ink.CREAM, Ink.GOLD, lead.get()));
        int edge = Ink.mix(Ink.dark(surface, 0.72f), Ink.GOLD_OUTLINE, lead.get());
        float travel = blocks >= blocksWas ? ROLL : -ROLL;
        Draw.clip(g, x - 16, top + 8, 32, ROLL);
        if (k < 1f && blocks != blocksWas) number(g, blocksWas, x, y - travel * k, argb, edge);
        number(g, blocks, x, y + travel * (1f - k), argb, edge);
        Draw.unclip(g);
    }

    private static void number(GuiGraphics g, int n, float x, float y, int argb, int edge) {
        Type.big(g, Type.title(String.valueOf(n)), x, y, 4, argb, edge, Type.CENTER);
    }
}
