package com.github.NGoedix.videoplayer.events;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.profile.Profiles;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import com.github.NGoedix.videoplayer.web.Dodgebolt;
import com.github.NGoedix.videoplayer.web.EventDetail;
import com.github.NGoedix.videoplayer.web.PlayerResult;
import com.github.NGoedix.videoplayer.web.TeamResult;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;

/** The Dodgebolt final: two teams either side of a slanted seam, their rounds as diamonds, first to three. */
final class FinalView {

    private static final int ROUNDS = 3;
    private static final int CORNER = 5;
    private long since;

    void restart() {
        since = Motion.now();
    }

    void paint(GuiGraphics g, EventDetail detail, Box b, Hits hits, float alpha, long now) {
        Dodgebolt last = detail.dodgebolt();
        int h = Math.min(b.h() - 8, 400), top = b.y() + 2, lean = Math.min(46, h / 4);
        float in = Motion.slide(Motion.progress(now, since, 0, 620), 40f);
        side(g, detail, last, true, b, top, h, lean, hits, alpha, -in, now);
        side(g, detail, last, false, b, top, h, lean, hits, alpha, in, now);
        boolean big = h >= 150;
        int times = h >= 320 && b.w() >= 760 ? 2 : 1, lw = big ? 124 * times : 62, lh = big ? 76 * times : 38, mid = b.x() + b.w() / 2;
        Games.of("db").drawLogo(g, mid - lw / 2f, top + (big ? 6 : 4), lw, lh, alpha * Motion.out(Motion.progress(now, since, 180, 420)));
        String verdict = last.winner().isEmpty() ? "The final ended " + last.score() : last.winnerName() + " won it " + last.score();
        Component text = Type.title(verdict);
        int pw = Type.width(text) + 30;
        float up = Motion.out(Motion.progress(now, since, 420, 420));
        float glint = (now - since - 800) / 1000f;
        g.pose().pushMatrix();
        g.pose().translate(mid - pw / 2, top + h - 12 + (Motion.reduced() ? 0f : (1f - up) * 8f));
        Kit.plate(g, 0, 0, pw, 20, alpha * up, Kit.DIAGONAL, glint <= 1f && !Motion.reduced() ? glint : -1f);
        Kit.plateText(g, text, 15, 6, alpha * up, Type.LEFT);
        g.pose().popMatrix();
    }

    private void side(GuiGraphics g, EventDetail detail, Dodgebolt last, boolean left, Box b, int top, int h, int lean, Hits hits, float alpha, float shift, long now) {
        String id = left ? last.first() : last.second(), name = left ? last.firstName() : last.secondName();
        int wins = left ? last.firstWins() : last.secondWins();
        boolean won = id.equals(last.winner());
        int rgb = Teams.look(id).rgb();
        g.pose().pushMatrix();
        g.pose().translate(shift, 0f);
        field(g, left, b, top, h, lean, rgb, alpha);
        int text = Ink.a(alpha, Ink.textOn(rgb));
        boolean big = h >= 150;
        int pad = 14, edge = left ? b.x() + pad : b.right() - pad, align = left ? Type.LEFT : Type.RIGHT;
        int room = b.w() / 2 - pad - lean / 2 - (big ? 56 : 52);
        int emblem = h >= 320 ? 80 : big ? 48 : 32;
        Teams.emblem(g, id, detail.event().theme(), left ? edge : edge - emblem, top + 10, emblem, false, alpha);
        if (won) Icon.sized(g, "crown_points", left ? edge + emblem / 2f - 8 : edge - emblem / 2f - 8, top - 5, 16, alpha);
        score(g, wins, won, left, b, top, h, lean, rgb, alpha);
        int y = top + 10 + emblem + 7;
        Component title = Type.title(name);
        int scale = h >= 320 && Type.width(title) * 3 <= room ? 3 : Type.width(title) * 2 <= room ? 2 : 1;
        Type.draw(g, title, edge, y, scale, text, Ink.textOn(rgb) == Ink.CREAM ? Ink.shadowOn(rgb) : Ink.light(rgb, 0.45f), align);
        y += scale * 8 + 7;
        rounds(g, edge, y, left, wins, rgb, alpha, now);
        TeamResult team = detail.team(id);
        int below = top + h - y - 24;
        if (team != null && below >= Math.min(4, team.players().size()) * 11 - 3) players(g, team.players(), left, edge, y + 20, below, rgb, hits, alpha, shift);
        else if (team != null) heads(g, team.players(), left, edge, y - 1, hits, alpha, shift);
        g.pose().popMatrix();
    }

    /** The two big numbers either side of the seam, below the logo. */
    private static void score(GuiGraphics g, int wins, boolean won, boolean left, Box b, int top, int h, int lean, int rgb, float alpha) {
        boolean tall = h >= 320 && b.w() >= 760;
        int scale = tall ? 12 : h >= 190 ? 7 : h >= 150 ? 6 : 4, from = top + (tall ? 162 : h >= 150 ? 84 : 46), y = from + Math.max(0, (top + h - 16 - from - scale * 8) / 2);
        float seam = b.x() + b.w() / 2f + lean / 2f - lean * (y + scale * 4 - top) / (float) h;
        Type.big(g, Type.title(Integer.toString(wins)), seam + (left ? -16 : 16), y, scale, Ink.a(alpha, won ? Ink.GOLD : Ink.CREAM),
                won ? Ink.GOLD_OUTLINE : Ink.dark(rgb, 0.65f), left ? Type.RIGHT : Type.LEFT);
    }

