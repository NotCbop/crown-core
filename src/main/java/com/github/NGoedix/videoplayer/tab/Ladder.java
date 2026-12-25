package com.github.NGoedix.videoplayer.tab;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The event as a ladder: one rung per team in order of its coins, further apart where the gap is bigger, with the gap
 * itself written on the edge between them. It remembers how it looked when it was last closed, so what changed since
 * then is seen moving when it opens again.
 */
final class Ladder {

    /** How long the old order stays up after opening, so the eye has found its team before anything moves. */
    private static final long RECALL_MS = 420;
    /** Where the lines under the ladder start. */
    private static final int INSET = 8;
    private static final Component STAFF = Type.title("Staff"), WATCHING = Type.title("Watching"), TEAMLESS = Type.title("No team");

    private final Map<String, Rung> rungs = new HashMap<>();
    private final Map<Integer, Motion.Glide> links = new HashMap<>();
    private final Crowd crowd = new Crowd();
    private final Words words = new Words();

    private List<CrownState.Team> shown = List.of();
    private boolean shownHidden;
    private long recallUntil;
    private String shape = "";

    private Map<?, CrownState.Player> grouped;
    private Map<String, List<CrownState.Player>> members = Map.of();

    Crowd crowd() {
        return crowd;
    }

    void opened(long now) {
        recallUntil = now + RECALL_MS;
    }

    /** The next opening starts from nothing. */
    void forget() {
        shown = List.of();
        rungs.clear();
        shape = "";
    }

    void render(GuiGraphics g, Wipe wipe) {
        group();
        boolean hidden = CrownState.hideScores();
        choose(hidden, wipe);
        CrownState.Team mine = CrownState.myTeam();
        int own = -1, cells = 4;
        for (int i = 0; i < shown.size(); i++) {
            if (mine != null && shown.get(i).id().equals(mine.id())) own = i;
            cells = Math.max(cells, players(shown.get(i)).size());
        }
        CrownState.Event event = CrownState.event();
        boolean playing = event.phase().inGame();
        Games.Game game = event.gameInfo();
        List<CrownState.Player> team = mine == null ? List.of() : players(mine);
        boolean hearts = playing && team.stream().anyMatch(p -> CrownState.vital(p.id()) != null);
        boolean kills = playing && (game != null && game.kind() == Games.Kind.PVP || team.stream().anyMatch(p -> p.kills() > 0));
        Plan plan = Plan.of(g.guiWidth(), g.guiHeight(), shown, own, hearts ? 2 : 1, Math.min(6, cells), hidden, playing);

        g.nextStratum();
        g.pose().pushMatrix();
        g.pose().scale(plan.zoom(), plan.zoom());
        g.pose().translate(plan.x(), 0);
        rails(g, plan, wipe, hidden);
        place(plan, hidden);
        Rung.Look look = new Rung.Look(plan, hidden, playing, hearts, kills, crowd, words);
        rungs(g, plan, own, look, wipe, false);
        if (hidden) secret(g, plan, wipe);
        else gaps(g, plan, own, wipe);
        rungs(g, plan, own, look, wipe, true);
        header(g, plan, event, game, wipe);
        footer(g, plan, wipe);
        g.pose().popMatrix();
    }

    // ---- what to show ----

    private void group() {
        if (grouped == CrownState.players()) return;
        grouped = CrownState.players();
        members = new HashMap<>();
        for (CrownState.Player p : CrownState.players().values()) members.computeIfAbsent(p.team(), k -> new ArrayList<>()).add(p);
    }

    private List<CrownState.Player> players(CrownState.Team t) {
        return members.getOrDefault(t.id(), List.of());
    }

    /** Takes over the current standings, except right after opening when the last ones are still up. */
    private void choose(boolean hidden, Wipe wipe) {
        List<CrownState.Team> now = new ArrayList<>(CrownState.teams());
        // A team nobody plays for and that has nothing is not part of this event.
        now.removeIf(t -> t.coins() == 0 && players(t).isEmpty());
        if (hidden) now.sort(Comparator.comparingInt(CrownState.Team::number));
        boolean same = hidden == shownHidden && ids(now).equals(ids(shown));
        if (same && wipe.now() < recallUntil) return;
        shown = now;
        shownHidden = hidden;
    }

    private static Set<String> ids(List<CrownState.Team> teams) {
        Set<String> out = new HashSet<>();
        for (CrownState.Team t : teams) out.add(t.id());
        return out;
    }

    // ---- the ladder ----

