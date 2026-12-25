package com.github.NGoedix.videoplayer.recap;

import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.recap.RecapData.Mine;
import com.github.NGoedix.videoplayer.recap.RecapData.PlayerLine;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntToDoubleFunction;

/**
 * The last beat: what you did, next to what your team did. Spectators and staff, who did nothing, get the game's best
 * players instead.
 */
final class MyNumbers {

    /** @param wedge where the coloured field with the big number begins; {@code screen} is the full width */
    record Box(int x, int w, int wedge, int screen, float y, float h) {}

    /** @param measure the personal best it can be, or "" */
    private record Fact(String icon, String text, String measure) {}

    /** With less room than this the coloured field would squeeze the names of the team, so the coins go next to yours. */
    private static final int WIDE = 330, COINS_W = 66;

    private MyNumbers() {}

    static boolean worthShowing(RecapData d) {
        if (d.me() == null) return !d.covered() && !d.players().isEmpty();
        return !d.covered() || !facts(d).isEmpty() || !rounds(d).isEmpty();
    }

    static void draw(GuiGraphics g, RecapData d, Box b, float alpha, IntToDoubleFunction arrive, float count) {
        if (d.me() == null) best(g, d, b, alpha, arrive);
        else mine(g, d, b, alpha, arrive, count);
    }

    private static void mine(GuiGraphics g, RecapData d, Box b, float alpha, IntToDoubleFunction arrive, float count) {
        Mine me = d.me();
        boolean covered = d.covered();
        CrownState.Team known = CrownState.team(me.team());
        int rgb = known != null ? known.rgb() : Teams.look(me.team()).rgb();
        boolean wide = b.w >= WIDE;
        int room = covered || !wide ? b.w : b.wedge - b.x - 6;
        int beside = covered || wide ? 0 : COINS_W;

        List<PlayerLine> team = covered ? List.of() : d.members(me.team());
        int block = 34 + 24 + (team.isEmpty() ? 0 : 8 + (team.size() + 1) / 2 * 18);
        float top = Math.round(b.y + (b.h - block) / 2f);

        if (!covered) coins(g, d, b, wide, top, rgb, alpha, (float) arrive.applyAsDouble(1), count);

        float in = (float) arrive.applyAsDouble(0), a = alpha * in;
        Minecraft mc = Minecraft.getInstance();
        g.pose().pushMatrix();
        g.pose().translate(b.x - slide(in), top);
        Heads.framed(g, CrownState.selfId(), mc.getUser().getName(), 0, 0, 32, rgb, false, a);
        RecapShow.heading(g, mc.getUser().getName(), 42, 3, room - beside - 42, a);
        String quiet = !covered && me.place() > 0 ? Type.ordinal(me.place()) + " of " + d.players().size() + " players" : "Your " + d.gameName();
        Type.on(g, Type.body(quiet), 42, 23, Ink.a(a, Ink.quietOn(Ink.NIGHT)), Ink.NIGHT, Type.LEFT);
        g.pose().popMatrix();

        in = (float) arrive.applyAsDouble(2);
        g.pose().pushMatrix();
        g.pose().translate(b.x - slide(in), top + 40);
        // The rounds tell more than another number, so they get their room first.
        int line = me.best().contains("coins") ? room - beside : room;
        int used = facts(g, d, line - roundsWidth(rounds(d)), alpha * in);
        rounds(g, rounds(d), used, line, alpha * in);
        g.pose().popMatrix();

        if (!team.isEmpty()) team(g, team, rgb, b.x, top + 66, room, alpha, arrive, me.team());
    }

    private static float slide(float in) {
        return Motion.reduced() ? 0f : (1f - in) * 16f;
    }

