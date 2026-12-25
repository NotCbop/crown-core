package com.github.NGoedix.videoplayer.loading;

import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/**
 * The right side of the loading screen: how your team stands going into this game. The race to the finals is drawn as a
 * lane with every team on it and the finals line at second place. Spectators and staff get the top five instead.
 */
final class TeamCard {

    private static final int FACE = 18;
    private static final int LEADERS = 5;
    /** Where the names begin, clear of the emblem, and what the lane takes up. */
    private static final int NAMES_TOP = 32, LANE_H = 14;

    private TeamCard() {}

    /** Room the card needs below its top edge, faces included. */
    static int height() {
        return 136;
    }

    /** @param start when the loading screen appeared, for the entrance */
    static void draw(GuiGraphics g, Games.Game game, int x, int y, int w, long now, long start, float alpha) {
        CrownState.Team mine = CrownState.myTeam();
        if (mine == null) {
            if (!CrownState.hideScores() && started()) leaders(g, x, y, w, now, start, alpha);
            return;
        }
        boolean scores = !CrownState.hideScores() && started();
        int rgb = Ink.dark(mine.rgb(), 0.24f);
        int last = scores && game != null ? LastResults.place(game.id()) : 0;
        boolean finale = game != null && game.kind() == Games.Kind.FINALE;
        String why = CrownState.event().hold() ? "Scores hidden until the final" : started() ? "" : "Everyone starts from zero";
        int rows = (Math.min(4, mine.players().size()) + 1) / 2;
        int h = scores ? (last > 0 ? 122 : 110) - (finale ? LANE_H : 0) : NAMES_TOP + rows * 20 + (why.isEmpty() ? 6 : 20);
        Kit.panel(g, x, y, w, h, rgb, alpha, 5, Kit.DIAGONAL, true);
        plate(g, mine.name(), x + 34, y - 7, w - 46, now, start, alpha);
        Teams.emblem(g, mine, x - 11, y - 17, 44, false, alpha);
        if (scores) {
            standing(g, mine, finale, rgb, x, y, w, now, start, alpha);
            if (last > 0) {
                int row = y + h - 28;
                Icon.draw(g, "star", x + 13, row, alpha);
                line(g, Type.ordinal(last) + " here last time", x + 26, row + 1, rgb, alpha);
            }
            faces(g, mine, x + w - 14, y + h - FACE / 2 - 3, alpha);
        } else {
            names(g, mine, rgb, x + 14, y + NAMES_TOP, w - 28, alpha);
            line(g, why, x + 14, y + h - 16, rgb, alpha);
        }
    }

    /** Somebody has coins already; before that a table of zeros says nothing. */
    private static boolean started() {
        for (CrownState.Team t : CrownState.teams()) if (t.coins() > 0) return true;
        return false;
    }

    // ---- your team ----

    private static void standing(GuiGraphics g, CrownState.Team mine, boolean finale, int rgb, int x, int y, int w,
                                 long now, long start, float alpha) {
        float count = Motion.out(Motion.progress(now, start, 450, 1100));
        Type.gold(g, Type.ordinal(mine.place()), x + 14, y + 29, 3, alpha, Type.LEFT);
        String coins = Type.number(Math.round(mine.coins() * (double) count));
        int right = x + w - 14;
        Type.big(g, Type.title(coins), right, y + 36, 2, Ink.a(alpha, Ink.CREAM), Ink.dark(rgb, 0.72f), Type.RIGHT);
        int coinsW = Type.width(Type.title(Type.number(mine.coins()))) * 2;
        Icon.large(g, "coin", right - coinsW - 20, y + 36, alpha);
        if (!finale) lane(g, mine, rgb, x + 14, y + 66, w - 28, count, alpha);
        line(g, gap(mine, finale), x + 14, y + (finale ? 68 : 82), rgb, alpha);
    }

    /** Where you are against the finals line, in one sentence. */
    private static String gap(CrownState.Team mine, boolean finale) {
        if (finale) return mine.place() <= 2 ? "Playing for the crown" : "Out of the race for the crown";
        long second = nth(2), third = nth(3);
        if (mine.place() == 1) {
            long lead = mine.coins() - second;
            return lead == 0 ? "Level at the top" : Type.count(lead, "coin", "coins") + " ahead of 2nd";
        }
        if (mine.place() == 2) {
            long lead = mine.coins() - third;
            return lead == 0 ? "Sharing 2nd place" : "In the finals by " + Type.count(lead, "coin", "coins");
        }
        return Type.count(second - mine.coins(), "coin", "coins") + " from the finals";
    }

    /** Coins of the team in that place. Teams come sorted while scores may be shown. */
    private static long nth(int place) {
        List<CrownState.Team> teams = CrownState.teams();
        return teams.get(Math.min(place, teams.size()) - 1).coins();
    }

