package com.github.NGoedix.videoplayer.ready;

import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The foot of the ready check: your team in its own colour with everybody's answer, and beside it the event as a row
 * of games, played, next and still to come. Only there when the page has room for it.
 */
final class Lineup {

    private static final int GAP = 10, PAD = 10, HEAD = 30;
    /** The event half needs this much for eight games and its sentence. */
    private static final int NEXT_MIN = 236;
    private static final int SLOT = 20, BIG_SLOT = 36;

    private Lineup() {}

    /** Big faces in a wide window, small ones in a narrow one. */
    private static int face(int width) {
        return width >= 800 ? 32 : 24;
    }

    /** @param flat the four of you in one row instead of two */
    static int height(int width, boolean flat) {
        int count = members().size(), rows = flat || count == 1 || count == 2 ? 1 : 2;
        return HEAD + rows * (face(width) + 8) + 4;
    }

    /** One row of four needs the whole width of a big window. */
    static boolean flatFits(int width) {
        return width >= 1000;
    }

    static boolean known() {
        return CrownState.known() && (CrownState.myTeam() != null || CrownState.event().of() > 0);
    }

    private static List<CrownState.Player> members() {
        CrownState.Team team = CrownState.myTeam();
        return team == null ? List.of() : team.players();
    }

    /**
     * @param answers who has told the staff what, empty while nobody asked
     * @param own     your own result, null while it is still being looked at
     */
    static void draw(GuiGraphics g, int x, int y, int width, int height, boolean flat, Map<UUID, Boolean> answers, Boolean own, float alpha) {
        CrownState.Team team = CrownState.myTeam();
        boolean event = CrownState.event().of() > 0;
        int next = !event ? 0 : team == null ? width : Math.max(NEXT_MIN, Math.round(width * (flat ? 0.3f : 0.42f)));
        if (team != null) team(g, team, x, y, width - next - (event ? GAP : 0), height, flat, answers, own, alpha);
        if (event) event(g, x + width - next, y, next, height, alpha);
    }

    // ---- your team ----

    private static void team(GuiGraphics g, CrownState.Team team, int x, int y, int w, int h, boolean flat,
                             Map<UUID, Boolean> answers, Boolean own, float alpha) {
        // A little darker than the flag, so that white lettering reads on orange, lime and aqua as well.
        int rgb = Ink.luma(team.rgb()) > 0.74f ? team.rgb() : Ink.dark(team.rgb(), 0.18f);
        int ink = Ink.a(alpha, Ink.textOn(rgb)), quiet = Ink.a(alpha, quiet(rgb));
        Kit.panel(g, x, y, w, h, rgb, alpha);
        Teams.emblem(g, team, x + PAD - 2, y - 8, 32, false, alpha);
        Component name = Type.title(team.name());
        int scale = w >= 420 ? 2 : 1;
        Type.draw(g, name, x + PAD + 38, y + (scale == 2 ? 7 : 11), scale, ink,
                Ink.luma(rgb) > 0.74f ? Ink.light(rgb, 0.45f) : Ink.shadowOn(rgb), Type.LEFT);
        List<CrownState.Player> members = team.players();
        if (!answers.isEmpty()) {
            int ready = 0;
            for (CrownState.Player p : members) if (Boolean.TRUE.equals(answer(p, answers, own))) ready++;
            Type.on(g, Type.title(ready + " of " + members.size() + " ready"), x + w - PAD, y + 11, ink, rgb, Type.RIGHT);
        }
        int columns = flat ? Math.max(4, members.size()) : 2, face = face(w * 2), cell = (w - 2 * PAD) / columns;
        for (int i = 0; i < members.size(); i++) {
            int cx = x + PAD + i % columns * cell, cy = y + HEAD + i / columns * (face + 8);
            if (cy + face > y + h) break;
            member(g, members.get(i), cx, cy, face, cell, rgb, ink, quiet, answers, own, alpha);
        }
    }

    private static void member(GuiGraphics g, CrownState.Player p, int x, int y, int face, int cell, int rgb, int ink, int quiet,
                               Map<UUID, Boolean> answers, Boolean own, float alpha) {
        Boolean answer = answer(p, answers, own);
        boolean here = p.status() != CrownState.Status.OFFLINE;
        Heads.framed(g, p.id(), p.name(), x, y, face, rgb, false, here ? alpha : alpha * 0.55f);
        String mark = answer != null ? answer ? "check" : "warning_red" : here && !answers.isEmpty() ? "clock" : null;
        if (mark != null) Icon.draw(g, mark, x + face - 5, y + face - 6, alpha);
        String word = answer != null ? answer ? "Ready" : "Not ready yet" : !here ? "Not here yet" : answers.isEmpty() ? "Online" : "No answer yet";
        int tx = x + face + 9, ty = y + face / 2 - 9;
        Type.on(g, Type.fit(p.shownName(), Type.TITLE, cell - face - 12), tx, ty, ink, rgb, Type.LEFT);
        Type.on(g, Type.body(word), tx, ty + 11, quiet, rgb, Type.LEFT);
    }