    private static void coins(GuiGraphics g, RecapData d, Box b, boolean wide, float top, int rgb, float alpha, float in, float count) {
        if (wide) RecapShow.wedge(g, b.wedge, b.screen, b.y, b.h, rgb, in, alpha * in);
        else rgb = Ink.NIGHT;
        float middle = wide ? (b.wedge + (b.h - 12) * 0.22f + Math.min(b.screen, b.x + b.w + 16)) / 2f : b.x + b.w - COINS_W / 2f + 4;
        boolean best = d.me().best().contains("coins");
        float y = wide ? Math.round(b.y + b.h / 2f) - (best ? 21 : 14) : top - 2;
        String number = Type.number(Math.round(d.me().coins() * (double) count));
        Type.gold(g, number, middle, y, 3, alpha * in, Type.CENTER);
        Component word = Type.title(d.me().coins() == 1 ? "coin" : "coins");
        float half = (Type.width(word) + 12) / 2f;
        Icon.draw(g, "coin", middle - half, y + 28, alpha * in);
        Type.on(g, word, middle - half + 12, y + 29, Ink.a(alpha * in, Ink.textOn(rgb)), rgb, Type.LEFT);
        if (best) newBest(g, Math.round(middle), Math.round(y + 43), alpha * in * Ink.clamp01(count * 4f - 3f), true);
    }

    /** The one gold thing next to a number; returns its width. */
    private static int newBest(GuiGraphics g, int x, int y, float alpha, boolean centred) {
        Component text = Type.title("New best");
        int w = Type.width(text) + 12, left = centred ? x - w / 2 : x;
        Kit.plate(g, left, y, w, 14, alpha, Kit.DIAGONAL, -1f);
        Kit.plateText(g, text, left + 6, y + 3, alpha, Type.LEFT);
        return w;
    }

    // ---- what you did ----

    private static List<Fact> facts(RecapData d) {
        Mine me = d.me();
        Games.Game game = d.info();
        List<Fact> out = new ArrayList<>();
        boolean tag = d.game().equals("pkt");
        if (me.timeMs() > 0) out.add(new Fact("clock", Type.split(me.timeMs()), ""));
        if (me.finish() > 0 && !d.covered()) out.add(new Fact("flag", d.game().equals("sg") && me.finish() == 1 ? "Survived to the end" : "Finished " + Type.ordinal(me.finish()), ""));
        if (me.kills() > 0 || tag || game != null && game.kind() == Games.Kind.PVP) {
            out.add(new Fact(tag ? "hunter" : "kills", tag ? Type.count(me.kills(), "tag", "tags") : Type.count(me.kills(), "kill", "kills"), "kills"));
        }
        if (me.assists() > 0) out.add(new Fact("assists", Type.count(me.assists(), "assist", "assists"), ""));
        if (me.tasks() >= 0) out.add(new Fact("check", Type.count(me.tasks(), "task", "tasks"), ""));
        if (me.survived() >= 0 && me.rounds().isEmpty() && me.played() > 1) {
            out.add(new Fact("heart", "Survived " + me.survived() + " of " + me.played(), ""));
        }
        return out;
    }

    /** One line of facts; what does not fit any more is left out. Returns the width used. */
    private static int facts(GuiGraphics g, RecapData d, int room, float alpha) {
        int x = 0;
        for (Fact f : facts(d)) {
            Component text = Type.title(f.text);
            boolean best = !f.measure.isEmpty() && d.me().best().contains(f.measure);
            int w = 20 + Type.width(text) + (best ? Type.width(Type.title("New best")) + 18 : 0);
            if (x + w > room) break;
            Icon.large(g, f.icon, x, 0, alpha);
            Type.on(g, text, x + 20, 5, Ink.a(alpha, Ink.WHITE), Ink.NIGHT, Type.LEFT);
            if (best) newBest(g, x + 26 + Type.width(text), 1, alpha, false);
            x += w + 14;
        }
        return x;
    }

    private static final int DUEL = 11, PLACE = 24;

    /** Places in the rounds are places too; won duels are not. */
    private static List<String> rounds(RecapData d) {
        List<String> rounds = d.me().rounds();
        return d.covered() && !duels(rounds) ? List.of() : rounds;
    }

    private static boolean duels(List<String> rounds) {
        return rounds.stream().anyMatch(r -> r.length() == 1);
    }

    private static int roundsWidth(List<String> rounds) {
        return rounds.isEmpty() ? 0 : 14 + Type.width(roundsWord()) + 6 + rounds.size() * (duels(rounds) ? DUEL : PLACE);
    }

    private static Component roundsWord() {
        return Type.body("Rounds");
    }

