package com.github.NGoedix.videoplayer.pause;

import com.github.NGoedix.videoplayer.kit.Art;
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
import net.minecraft.network.chat.FontDescription;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The standings as a race track: one lane per team, each animal head standing at its team's coins on a shared scale,
 * so a gap on screen is a gap in coins. The line at second place is what gets a team into the finale. While there is
 * nothing to compare (scores hidden, or nobody has any) the players line up in their team's lane instead.
 */
final class Race {

    private static final int SURFACE = 0x173A8F;
    private static final int HEADER = 25;

    private static final String[] MEDALS = {"", "medal_gold", "medal_silver", "medal_bronze"};

    private static final class Lane {
        final Motion.Glide y = new Motion.Glide(700);
        final Motion.Glide coins = new Motion.Glide(900);
        CrownState.Team team;
        List<CrownState.Player> players = List.of();
        Component name;
        int order, place;
        boolean mine, out;
    }

    private final int x, y, w, h;
    private final Map<String, Lane> lanes = new HashMap<>();
    private final List<Lane> shown = new ArrayList<>();
    private final Motion.Glide low = new Motion.Glide(900);
    private final Motion.Glide high = new Motion.Glide(900);
    private final Motion.Glide finals = new Motion.Glide(900);

    private List<CrownState.Team> teams;
    private Map<?, CrownState.Player> players;
    private CrownState.Phase phase;
    private boolean byGame, hidden, compare;
    private long step = 100;
    private String verdict = "";
    private int laneH, nameW;
    /** Room for a head and its coins at each end of the track. */
    private int endRoom = 52;
    private int pointerX = Integer.MIN_VALUE, pointerY;
    private boolean pointed;
    private long overAt;

    Race(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
    }

    void byGame(boolean on) {
        byGame = on;
        teams = null;
    }

    /** Heads stand at their coins; otherwise the players are lined up. */
    boolean comparing() {
        return compare;
    }

    // ---- reading the state ----

    private void sync() {
        boolean hide = CrownState.hideScores();
        if (teams == CrownState.teams() && players == CrownState.players() && phase == CrownState.phase() && hide == hidden) return;
        teams = CrownState.teams();
        players = CrownState.players();
        phase = CrownState.phase();
        hidden = hide;
        List<CrownState.Team> order = new ArrayList<>(byGame ? CrownState.teamsByGame() : teams);
        long top = 0;
        for (CrownState.Team t : order) top = Math.max(top, coins(t));
        compare = !hidden && top > 0;
        if (!compare) order.sort(Comparator.comparingInt(CrownState.Team::number));

        int footer = h >= 250 ? 20 : h >= 150 ? 15 : 4;
        laneH = order.isEmpty() ? 0 : Math.max(8, Math.min(29, (h - HEADER - footer) / order.size()));
        nameW = w >= 380 ? 118 : w >= 240 ? 100 : 26;
        endRoom = laneH < 13 ? 38 : 52;
        CrownState.Team mine = CrownState.myTeam();
        shown.clear();
        for (CrownState.Team t : order) {
            Lane lane = lanes.computeIfAbsent(t.id(), id -> new Lane());
            lane.team = t;
            lane.players = t.players();
            lane.name = Type.fit(t.name(), Type.TITLE, nameW - 37);
            lane.order = shown.size();
            lane.place = byGame ? t.gamePlace() : t.place();
            lane.mine = mine != null && mine.id().equals(t.id());
            lane.out = byGame && allOut(lane.players);
            shown.add(lane);
        }
        scale();
        verdict = verdict(mine);
    }

    private static boolean allOut(List<CrownState.Player> players) {
        for (CrownState.Player p : players) if (p.status() != CrownState.Status.OUT) return false;
        return !players.isEmpty();
    }

    private long coins(CrownState.Team t) {
        return byGame ? t.game() : t.coins();
    }