    /** The two uprights, seen between the rungs. Each grows down once the wipe has reached it and leaves with it. */
    private void rails(GuiGraphics g, Plan plan, Wipe wipe, boolean hidden) {
        if (shown.isEmpty()) return;
        int y = plan.top() + 10, h = plan.footerY() + (crowd.guests().isEmpty() ? -5 : 4) - y;
        for (int x : new int[]{9, plan.w() - Plan.SLANT - (hidden ? 14 : 30)}) {
            float edge = edge(plan, wipe, 3), full = plan.w() + 6;
            float p = Ink.clamp01((edge - x) / Math.min(120f, full - x));
            if (p > 0f) rail(g, x, y, Math.round(h * p), wipe.alpha(wipe.line(3)));
        }
    }

    /** How far to the right a line is uncovered. */
    private static float edge(Plan plan, Wipe wipe, int line) {
        return Motion.reduced() ? plan.w() + 6 : -Plan.OUT + (plan.w() + Plan.OUT + 6) * wipe.line(line);
    }

    private static void rail(GuiGraphics g, int x, int y, int h, float a) {
        Draw.rect(g, x, y, 6, h, Ink.a(a, Ink.INK));
        Draw.rect(g, x + 1, y, 4, h, Ink.a(a, Ink.GOLD_UNDER));
        Draw.rect(g, x + 1, y, 2, h, Ink.a(a, Ink.GOLD));
    }

    /** A different window or number of teams puts every rung in its place at once; otherwise they glide there. */
    private void place(Plan plan, boolean hidden) {
        String now = plan.zoom() + "/" + plan.w() + "/" + plan.rungH() + "/" + plan.ownExtra() + "/" + plan.rungsTop() + "/" + shown.size() + "/" + hidden;
        boolean fresh = !now.equals(shape);
        shape = now;
        for (int i = 0; i < shown.size(); i++) {
            Rung rung = rungs.computeIfAbsent(shown.get(i).id(), k -> new Rung());
            if (fresh) rung.snap(plan.tops()[i], shown.get(i));
            else rung.glideTo(plan.tops()[i]);
        }
    }

    /** @param climbing the teams on their way up, which pass in front of those they overtake; or all the others */
    private void rungs(GuiGraphics g, Plan plan, int own, Rung.Look look, Wipe wipe, boolean climbing) {
        for (int i = 0; i < shown.size(); i++) {
            CrownState.Team t = shown.get(i);
            Rung rung = rungs.get(t.id());
            float p = wipe.line(i + 1);
            if (rung.climbing() != climbing || p <= 0.004f) continue;
            int h = plan.rungH() + (i == own ? plan.ownExtra() : 0);
            g.pose().pushMatrix();
            g.pose().translate(0, rung.top());
            wipe.clip(g, -Plan.OUT, -5, plan.w() + Plan.OUT + 6, h + 10, p);
            // A layer of its own: Minecraft compares every element with those already in the layer.
            g.nextStratum();
            rung.draw(g, t, players(t), i == own, look, wipe.alpha(p));
            Draw.unclip(g);
            g.pose().popMatrix();
        }
    }

    /** "142 behind" on the edge between two rungs; it folds away while they trade places. */
    private void gaps(GuiGraphics g, Plan plan, int own, Wipe wipe) {
        for (int i = 0; i + 1 < shown.size(); i++) {
            CrownState.Team above = shown.get(i), below = shown.get(i + 1);
            boolean still = rungs.get(above.id()).settled() && rungs.get(below.id()).settled();
            float p = links.computeIfAbsent(i, k -> new Motion.Glide(260f, 1f)).to(still ? 1f : 0f)
                    * Motion.out(wipe.after(150 + i * 14L, 240)) * wipe.line(i + 2);
            long gap = above.coins() - below.coins();
            if (plan.tight() && i != own && i + 1 != own) continue;
            String text = gap <= 0 ? "level" : Type.number(gap) + (i == own ? " ahead" : " behind");
            int y = !plan.tight() ? (plan.rungBottom(i, i == own) + plan.tops()[i + 1]) / 2
                    : i == own ? plan.rungBottom(i, true) - 4 : plan.tops()[i + 1] + 4;
            link(g, plan, text, y, i == own || i + 1 == own, p, i + 2, wipe);
        }
    }

    /** A dark tab straddling an edge, opening from the right. */
    private void link(GuiGraphics g, Plan plan, String text, int y, boolean gold, float p, int line, Wipe wipe) {
        if (p <= 0.02f) return;
        Component c = Type.title(text);
        int w = Type.width(c) + 12, x = plan.linkRight() - w;
        float a = wipe.alpha(p);
        int seen = Motion.reduced() ? w : Math.round(w * p);
        int from = x + w - seen, to = Math.min(x + w, Math.round(edge(plan, wipe, line)));
        if (to <= from) return;
        Draw.clip(g, from, y - 6, to - from, 13);
        int c0 = Ink.a(a, gold ? Ink.GOLD_OUTLINE : Ink.NIGHT);
        Kit.cut(g, x, y - 5, w, 10, 3, Kit.ALL, c0, c0);
        Type.plain(g, c, x + 6, y - 4, Ink.a(a, gold ? Ink.GOLD_LIGHT : Ink.quietOn(Ink.NIGHT)), Type.LEFT);
        Draw.unclip(g);
    }