    /** What this player's check said; your own is known before the server passes it on. */
    private static Boolean answer(CrownState.Player p, Map<UUID, Boolean> answers, Boolean own) {
        return p.isMe() && own != null ? own : answers.get(p.id());
    }

    private static int quiet(int surface) {
        return Ink.luma(surface) > 0.74f ? Ink.mix(Ink.GOLD_OUTLINE, surface, 0.2f) : Ink.light(surface, 0.82f);
    }

    // ---- what comes next ----

    private static void event(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        CrownState.Event event = CrownState.event();
        Kit.panel(g, x, y, w, h, Ink.NIGHT, alpha);
        int quiet = Ink.a(alpha, Ink.quietOn(Ink.NIGHT)), white = Ink.a(alpha, Ink.WHITE);
        boolean big = w >= 340 && h >= HEAD + BIG_SLOT + 40;
        int slot = big ? BIG_SLOT : SLOT, under = y + HEAD + slot, bottom = y + h - 17;
        Type.draw(g, Type.title(headline(event)), x + PAD, y + (big ? 8 : 11), big ? 2 : 1, white, Ink.shadowOn(Ink.NIGHT), Type.LEFT);
        slots(g, event, x + PAD, y + HEAD, w - 2 * PAD, slot, alpha);
        CrownState.Timer timer = CrownState.timer();
        String label = timer.label().replaceAll("[: ]+$", "");
        if (!event.phase().inGame() && timer.shown() && label.endsWith(" in") && bottom - under >= 14) {
            if (big) Type.on(g, Type.body(sentence(event)), x + PAD, under + 7, quiet, Ink.NIGHT, Type.LEFT);
            Component before = Type.title(label);
            Type.on(g, before, x + PAD, bottom, quiet, Ink.NIGHT, Type.LEFT);
            Type.big(g, Type.title(Type.clock(timer.left())), x + PAD + Type.width(before) + 8, bottom - 6, 2, white, Ink.INK, Type.LEFT);
        } else if (bottom - under >= 4) {
            Type.on(g, Type.body(sentence(event)), x + PAD, big ? under + 9 : bottom, quiet, Ink.NIGHT, Type.LEFT);
        }
    }

    private static boolean finale(CrownState.Event event) {
        return event.phase() == CrownState.Phase.DODGEBOLT || event.played().size() >= event.of();
    }

    private static String headline(CrownState.Event event) {
        if (event.phase() == CrownState.Phase.FINISHED) return "The event is over";
        if (event.phase().inGame()) return finale(event) ? "The final is on" : "Game " + event.num() + " of " + event.of() + " is on";
        return finale(event) ? "The final is next" : "Game " + Math.max(1, event.num()) + " of " + event.of() + " is next";
    }

    private static String sentence(CrownState.Event event) {
        if (event.phase() == CrownState.Phase.FINISHED) return "Thanks for playing.";
        if (event.phase().inGame()) return Games.name(event.game());
        return finale(event) ? "The best two teams play Dodgebolt." : "You vote for it in the Decision Dome.";
    }

    /** A game's own icon once it was played, on gold while it is, a number while it is still open. */
    private static void slots(GuiGraphics g, CrownState.Event event, int x, int y, int w, int slot, float alpha) {
        int count = event.of(), step = Math.min(slot + 14, (w - slot) / Math.max(1, count - 1)), icon = slot - 4;
        int letters = slot == BIG_SLOT ? 2 : 1, ty = y + slot / 2 - 4 * letters;
        for (int i = 0; i < count; i++) {
            int sx = x + i * step;
            boolean on = event.phase().inGame() && i == event.num() - 1;
            Games.Game game = i < event.played().size() ? Games.of(event.played().get(i)) : on ? event.gameInfo() : null;
            if (game != null && on) Kit.plate(g, sx, y, slot, slot, alpha, Kit.DIAGONAL, -1f);
            if (game != null) {
                game.drawIcon(g, sx + 2, y + 2, icon, alpha);
            } else if (i == event.num() - 1 && !finale(event)) {
                Kit.plate(g, sx, y, slot, slot, alpha, Kit.DIAGONAL, -1f);
                Type.draw(g, Type.title(String.valueOf(i + 1)), sx + slot / 2f + 0.5f, ty, letters, Ink.a(alpha, Ink.GOLD_OUTLINE), Ink.GOLD_LIGHT, Type.CENTER);
            } else {
                Kit.well(g, sx, y, slot, slot, Ink.ROYAL, alpha);
                Type.draw(g, Type.title(String.valueOf(i + 1)), sx + slot / 2f + 0.5f, ty, letters, Ink.a(alpha, Ink.quietOn(Ink.ROYAL)), Ink.shadowOn(Ink.DEEP), Type.CENTER);
            }
        }
    }
}