    private void scale() {
        if (!compare) return;
        long min = coins(shown.getLast().team), max = coins(shown.getFirst().team);
        low.to(min);
        high.to(Math.max(max, min + 40));
        finals.to(shown.size() > 2 ? coins(shown.get(1).team) : max);
        double room = Math.max(40, trackW() - endRoom * 2);
        double raw = (high.target() - low.target()) * 52.0 / room;
        double unit = Math.pow(10, Math.floor(Math.log10(Math.max(1, raw))));
        step = (long) Math.max(1, unit * (raw <= unit ? 1 : raw <= unit * 2 ? 2 : raw <= unit * 5 ? 5 : 10));
    }

    /** One plain sentence about your own team, or about the front when you have none. */
    private String verdict(CrownState.Team mine) {
        if (hidden) return CrownState.event().hold() ? "Scores are hidden until the finale." : "Scores are hidden in streamer mode.";
        if (shown.isEmpty()) return "";
        if (!compare) return byGame ? "No coins in this game yet." : "Everybody starts at zero.";
        CrownState.Team first = shown.getFirst().team, second = shown.size() > 1 ? shown.get(1).team : first;
        if (first != second && (phase == CrownState.Phase.DODGEBOLT || phase == CrownState.Phase.FINISHED)) {
            return first.name() + " and " + second.name() + (phase == CrownState.Phase.FINISHED ? " played the finale." : " play the finale.");
        }
        if (mine == null) {
            long lead = coins(first) - coins(second);
            return lead == 0 ? first.name() + " and " + second.name() + " share the lead." : first.name() + " lead by " + coinsText(lead) + ".";
        }
        int place = byGame ? mine.gamePlace() : mine.place();
        if (place == 1) {
            long lead = coins(mine) - coins(second);
            return lead == 0 ? "Your team shares the lead." : "Your team leads by " + coinsText(lead) + ".";
        }
        String you = "You are " + Type.ordinal(place);
        if (byGame) return you + " in this game, " + coinsText(coins(first) - coins(mine)) + " behind the lead.";
        if (place == 2) {
            long ahead = shown.size() < 3 ? 0 : coins(mine) - coins(shown.get(2).team);
            return ahead == 0 ? you + "." : you + ", " + coinsText(ahead) + " ahead of 3rd.";
        }
        return you + ", " + coinsText(coins(second) - coins(mine)) + " short of the finale.";
    }

    private static String coinsText(long n) {
        return Type.count(n, "coin", "coins");
    }

    // ---- painting ----

    private int trackX() {
        return x + 6 + nameW;
    }

    private int trackW() {
        return w - 12 - nameW;
    }

    private float at(float coins, float lo, float hi) {
        return trackX() + endRoom + (trackW() - endRoom * 2) * Ink.clamp01((coins - lo) / Math.max(1f, hi - lo));
    }

    /** To the nearest real pixel, so pixel art and thin lines stay sharp wherever the coins put them. */
    private static float snap(GuiGraphics g, float v) {
        float px = Art.screenPixels(g);
        return Math.round(v * px) / px;
    }

    /** @param tabsW how much of the header the tabs or title cover */
    void draw(GuiGraphics g, int tabsW, long openedAt, long now) {
        sync();
        float p = Motion.out(Motion.progress(now, openedAt, 80, 520));
        g.pose().pushMatrix();
        g.pose().translate(Motion.slide(Motion.progress(now, openedAt, 80, 520), 16f), 0f);
        Kit.panel(g, x, y, w, h, SURFACE, p, 5, Kit.DIAGONAL, true);
        if (shown.isEmpty()) {
            Type.on(g, Type.body("The teams are not here yet."), x + w / 2f, y + h / 2f - 4, Ink.a(p, Ink.quietOn(SURFACE)), SURFACE, Type.CENTER);
            g.pose().popMatrix();
            return;
        }
        int top = y + HEADER, bottom = top + laneH * shown.size();
        lines(g, top, p);
        float lo = low.get(), hi = high.get(), line = snap(g, at(finals.get(), lo, hi));
        boolean finalsLine = compare && !byGame && shown.size() > 2;
        if (compare) ticks(g, top, bottom, tabsW, finalsLine ? line : -100, lo, hi, p);
        if (finalsLine) finals(g, line, top, bottom, p);
        for (Lane lane : shown) if (!lane.mine) lane(g, lane, top, lo, hi, openedAt, now);
        for (Lane lane : shown) if (lane.mine) lane(g, lane, top, lo, hi, openedAt, now);
        if (h >= 150) {
            int free = y + h - bottom;
            Type.on(g, Type.fit(verdict, FontDescription.DEFAULT, w - 20), x + 10, bottom + (free - 8) / 2, Ink.a(p, Ink.CREAM), SURFACE, Type.LEFT);
        }
        g.pose().popMatrix();
    }