    private void secret(GuiGraphics g, Plan plan, Wipe wipe) {
        if (shown.isEmpty()) return;
        String why = CrownState.event().hold() ? "Scores are hidden until the finale" : "Scores are hidden in streamer mode";
        link(g, plan, why, plan.rungsTop() - 1, true, Motion.out(wipe.after(150, 260)) * wipe.line(1), 1, wipe);
    }

    // ---- above and below it ----

    /** The event's gold plate with the current game's strip running on from behind it. */
    private void header(GuiGraphics g, Plan plan, CrownState.Event event, Games.Game game, Wipe wipe) {
        float p = wipe.line(0), a = wipe.alpha(p);
        int y = plan.top(), h = Plan.HEADER;
        wipe.clip(g, -Plan.OUT, y - 3, plan.w() + Plan.OUT + 4, h + 6, p);
        Component title = words.fit(event.name(), Type.TITLE, Math.min(170, plan.w() * 2 / 5));
        int pw = Type.width(title) + 20, x = pw - 12, w = plan.w() - x;
        boolean on = game != null && event.phase() != CrownState.Phase.FINISHED && event.phase() != CrownState.Phase.LOBBY;
        int rgb = on ? Ink.mix(game.rgb(), Ink.NIGHT, 0.18f) : Ink.ROYAL;
        Kit.strip(g, x, y + 2, w, h - 3, rgb, a, Plan.SLANT);
        int tx = pw + 5;
        if (on) {
            game.drawChecker(g, x, y + 3, pw - x + 26, h - 5, 0, a);
            game.drawIcon(g, pw + 5, y + 1, 18, a);
            tx = pw + 32;
        } else {
            Icon.large(g, event.phase() == CrownState.Phase.FINISHED ? "trophy" : "crown", tx, y + 2, a);
            tx += 21;
        }
        float glint = wipe.after(260, 800);
        Kit.plate(g, -6, y, pw, h, a, Kit.DIAGONAL, glint >= 1f || Motion.reduced() ? -1f : glint);
        Kit.plateText(g, title, 4, y + 6, a, Type.LEFT);

        int end = plan.w() - Plan.SLANT - 5, ty = y + 7;
        if (event.mult() != 1 && on) end = multiplier(g, event.mult(), end, ty, rgb, a);
        String count = on && event.num() > 0 && event.of() > 0 && game.kind() != Games.Kind.FINALE ? "Game " + event.num() + " of " + event.of() : "";
        Component what = Type.title(headline(event, on ? game : null));
        int after = tx + Type.width(what);
        if (!count.isEmpty() && end - Type.width(Type.title(count)) > after + 10) {
            Component c = Type.title(count);
            Type.on(g, c, end, ty, Ink.a(a, Ink.CREAM), rgb, Type.RIGHT);
            end -= Type.width(c) + 12;
        }
        Type.on(g, words.fit(what.getString(), Type.TITLE, end - tx), tx, ty, Ink.a(a, Ink.CREAM), rgb, Type.LEFT);
        String where = on ? place(event) : "";
        if (!where.isEmpty() && Type.width(Type.title(where)) < end - after - 14) {
            Type.on(g, Type.title(where), after + 8, ty, Ink.a(a, Ink.quietOn(rgb)), rgb, Type.LEFT);
        }
        Draw.unclip(g);
    }

    /** "2x" and a coin; returns where the text before it has to end. */
    private static int multiplier(GuiGraphics g, double mult, int end, int y, int rgb, float a) {
        String n = mult == Math.rint(mult) ? Long.toString(Math.round(mult)) : Double.toString(mult);
        Component c = Type.title(n + "x");
        Icon.draw(g, "coin", end - 9, y - 1, a);
        Type.on(g, c, end - 11, y, Ink.a(a, Ink.GOLD_LIGHT), rgb, Type.RIGHT);
        return end - 11 - Type.width(c) - 9;
    }

    private static String headline(CrownState.Event e, Games.Game game) {
        if (e.phase() == CrownState.Phase.FINISHED) return "Final standings";
        if (e.phase() == CrownState.Phase.VOTING) return e.num() > 0 ? "Voting for game " + e.num() : "Voting for the next game";
        if (game != null) return game.name();
        if (e.of() <= 0) return "In the hub";
        if (e.played().isEmpty()) return e.of() + " games to play";
        return e.played().size() + " of " + e.of() + " games played";
    }

    private static String place(CrownState.Event e) {
        String round = e.rounds() > 1 && e.round() > 0 ? "round " + e.round() + " of " + e.rounds() : "";
        if (e.map().isBlank()) return round.isEmpty() ? "" : "Round" + round.substring(5);
        return round.isEmpty() ? e.map() : e.map() + ", " + round;
    }