    /** How each round went, in order: medals and places, or ticks and crosses. */
    private static void rounds(GuiGraphics g, List<String> rounds, int x, int room, float alpha) {
        if (rounds.isEmpty()) return;
        boolean duel = duels(rounds);
        int cell = duel ? DUEL : PLACE;
        Component word = roundsWord();
        if (x + Type.width(word) + 6 + rounds.size() * cell <= room) {
            Type.on(g, word, x, 5, Ink.a(alpha, Ink.quietOn(Ink.NIGHT)), Ink.NIGHT, Type.LEFT);
            x += Type.width(word) + 6;
        }
        // As many of the latest rounds as there is room for.
        int fits = Math.min(rounds.size(), Math.max(0, (room - x) / cell));
        for (int i = rounds.size() - fits; i < rounds.size(); i++, x += cell) {
            String r = rounds.get(i);
            int rgb = Ink.dark(Ink.NIGHT, 0.4f);
            if (duel) {
                Kit.cut(g, x, 2, 10, 12, 2, Kit.DIAGONAL, Ink.a(alpha, rgb), Ink.a(alpha, rgb));
                String icon = r.equals("W") ? "check" : r.equals("L") ? "cross" : r.equals("D") ? "ring" : null;
                if (icon != null) Icon.draw(g, icon, x + 0.5f, 3.5f, alpha);
            } else {
                Kit.cut(g, x, -1, 22, 18, 2, Kit.DIAGONAL, Ink.a(alpha, rgb), Ink.a(alpha, rgb));
                Icon.place(g, number(r), x + 3, 0, alpha, Ink.NIGHT);
            }
        }
    }

    private static int number(String place) {
        String digits = place.replaceAll("\\D", "");
        return digits.isEmpty() || digits.length() > 3 ? 0 : Integer.parseInt(digits);
    }

    // ---- your team, or everybody's best ----

    private static void team(GuiGraphics g, List<PlayerLine> team, int rgb, int x, float y, int room, float alpha, IntToDoubleFunction arrive, String id) {
        int w = Math.min(130, (room - 8) / 2);
        for (int i = 0; i < Math.min(4, team.size()); i++) {
            PlayerLine p = team.get(i);
            player(g, p, rgb, x + (i % 2) * (w + 6), y + (i / 2) * 18, w, alpha, (float) arrive.applyAsDouble(3 + i), i == 0 && team.size() > 1 && p.coins() > team.get(1).coins());
        }
    }

    private static void player(GuiGraphics g, PlayerLine p, int rgb, float x, float y, int w, float alpha, float in, boolean crown) {
        float a = alpha * in;
        g.pose().pushMatrix();
        g.pose().translate(x - slide(in), y);
        if (p.isMe()) Kit.strip(g, 6, -1, w - 4, 16, Ink.GOLD, a, 9);
        Kit.strip(g, 8, 0, w - 8, 14, rgb, a, 8);
        Heads.framed(g, p.id(), p.name(), 0, -2, 16, rgb, false, a);
        int ink = Ink.a(a, Ink.textOn(rgb));
        Component coins = Type.title(Type.number(p.coins()));
        Type.on(g, coins, w - 12, 4, ink, rgb, Type.RIGHT);
        Type.on(g, Type.fit(p.shownName(), Type.TITLE, w - 38 - Type.width(coins)), 22, 4, ink, rgb, Type.LEFT);
        // The best of the team wears the event's crown, a little over the edge of the frame.
        if (crown) Art.crisp(g, Icon.path("crown"), 4, -10, 16, 10, Ink.a(a, Ink.WHITE));
        g.pose().popMatrix();
    }

    private static void best(GuiGraphics g, RecapData d, Box b, float alpha, IntToDoubleFunction arrive) {
        int columns = b.w >= 260 ? 2 : 1, rows = 3;
        int shown = Math.min(columns * rows, d.players().size());
        float top = Math.round(b.y + (b.h - 28 - rows * 20) / 2f);
        RecapShow.heading(g, "Best players", b.x, top, b.w, alpha * (float) arrive.applyAsDouble(0));
        int w = (b.w - 14) / columns;
        for (int i = 0; i < shown; i++) {
            PlayerLine p = d.players().get(i);
            RecapData.TeamLine team = d.team(p.team());
            player(g, p, team == null ? Ink.ROYAL : team.rgb(), b.x + i / rows * (w + 12), top + 30 + i % rows * 20, w, alpha,
                    (float) arrive.applyAsDouble(i + 1), i == 0);
        }
    }
}