    /** White lane markings of a running track. */
    private void lines(GuiGraphics g, int top, float p) {
        Draw.begin();
        for (int i = 0; i <= shown.size(); i++) {
            Draw.rectH(g, trackX() - 6, top + i * laneH - 1, trackW() + 5, 1, Ink.a(p * 0.34f, Ink.WHITE), Ink.a(p * 0.14f, Ink.WHITE));
        }
        Draw.end(g);
    }

    private void ticks(GuiGraphics g, int top, int bottom, int tabsW, float line, float lo, float hi, float p) {
        // Between the event's scale and one game's the marks of the new one would stand in a heap.
        if ((hi - lo) / step * 24 > trackW()) return;
        long first = (long) Math.ceil(lo / step) * step;
        for (long v = first; v <= hi; v += step) {
            float tx = Math.round(at(v, lo, hi));
            Draw.rect(g, tx, top, 1, bottom - top, Ink.a(p * 0.16f, Ink.WHITE));
            Component label = Type.title(Type.number(v));
            float half = Type.width(label) / 2f;
            if (tx - half < x + tabsW + 14 || Math.abs(tx - line) < half + 30) continue;
            Type.on(g, label, tx, top - 12, Ink.a(p, Ink.quietOn(SURFACE)), SURFACE, Type.CENTER);
        }
    }

    /** The chequered line at second place: whoever reaches it plays the finale. */
    private void finals(GuiGraphics g, float line, int top, int bottom, float p) {
        float grown = p * (bottom - top);
        int cell = 3;
        Draw.begin();
        Draw.rect(g, line - cell, top, cell * 2, grown, Ink.a(p, Ink.INK));
        for (int i = 0; i * cell < grown; i++) {
            Draw.rect(g, line - (i % 2 == 0 ? cell : 0), top + i * cell, cell, Math.min(cell, grown - i * cell), Ink.a(p, Ink.WHITE));
        }
        Draw.end(g);
        Component label = Type.title("Finale");
        float lw = Type.width(label) + 12, lx = Math.min(line - lw / 2f, x + w - 8 - lw);
        Icon.draw(g, "flag", lx, top - 14, p);
        Type.on(g, label, lx + 12, top - 13, Ink.a(p, Ink.GOLD_LIGHT), SURFACE, Type.LEFT);
    }

    private void lane(GuiGraphics g, Lane lane, int top, float lo, float hi, long openedAt, long now) {
        float t = Motion.progress(now, openedAt, 140 + lane.order * 35L, 900), p = Motion.out(Math.min(1f, t * 1.8f));
        float ly = top + lane.y.to(lane.order * laneH);
        int rgb = lane.team.rgb(), bh = laneH - 1;
        g.pose().pushMatrix();
        g.pose().translate(0f, ly);
        if (lane.mine) spotlight(g, bh, p);
        block(g, lane, rgb, bh, p);
        if (compare) runner(g, lane, rgb, bh, lo, hi, Motion.out(t), p);
        else lineUp(g, lane, rgb, bh, p);
        g.pose().popMatrix();
    }