    /** Half of the page in the team's enamel: stepped outer corners, cut along the seam in the middle. */
    private static void field(GuiGraphics g, boolean left, Box b, int top, int h, int lean, int rgb, float alpha) {
        float mid = b.x() + b.w() / 2f + (left ? -2f : 2f), up = mid + lean / 2f, down = mid - lean / 2f, y1 = top + h;
        float far = left ? b.x() : b.right();
        int light = Ink.a(alpha, Ink.light(rgb, 0.06f)), dark = Ink.a(alpha, Ink.dark(rgb, 0.18f)), shade = Ink.a(alpha * 0.26f, 0x050914);
        Draw.quad(g, shade, far, y1, down, y1, down - 1, y1 + 3, far + (left ? CORNER : -CORNER), y1 + 3);
        for (int r = 0; r < CORNER; r++) {
            float in = left ? CORNER - r : r - CORNER, step = lean * r / (float) h, next = lean * (r + 1) / (float) h;
            int first = r == 0 ? Ink.a(alpha, Ink.light(rgb, 0.4f)) : light, end = r < 2 ? Ink.a(alpha, Ink.dark(rgb, 0.45f)) : dark;
            Draw.quad(g, first, far + in, top + r, up - step, top + r, up - next, top + r + 1, far + in, top + r + 1);
            Draw.quad(g, end, far + in, y1 - r - 1, down + next, y1 - r - 1, down + step, y1 - r, far + in, y1 - r);
        }
        float cut = lean * CORNER / (float) h;
        Draw.quad(g, far, top + CORNER, light, up - cut, top + CORNER, light, down + cut, y1 - CORNER, dark, far, y1 - CORNER, dark);
        float a = left ? far + (up - far) * 0.45f : up + (far - up) * 0.50f, w = Math.abs(up - far) * 0.24f;
        Draw.quad(g, Ink.a(alpha * 0.16f, Ink.light(rgb, 0.7f)), a, top + 1, a + w, top + 1, a + w - lean, y1 - 2, a - lean, y1 - 2);
    }

    private void rounds(GuiGraphics g, int edge, int y, boolean left, int wins, int rgb, float alpha, long now) {
        for (int i = 0; i < Math.max(ROUNDS, wins); i++) {
            int x = left ? edge + i * 17 : edge - 15 - i * 17;
            Kit.rhombus(g, x, y, 15, Ink.a(alpha, Ink.dark(rgb, 0.6f)));
            Kit.rhombus(g, x + 1, y + 1, 13, Ink.a(alpha, Ink.dark(rgb, 0.36f)));
            if (i < wins) Kit.diamond(g, x, y, 15, alpha * Motion.out(Motion.progress(now, since, 420 + i * 140L, 260)));
        }
    }

    /** Where a list has no room: the faces beside the rounds. */
    private static void heads(GuiGraphics g, List<PlayerResult> players, boolean left, int edge, int y, Hits hits, float alpha, float shift) {
        for (int i = 0; i < Math.min(4, players.size()); i++) {
            PlayerResult p = players.get(i);
            int x = left ? edge + 58 + i * 18 : edge - 58 - 16 - i * 18;
            hits.add(x + shift, y, 16, 16, () -> Profiles.open(p.uuid(), p.name()), () -> new Hits.Tip(StreamerMode.shown(p.name()), Teams.look(p.team()).rgb(), List.of()));
            Heads.draw(g, p.uuid(), p.name(), x, y, 16, alpha);
        }
    }

    private static void players(GuiGraphics g, List<PlayerResult> players, boolean left, int edge, int y, int room, int rgb, Hits hits, float alpha, float shift) {
        int size = room >= 4 * 28 ? 24 : room >= 4 * 19 ? 16 : 8, pitch = size == 24 ? Math.min(40, room / 4) : size == 16 ? Math.min(22, room / 4) : 11;
        int text = Ink.a(alpha, Ink.textOn(rgb));
        for (int i = 0; i < players.size() && (i + 1) * pitch <= room + 3; i++) {
            PlayerResult p = players.get(i);
            int hx = left ? edge : edge - size, ry = y + i * pitch;
            Component name = Type.title(StreamerMode.shown(p.name()));
            int w = size + 8 + Type.width(name);
            boolean over = hits.add((left ? hx : edge - w) + shift, ry, w, size + 1, () -> Profiles.open(p.uuid(), p.name()), null);
            Heads.draw(g, p.uuid(), p.name(), hx, ry, size, alpha);
            Type.on(g, name, left ? hx + size + 6 + (over ? 1 : 0) : hx - 6 - (over ? 1 : 0), ry + (size - 8) / 2, text, rgb, left ? Type.LEFT : Type.RIGHT);
        }
    }
}
