package com.github.NGoedix.videoplayer.events;

import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.Scroll;
import com.github.NGoedix.videoplayer.profile.Profiles;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import com.github.NGoedix.videoplayer.web.EventDetail;
import com.github.NGoedix.videoplayer.web.GameResult;
import com.github.NGoedix.videoplayer.web.PlayerResult;
import com.github.NGoedix.videoplayer.web.TeamResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Everyone who played, best first. Rows glide to their new place when another game or a search is chosen. */
final class PlayerBoard {

    private static final int PITCH = 19;
    private static final int STRIP = 15;

    private static final class Row {
        final Motion.Glide y = new Motion.Glide(560f), seen = new Motion.Glide(300f, 0f), coins = new Motion.Glide(600f);
        PlayerResult player;
        String team = "";
        int score, place, at;
        boolean wanted;
    }

    private final Scroll scroll = new Scroll();
    private final Map<String, Row> rows = new HashMap<>();
    private final List<Row> order = new ArrayList<>();
    private EventDetail detail;
    private String game = "", search = "";
    private int shown;

    void show(EventDetail detail, String game, String search) {
        if (detail == this.detail && game.equals(this.game) && search.equals(this.search)) return;
        if (detail != this.detail || !search.equals(this.search)) scroll.toTop();
        this.detail = detail;
        this.game = game;
        this.search = search;
        rank();
        String wanted = search.trim().toLowerCase(Locale.ROOT);
        shown = 0;
        for (Row r : order) {
            r.wanted = wanted.isEmpty() || r.player.name().toLowerCase(Locale.ROOT).contains(wanted) || r.team.toLowerCase(Locale.ROOT).contains(wanted);
            if (r.wanted) r.at = shown++ * PITCH;
        }
    }

    private void rank() {
        order.clear();
        GameResult result = game.isEmpty() ? null : detail.game(game);
        Map<String, GameResult.PlayerScore> scores = new HashMap<>();
        if (result != null) for (GameResult.PlayerScore s : result.players()) scores.put(s.playerId(), s);
        for (PlayerResult p : detail.players()) {
            Row r = rows.computeIfAbsent(p.playerId(), id -> new Row());
            r.player = p;
            TeamResult team = detail.team(p.team());
            r.team = team == null ? "" : team.name();
            GameResult.PlayerScore s = scores.get(p.playerId());
            r.score = game.isEmpty() ? p.coins() : s == null ? 0 : s.coins();
            r.place = game.isEmpty() ? p.place() : s == null ? 0 : s.place();
            order.add(r);
        }
        order.sort(Comparator.comparingInt((Row r) -> -r.score));
        rows.values().removeIf(r -> !order.contains(r));
    }

    void paint(GuiGraphics g, Box b, Hits hits, float alpha) {
        if (shown == 0) {
            String why = search.isBlank() ? "No players on record." : "Nobody here matches \"" + search.trim() + "\".";
            Type.paragraph(g, Type.body(why), b.x() + 4, b.y() + 8, b.w() - 8, Ink.a(alpha, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, 2);
        }
        float offset = scroll.begin(g, b.x(), b.y(), b.w(), b.h(), shown * PITCH + 1);
        UUID me = Minecraft.getInstance().getUser().getProfileId();
        for (int i = order.size() - 1; i >= 0; i--) {
            Row r = order.get(i);
            float y = r.y.to(r.at), seen = r.seen.to(r.wanted ? 1f : 0f) * alpha;
            int coins = Hits.counted(r.coins, r.score);
            if (seen < 0.02f || y - offset > b.h() || y + PITCH < offset) continue;
            boolean over = r.wanted && hits.within(b, b.x(), b.y() + y - offset, b.w(), PITCH, () -> Profiles.open(r.player.uuid(), r.player.name()), () -> tip(r));
            // A layer of its own: Minecraft compares every element with those already in the layer.
            g.nextStratum();
            g.pose().pushMatrix();
            g.pose().translate(b.x(), b.y() + y);
            boolean fights = game.isEmpty() && detail.event().tracksKills();
            paintRow(g, r.player.uuid(), r.player.name(), r.player.team(), r.place, coins, fights ? r.player : null, b.w(), over, r.player.uuid() != null && r.player.uuid().equals(me), seen);
            g.pose().popMatrix();
        }
        scroll.end(g, alpha);
    }

    /** @param fights the player whose kills and deaths go in front of the coins, or null */
    static void paintRow(GuiGraphics g, UUID uuid, String name, String team, int place, int coins, PlayerResult fights, int w, boolean over, boolean me, float alpha) {
        int rgb = Teams.look(team).rgb();
        if (over) rgb = Ink.light(rgb, 0.12f);
        int text = Ink.a(alpha, Ink.textOn(rgb));
        if (place > 0) Type.on(g, Type.title(Integer.toString(place)), 18, 5, Ink.a(alpha, place <= 3 ? Ink.GOLD : Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.RIGHT);
        if (me) Kit.strip(g, 30, 0, w - 29, STRIP + 2, Ink.GOLD, alpha, 9);
        Kit.strip(g, 30, 1, w - 31, STRIP, rgb, alpha, 8);
        Heads.draw(g, uuid, name, 22 + (over ? 1 : 0), 1, 16, alpha);
        int right = w - 13;
        if (w >= 170) {
            Icon.draw(g, "coin", right - 8, 4, alpha);
            right -= 11;
        }
        Type.on(g, Type.title(Type.number(coins)), right, 5, text, rgb, Type.RIGHT);
        right -= 34;
        if (fights != null && w >= 190) {
            right = stat(g, "skull", fights.deaths(), right, text, rgb, alpha) - 5;
            right = stat(g, "kills", fights.kills(), right, text, rgb, alpha) - 5;
        }
        Type.on(g, Type.fit(StreamerMode.shown(name), Type.TITLE, right - 43), 43, 5, text, rgb, Type.LEFT);
    }

    private static int stat(GuiGraphics g, String icon, int n, int right, int text, int rgb, float alpha) {
        Type.on(g, Type.title(Integer.toString(n)), right, 5, text, rgb, Type.RIGHT);
        Icon.draw(g, icon, right - 23, 4, alpha);
        return right - 23;
    }

    private Hits.Tip tip(Row r) {
        PlayerResult p = r.player;
        List<Hits.Line> lines = new ArrayList<>();
        if (!r.team.isEmpty()) lines.add(new Hits.Line(r.team, ""));
        String best = null;
        for (Map.Entry<String, Integer> e : p.perGame().entrySet()) if (best == null || e.getValue() > p.perGame().get(best)) best = e.getKey();
        if (best != null) lines.add(new Hits.Line("Best in " + Games.name(best), Type.number(p.perGame().get(best))));
        if (!game.isEmpty()) lines.add(new Hits.Line("Whole event", Type.number(p.coins())));
        else if (detail.event().tracksKills()) lines.add(new Hits.Line(Type.count(p.kills(), "kill", "kills") + ", " + Type.count(p.deaths(), "death", "deaths"), ""));
        return new Hits.Tip(StreamerMode.shown(p.name()), Teams.look(p.team()).rgb(), lines);
    }

    Scroll scroll() {
        return scroll;
    }
}