    /** Gold edges along your own lane. */
    private void spotlight(GuiGraphics g, int bh, float p) {
        int from = trackX() - 12, len = trackW() + 10;
        Draw.begin();
        Draw.rectH(g, from, 0, len, bh, Ink.a(p * 0.55f, Ink.BRIGHT), Ink.a(p * 0.22f, Ink.BRIGHT));
        Draw.rectH(g, from, -1, len, 1, Ink.a(p, Ink.GOLD), Ink.a(p * 0.55f, Ink.GOLD));
        Draw.rectH(g, from, bh, len, 1, Ink.a(p, Ink.GOLD), Ink.a(p * 0.55f, Ink.GOLD));
        Draw.end(g);
    }

    /** The starting block: place and name on the team's enamel. */
    private void block(GuiGraphics g, Lane lane, int rgb, int bh, float p) {
        int bx = x - (lane.mine ? 4 : 0), bw = nameW + (lane.mine ? 6 : 0);
        Kit.strip(g, bx, 0, bw, bh, rgb, p, 7);
        if (lane.mine) {
            g.fill(bx, -1, bx + bw, 0, Ink.a(p, Ink.GOLD));
            g.fill(bx, bh, bx + bw - 7, bh + 1, Ink.a(p, Ink.GOLD));
            Kit.diamond(g, bx - 5, (bh - 9) / 2, 9, p);
        }
        float px = x + 3, cell = Math.min(16f, bh);
        if (!compare) {
            Teams.emblem(g, lane.team, px + snap(g, (16 - cell) / 2f), snap(g, (bh - cell) / 2f), cell, false, p);
        } else if (lane.place > 3 || bh < 12) {
            String place = nameW < 60 ? String.valueOf(lane.place) : Type.ordinal(lane.place);
            Type.on(g, Type.title(place), px + 9, (bh - 8) / 2, Ink.a(p, Ink.textOn(rgb)), rgb, Type.CENTER);
        } else {
            Icon.sized(g, MEDALS[lane.place], px + 1 + snap(g, (16 - cell) / 2f), snap(g, (bh - cell) / 2f), cell, p);
        }
        if (nameW >= 60) Type.on(g, lane.name, px + 24, (bh - 8) / 2, Ink.a(p, Ink.textOn(rgb)), rgb, Type.LEFT);
    }

    private void runner(GuiGraphics g, Lane lane, int rgb, int bh, float lo, float hi, float run, float p) {
        float coins = lane.coins.to(coins(lane.team));
        float from = trackX() - 2;
        float head = snap(g, Motion.lerp(trackX() + endRoom - 4, at(coins, lo, hi), Motion.reduced() ? 1f : run));
        float cell = laneH >= 13 ? Math.max(16f, bh) : laneH;
        float inset = Math.max(2f, bh * 0.22f);
        Draw.rectH(g, from, inset, head - from, bh - inset * 2f, Ink.a(0f, rgb), Ink.a(p * 0.9f, Ink.dark(rgb, 0.12f)));
        Draw.rectH(g, from, inset, head - from, 1, Ink.a(0f, rgb), Ink.a(p, Ink.light(rgb, 0.45f)));
        float hx = snap(g, head - cell / 2f), hy = snap(g, (bh - cell) / 2f);
        if (lane.mine) glow(g, lane, hx, hy, cell, p);
        else Teams.emblem(g, lane.team, hx, hy, cell, lane.out, p);
        Component text = Type.title(Type.number(Math.round(coins)));
        int ty = (bh - 8) / 2;
        boolean ahead = lane.place == 1;
        Type.on(g, text, ahead ? head + cell / 2f + 3 : head - cell / 2f - 3, ty, Ink.a(p, lane.mine ? Ink.GOLD_LIGHT : Ink.CREAM),
                ahead ? SURFACE : Ink.mix(SURFACE, Ink.dark(rgb, 0.3f), 0.5f), ahead ? Type.LEFT : Type.RIGHT);
    }

    /** Your own head wears the pack's white outline; a seasonal icon has none and stays as it is. */
    private static void glow(GuiGraphics g, Lane lane, float hx, float hy, float cell, float p) {
        String path = Art.glyph(lane.team.icon());
        if (path == null && !lane.out) Art.crisp(g, "_fonts/team/" + Teams.look(lane.team.id()).id() + "_glow", hx, hy, 16, cell, Ink.a(p, Ink.WHITE));
        else Teams.emblem(g, lane.team, hx, hy, cell, lane.out, p);
    }

