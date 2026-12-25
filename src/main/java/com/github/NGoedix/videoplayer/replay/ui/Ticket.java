package com.github.NGoedix.videoplayer.replay.ui;

import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Actor;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.TeamInfo;
import com.github.NGoedix.videoplayer.replay.format.ReplayStore;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * One replay as an admission ticket: the game's checker and logo on the stub, which comes loose under the mouse; on
 * the other side of the perforation where and when it was, the teams in the order they finished, and your own place.
 */
final class Ticket {

    static final int HEIGHT = 46, SPACING = 54;
    private static final int NOTCH = 4;

    final ReplayStore.Entry entry;
    final ReplayHeader header;
    final Games.Game game;
    /** Where it is in the list; tickets glide there when the list changes. */
    final Motion.Glide place = new Motion.Glide(380f), column = new Motion.Glide(380f);
    private final Motion.Glide hover = new Motion.Glide(220f, 0f), star = new Motion.Glide(200f, 0f);
    private final List<TeamInfo> teams;
    private final String myTeam, when, length;
    boolean starred;
    /** Without the star and the bin, for a page that only shows which replay it is about. */
    boolean plain;

    private Actor found;
    private int fittedTo = -1;
    private Component headline, below;
    private boolean large;

    Ticket(ReplayStore.Entry entry) {
        this.entry = entry;
        header = entry.header();
        starred = header.starred;
        game = Games.of(header.game);
        teams = new ArrayList<>(header.teams);
        // The winner first, unless that is what must not be seen.
        if (!CrownState.hideScores()) teams.sort(Comparator.comparingInt((TeamInfo t) -> t.place() <= 0 ? 99 : t.place()));
        Actor self = header.self == null ? null : header.actor(header.self);
        myTeam = self == null ? "" : self.team();
        when = Words.when(header.startedAt);
        length = Words.time(header.seconds());
    }

    // ---- finding ----

    /** By a player, or by what it says on the ticket. A player who was found is shown on it. */
    boolean matches(String query) {
        String q = query.strip().toLowerCase(Locale.ROOT);
        Actor was = found;
        found = null;
        if (!q.isEmpty()) {
            for (Actor a : header.actors) if (found == null && a.name().toLowerCase(Locale.ROOT).startsWith(q)) found = a;
            for (Actor a : header.actors) if (found == null && a.name().toLowerCase(Locale.ROOT).contains(q)) found = a;
        }
        if (was != found) fittedTo = -1;
        return q.isEmpty() || found != null || has(header.map, q) || has(header.title, q) || has(header.gameName, q) || has(header.event, q);
    }

    private static boolean has(String text, String q) {
        return text.toLowerCase(Locale.ROOT).contains(q);
    }

    // ---- drawing ----

    static int stub(int w) {
        return w >= 420 ? 86 : 70;
    }

    /** @param on the mouse is on it; {@code part} is then what exactly, see {@link #part} */
    void draw(GuiGraphics g, int x, int y, int w, boolean on, String part, float a) {
        float h = hover.to(on ? 1f : 0f);
        int stub = stub(w), bx = x + stub, bw = w - stub;
        body(g, bx, y, bw, h, a);
        stub(g, x, y, stub, h, a);
        perforation(g, bx, y, a);
        actions(g, x + w, y, on, part, h, a);

        int right = x + w - 26;
        right -= place(g, right, y, a);
        boolean big = bw >= 330;
        int cell = big ? 16 : 11, heads = teams.isEmpty() ? 0 : ((teams.size() + 1) / 2) * (cell + 2) - 2;
        teams(g, right - heads, y + (HEIGHT - 2 * cell - 3) / 2, cell, a);
        if (heads > 0) right -= heads + 10;
        text(g, bx + 13, y, right - bx - 13, a);
    }

    private void body(GuiGraphics g, int x, int y, int w, float h, float a) {
        int rgb = Ink.mix(Ink.ROYAL, Ink.BRIGHT, 0.12f + h * 0.4f);
        Kit.panel(g, x, y, w, HEIGHT, rgb, a, NOTCH, Kit.ALL, true);
    }

    private void stub(GuiGraphics g, int x, int y, int w, float h, float a) {
        g.pose().pushMatrix();
        if (!Motion.reduced()) g.pose().translate(-3f * h, 0f);
        int shade = Ink.a(a * 0.26f, 0x050914), line = Ink.a(a, Ink.dark(game == null ? Ink.DEEP : game.rgb(), 0.72f));
        Kit.cut(g, x + 1, y + 2, w, HEIGHT, NOTCH + 1, Kit.ALL, shade, shade);
        Kit.cut(g, x, y, w, HEIGHT, NOTCH + 1, Kit.ALL, line, line);
        Pieces.checker(g, game, x + 1, y + 1, w - 2, HEIGHT - 2, NOTCH, Kit.ALL, 0f, a);
        if (game != null) game.drawLogo(g, x + 1, y + 1, w - 2, HEIGHT - 2, a);
        else Icon.sized(g, "film", x + w / 2f - 16, y + HEIGHT / 2f - 16, 32, a);
        g.pose().popMatrix();
    }