    private static void lane(GuiGraphics g, CrownState.Team mine, int rgb, int x, int y, int w, float open, float alpha) {
        List<CrownState.Team> teams = CrownState.teams();
        long low = teams.getLast().coins(), high = teams.getFirst().coins();
        double span = Math.max(1, high - low);
        int inner = w - 16;
        Kit.well(g, x, y + 2, w, 7, rgb, alpha);
        // The finals line; once you are 2nd it is the team behind that you have to stay ahead of.
        int line = x + 8 + (int) Math.round((nth(mine.place() == 2 ? 3 : 2) - low) / span * inner);
        for (int i = 0; i < 4; i++) {
            g.fill(line - 1, y - 2 + i * 4, line + 1, y + i * 4, Ink.a(alpha, Ink.WHITE));
        }
        for (int i = teams.size() - 1; i >= 0; i--) {
            CrownState.Team t = teams.get(i);
            if (t.id().equals(mine.id())) continue;
            int at = x + 8 + Math.round((float) ((t.coins() - low) / span) * inner * open);
            Kit.rhombus(g, at - 3, y + 2, 7, Ink.a(alpha, Ink.dark(rgb, 0.75f)));
            Kit.rhombus(g, at - 2, y + 3, 5, Ink.a(alpha, t.rgb()));
        }
        int at = x + 8 + Math.round((float) ((mine.coins() - low) / span) * inner * open);
        Kit.diamond(g, at - 6, y - 1, 13, alpha);
        Teams.emblem(g, mine, at - 5, y, 11, false, alpha);
    }

    /** Teammates hang on the lower edge, you in gold. */
    private static void faces(GuiGraphics g, CrownState.Team mine, int right, int y, float alpha) {
        List<CrownState.Player> team = mine.players();
        int n = Math.min(4, team.size()), x = right - n * (FACE + 5) + 3;
        for (int i = 0; i < n; i++) face(g, team.get(i), mine.rgb(), x + i * (FACE + 5), y, FACE, alpha);
    }

    private static void face(GuiGraphics g, CrownState.Player p, int rgb, int x, int y, int size, float alpha) {
        int edge = Ink.a(alpha, p.isMe() ? Ink.GOLD : Ink.dark(rgb, 0.68f));
        Kit.cut(g, x, y, size + 2, size + 2, 1, Kit.ALL, edge, edge);
        boolean away = p.status() == CrownState.Status.OFFLINE;
        Heads.draw(g, p.id(), p.name(), x + 1, y + 1, size, Ink.a(alpha, away ? 0x5A6480 : Ink.WHITE));
    }

    /** Without scores the card is about who you play with. */
    private static void names(GuiGraphics g, CrownState.Team mine, int rgb, int x, int y, int w, float alpha) {
        List<CrownState.Player> team = mine.players();
        int col = w / 2;
        for (int i = 0; i < Math.min(4, team.size()); i++) {
            CrownState.Player p = team.get(i);
            int px = x + (i % 2) * col, py = y + (i / 2) * 20;
            face(g, p, mine.rgb(), px, py, 14, alpha);
            Type.on(g, Type.fit(p.shownName(), Type.TITLE, col - 24), px + 20, py + 4,
                    Ink.a(alpha, p.isMe() ? Ink.GOLD_LIGHT : Ink.CREAM), rgb, Type.LEFT);
        }
    }

    // ---- everybody else ----

    private static void leaders(GuiGraphics g, int x, int y, int w, long now, long start, float alpha) {
        List<CrownState.Team> teams = CrownState.teams();
        int n = Math.min(LEADERS, teams.size());
        Kit.panel(g, x, y, w, 20 + n * 17, Ink.DEEP, alpha, 5, Kit.DIAGONAL, true);
        plate(g, "Going into this game", x + 10, y - 7, w - 22, now, start, alpha);
        for (int i = 0; i < n; i++) {
            CrownState.Team t = teams.get(i);
            float p = Motion.progress(now, start, 420 + i * 45L, 420);
            float a = alpha * p;
            int ry = y + 14 + i * 17, rgb = t.rgb(), text = Ink.a(a, Ink.textOn(rgb));
            g.pose().pushMatrix();
            g.pose().translate(Motion.slide(p, 12), 0);
            Kit.strip(g, x - 4, ry, w - 4, 14, rgb, a, 9);
            Teams.emblem(g, t, x - 1, ry + 2, 10, false, a);
            Type.on(g, Type.fit(t.name(), Type.TITLE, w - 80), x + 14, ry + 3, text, rgb, Type.LEFT);
            Type.on(g, Type.title(Type.number(t.coins())), x + w - 20, ry + 3, text, rgb, Type.RIGHT);
            g.pose().popMatrix();
        }
    }

    // ---- shared ----

    private static void plate(GuiGraphics g, String text, int x, int y, int room, long now, long start, float alpha) {
        var title = Type.fit(text, Type.TITLE, room - 18);
        float glint = Motion.reduced() ? -1f : Motion.progress(now, start, 900, 700);
        Kit.plate(g, x, y, Type.width(title) + 18, 15, alpha, Kit.BOTTOM, glint >= 1f ? -1f : glint);
        Kit.plateText(g, title, x + 9, y + 3, alpha, Type.LEFT);
    }

    private static void line(GuiGraphics g, String text, int x, int y, int surface, float alpha) {
        Type.on(g, Type.body(text), x, y, Ink.a(alpha, Ink.CREAM), surface, Type.LEFT);
    }
}