    /** Nothing to race for: the four players stand in the lane. */
    private void lineUp(GuiGraphics g, Lane lane, int rgb, int bh, float p) {
        int slots = Math.max(4, lane.players.size());
        float slot = (trackW() - 4) / (float) slots;
        int face = bh >= 18 ? 16 : 8;
        boolean playing = CrownState.phase().inGame();
        for (int i = 0; i < lane.players.size(); i++) {
            CrownState.Player who = lane.players.get(i);
            int fx = Math.round(trackX() + 4 + i * slot), fy = (bh - face - 2) / 2;
            boolean away = who.status() == CrownState.Status.OFFLINE;
            Heads.framed(g, who.id(), who.shownName(), fx, fy, face, rgb, playing && who.status() == CrownState.Status.OUT, away ? p * 0.45f : p);
            int room = (int) slot - face - 9;
            if (room >= 26) {
                int colour = who.isMe() ? Ink.GOLD_LIGHT : away ? Ink.quietOn(SURFACE) : Ink.CREAM;
                Type.on(g, Type.fit(who.shownName(), Type.TITLE, room), fx + face + 5, (bh - 8) / 2, Ink.a(p, colour), SURFACE, Type.LEFT);
            }
        }
    }

    // ---- a closer look at one team ----

    private Lane laneAt(int mouseX, int mouseY) {
        if (!compare || shown.isEmpty() || mouseX < x || mouseX >= x + w) return null;
        int i = Math.floorDiv(mouseY - y - HEADER, laneH);
        return i < 0 || i >= shown.size() || shown.get(i).players.isEmpty() ? null : shown.get(i);
    }

    /** A card with the team's players and their coins beside the pointer, once it has rested on a lane for a moment. */
    void drawHover(GuiGraphics g, int mouseX, int mouseY, int screenW, int screenH, long now) {
        if (mouseX != pointerX || mouseY != pointerY) {
            if (pointerX != Integer.MIN_VALUE) pointed = true;
            pointerX = mouseX;
            pointerY = mouseY;
        }
        Lane lane = pointed ? laneAt(mouseX, mouseY) : null;
        if (lane == null) {
            overAt = now;
            return;
        }
        float p = Motion.out(Motion.progress(now, overAt, 120, 200));
        int cw = 156, ch = 12 + lane.players.size() * 12;
        // Under the lane it is about, never over it.
        int laneY = y + HEADER + lane.order * laneH;
        int cx = Math.min(mouseX + 10, Math.min(x + w, screenW) - cw - 5);
        int cy = laneY + laneH + 3 + ch < screenH - 4 ? laneY + laneH + 3 : laneY - ch - 4;
        int rgb = Ink.NIGHT;
        Kit.panel(g, cx, cy, cw, ch, rgb, p, 3, Kit.DIAGONAL, true);
        g.fill(cx + 1, cy + 1, cx + 4, cy + ch - 5, Ink.a(p, lane.team.rgb()));
        int py = cy + 7;
        for (CrownState.Player who : lane.players) {
            Heads.draw(g, who.id(), who.shownName(), cx + 8, py, 8, who.status() == CrownState.Status.OFFLINE ? p * 0.5f : p);
            long coins = byGame ? who.game() : who.coins();
            Icon.draw(g, "coin", cx + cw - 17, py - 1, p);
            Component number = Type.title(Type.number(coins));
            Type.on(g, number, cx + cw - 19, py, Ink.a(p, Ink.CREAM), rgb, Type.RIGHT);
            Type.on(g, Type.fit(who.shownName(), Type.TITLE, cw - 42 - Type.width(number)), cx + 20, py,
                    Ink.a(p, who.isMe() ? Ink.GOLD_LIGHT : Ink.CREAM), rgb, Type.LEFT);
            py += 12;
        }
    }
}