    private static void perforation(GuiGraphics g, int x, int y, float a) {
        for (int dy = NOTCH + 3; dy < HEIGHT - NOTCH - 3; dy += 4) g.fill(x - 1, y + dy, x + 1, y + dy + 2, Ink.a(a, 0x0E2F7C));
    }

    private void text(GuiGraphics g, int x, int y, int room, float a) {
        if (room != fittedTo) {
            fittedTo = room;
            String name = !header.title.isBlank() ? header.title : !header.map.isBlank() ? header.map : header.shownTitle();
            large = Type.width(Type.title(name)) * 2 <= room;
            headline = Type.fit(name, Type.TITLE, room);
            below = found != null ? Type.fit(StreamerMode.shown(found.name()) + " played", FontDescription.DEFAULT, room - 12) : event(room);
        }
        int quiet = Ink.a(a, Ink.quietOn(Ink.ROYAL));
        Type.draw(g, headline, x, y + (large ? 3 : 9), large ? 2f : 1f, Ink.a(a, Ink.WHITE), Ink.shadowOn(Ink.ROYAL), Type.LEFT);
        Component time = Type.body(when);
        int w = Type.width(time);
        boolean both = w + 40 <= room;
        Type.on(g, both ? time : Type.fit(when, FontDescription.DEFAULT, room), x, y + 23, Ink.a(a, Ink.CREAM), Ink.ROYAL, Type.LEFT);
        if (both) {
            Icon.draw(g, "clock", x + w + 7, y + 22, a);
            Type.on(g, Type.body(length), x + w + 19, y + 23, quiet, Ink.ROYAL, Type.LEFT);
        }
        if (found != null) Heads.draw(g, found.id(), found.name(), x, y + 34, 8, a);
        Type.on(g, below, x + (found == null ? 0 : 12), y + 34, found == null ? quiet : Ink.a(a, Ink.GOLD_LIGHT), Ink.ROYAL, Type.LEFT);
    }

    /** The event and which game it was, or as much of that as there is room for. */
    private Component event(int room) {
        String whole = Words.event(header);
        if (Type.width(Type.body(whole)) <= room || header.event.isBlank() || header.number <= 0) return Type.fit(whole, FontDescription.DEFAULT, room);
        String shorter = header.event + ", game " + header.number;
        return Type.fit(Type.width(Type.body(shorter)) <= room ? shorter : header.event, FontDescription.DEFAULT, room);
    }

    /** Two rows of five in the order they finished; yours stands on gold. */
    private void teams(GuiGraphics g, int x, int y, int cell, float a) {
        int columns = (teams.size() + 1) / 2;
        for (int i = 0; i < teams.size(); i++) {
            TeamInfo t = teams.get(i);
            int cx = x + i % columns * (cell + 2), cy = y + i / columns * (cell + 3);
            Teams.emblem(g, t.id(), "", cx, cy, cell, false, a);
            if (t.id().equals(myTeam)) g.fill(cx + 1, cy + cell + 1, cx + cell - 1, cy + cell + 2, Ink.a(a, Ink.GOLD));
        }
    }

    /** Your place, the one big thing on the ticket. Returns the room it took. */
    private int place(GuiGraphics g, int right, int y, float a) {
        if (header.myPlace <= 0 || CrownState.hideScores()) return 6;
        String place = Type.ordinal(header.myPlace);
        // Gold is for the games you won.
        boolean won = header.myPlace == 1;
        Type.big(g, Type.title(place), right - 4, y + 15, 2, Ink.a(a, won ? Ink.GOLD : Ink.CREAM), won ? Ink.GOLD_OUTLINE : Ink.dark(Ink.ROYAL, 0.6f), Type.RIGHT);
        return Type.width(Type.title("10th")) * 2 + 12;
    }

    private void actions(GuiGraphics g, int right, int y, boolean on, String part, float h, float a) {
        if (plain) return;
        float lit = star.to(starred ? 1f : 0f);
        boolean overStar = on && "star".equals(part), overTrash = on && "trash".equals(part);
        Art.crisp(g, Icon.path("star"), right - 21, y + 5 - (overStar ? 1 : 0), 16, 16f, Ink.a(a * Motion.lerp(overStar ? 0.85f : 0.35f + 0.25f * h, 1f, lit), Ink.WHITE));
        Art.crisp(g, Icon.path("trash"), right - 21, y + 25 - (overTrash ? 1 : 0), 16, 16f, Ink.a(a * (overTrash ? 1f : 0.4f + 0.3f * h), Ink.WHITE));
    }

    /** What the mouse is on: "star", "trash" or "watch". */
    static String part(int w, double x, double y) {
        if (x < w - 25) return "watch";
        return y < HEIGHT / 2.0 ? "star" : "trash";
    }
}