    /** Staff and everybody without a team, on one quiet line; on as many as fit when there are no teams at all. */
    private void footer(GuiGraphics g, Plan plan, Wipe wipe) {
        List<Crowd.Guest> guests = crowd.guests();
        if (guests.isEmpty()) return;
        boolean names = !(CrownConfig.streamer.get() && CrownConfig.streamerNames.get());
        int room = g.guiHeight() / plan.zoom() - plan.footerY() - 30;
        int lines = shown.isEmpty() ? Math.max(1, Math.min(14, room / (Plan.FOOTER + 2))) : 1;
        if (shown.isEmpty() && names) lines = hall(g, plan, guests.size(), lines, wipe);
        int next = 0;
        for (int i = 0; i < lines && next < guests.size(); i++) {
            float p = wipe.line(shown.size() + 1 + i), a = wipe.alpha(p);
            int y = plan.footerY() + i * (Plan.FOOTER + 2);
            wipe.clip(g, 0, y, plan.w(), Plan.FOOTER, p);
            if (!shown.isEmpty() || !names) Kit.strip(g, 0, y, plan.w(), Plan.FOOTER, Ink.NIGHT, a, 6);
            if (names) {
                next = line(g, guests, next, i == lines - 1, plan.w() - 14, y, a);
            } else {
                next = guests.size();
                Type.on(g, Type.title(Type.count(next, "person", "people") + " without a team"), 8, y + 3,
                        Ink.a(a, Ink.quietOn(Ink.NIGHT)), Ink.NIGHT, Type.LEFT);
            }
            Draw.unclip(g);
        }
    }

    /** With no teams at all the names stand together on one panel; returns how many lines it holds. */
    private int hall(GuiGraphics g, Plan plan, int people, int lines, Wipe wipe) {
        int columns = columns(plan.w() - 14);
        lines = Math.min(lines, (people + columns - 1) / columns);
        float p = wipe.line(1);
        int y = plan.footerY() - 4, h = lines * (Plan.FOOTER + 2) + 7;
        wipe.clip(g, 0, y, plan.w(), h + 3, p);
        Kit.panel(g, 0, y, plan.w(), h, Ink.NIGHT, wipe.alpha(p), 5, Kit.DIAGONAL, true);
        Draw.unclip(g);
        return lines;
    }

    private static int columns(int end) {
        return Math.max(1, (end - INSET) / 108);
    }

    /** Faces and names from {@code from} on until the line is full; returns the first one that is left over. */
    private int line(GuiGraphics g, List<Crowd.Guest> guests, int from, boolean last, int end, int y, float a) {
        int x = INSET, i = from, column = shown.isEmpty() ? (end - x) / columns(end) : 0;
        for (; i < guests.size(); i++) {
            Crowd.Guest guest = guests.get(i);
            if (column == 0 && (i == 0 || guests.get(i - 1).staff() != guest.staff())) x = heading(g, guest.staff(), x, y, a);
            Component name = column > 0 ? words.fit(StreamerMode.shown(guest.name()), Type.TITLE, column - 16) : Type.title(StreamerMode.shown(guest.name()));
            int w = column > 0 ? column - 9 : 11 + Type.width(name);
            int left = guests.size() - i - 1;
            int keep = last && left > 0 ? 9 + Type.width(Type.title("and " + left + " more")) : 0;
            if (x + w + keep > end) break;
            Heads.draw(g, guest.id(), guest.name(), x, y + 2, 8, a);
            Type.on(g, name, x + 11, y + 3, Ink.a(a, Ink.CREAM), Ink.NIGHT, Type.LEFT);
            int after = x + 15 + Type.width(name);
            if (column > 0 && guest.staff() && after + Type.width(STAFF) < x + column) quietly(g, STAFF, after, y, a);
            x += w + 9;
        }
        if (last && i < guests.size()) {
            Type.on(g, Type.title((i == 0 ? "" : "and ") + (guests.size() - i) + " more"), x, y + 3, Ink.a(a, Ink.CREAM), Ink.NIGHT, Type.LEFT);
            return guests.size();
        }
        return i;
    }

    /** Who the next names are; returns where they start. */
    private static int heading(GuiGraphics g, boolean staff, int x, int y, float a) {
        Component c = staff ? STAFF : CrownState.phase().inGame() ? WATCHING : TEAMLESS;
        if (x > INSET) x += 6;
        quietly(g, c, x, y, a);
        return x + Type.width(c) + 7;
    }

    private static void quietly(GuiGraphics g, Component c, int x, int y, float a) {
        Type.on(g, c, x, y + 3, Ink.a(a, Ink.quietOn(Ink.BRIGHT)), Ink.NIGHT, Type.LEFT);
    }
}
