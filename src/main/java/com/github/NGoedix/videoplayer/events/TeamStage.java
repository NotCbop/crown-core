package com.github.NGoedix.videoplayer.events;

import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.profile.Profiles;
import com.github.NGoedix.videoplayer.state.Teams;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import com.github.NGoedix.videoplayer.web.EventDetail;
import com.github.NGoedix.videoplayer.web.GameResult;
import com.github.NGoedix.videoplayer.web.PlayerResult;
import com.github.NGoedix.videoplayer.web.TeamResult;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.ToIntFunction;

/**
 * The teams of an event: the first three as a podium with their players standing on it, the others as strips as long as
 * their coins. A team keeps its piece whatever is shown, so another game or another evening makes the pieces travel.
 */
final class TeamStage {

    private static final int PLACE_ROOM = 20;

    /** One team's piece on its way between places. */
    private static final class Piece {
        final Motion.Glide x = new Motion.Glide(620f), y = new Motion.Glide(620f), w = new Motion.Glide(620f), h = new Motion.Glide(620f);
        final Motion.Glide step = new Motion.Glide(520f), coins = new Motion.Glide(700f);
        TeamResult team;
        int score, place, gap;
        long born;
        Box at;
        boolean onPodium;
    }

    private final Map<String, Piece> pieces = new HashMap<>();
    private final List<Piece> order = new ArrayList<>();
    private EventDetail detail;
    private String game = "", champion = "";
    private Box box = Box.NONE;
    private int head = 16;
    /** The strips are long enough for faces; the podium's blocks are all tall enough for their players' coins. */
    private boolean faces, listed;

    /** @param game a game id, or "" for the whole evening */
    void show(EventDetail detail, String game, Box box) {
        if (detail == this.detail && game.equals(this.game) && box.equals(this.box)) return;
        boolean moved = !box.equals(this.box);
        this.detail = detail;
        this.game = game;
        this.box = box;
        champion = detail.dodgebolt() == null || !game.isEmpty() ? "" : detail.dodgebolt().winner();
        rank();
        arrange();
        for (Piece p : order) settle(p, moved);
    }

    private void rank() {
        order.clear();
        GameResult result = game.isEmpty() ? null : detail.game(game);
        for (TeamResult t : detail.teams()) {
            Piece p = pieces.computeIfAbsent(t.teamId(), id -> new Piece());
            p.team = t;
            p.score = t.coins();
            p.place = t.place();
            if (!game.isEmpty()) {
                p.score = 0;
                p.place = 0;
                if (result != null) for (GameResult.TeamScore s : result.teams()) {
                    if (!s.teamId().equals(t.teamId())) continue;
                    p.score = s.coins();
                    p.place = s.place();
                }
            }
            order.add(p);
        }
        order.sort(Comparator.comparingInt((Piece p) -> -p.score));
        for (int i = 0; i < order.size(); i++) {
            Piece p = order.get(i);
            if (i == 0) p.gap = order.size() > 1 ? p.score - order.get(1).score : 0;
            else p.gap = order.get(i - 1).score - p.score;
        }
        pieces.values().removeIf(p -> !order.contains(p));
    }

    private void arrange() {
        int rest = Math.max(0, order.size() - 3);
        boolean beside = box.w() >= box.h() * 2.4f && rest > 0;
        if (box.h() < 100 || box.w() < 330 || order.size() < 3) {
            strips(0, box, order.size() > 5 && box.h() < order.size() * (box.w() < 330 ? 11 : 14) ? 2 : 1);
        } else if (beside) {
            int podium = Math.min(380, Math.round(box.w() * 0.55f));
            podium(new Box(box.x(), box.y(), podium, box.h()));
            strips(3, new Box(box.x() + podium + 12, box.y(), box.w() - podium - 12, box.h()), 1);
        } else {
            int pitch = Math.max(15, Math.min(22, Math.round(box.h() * 0.5f / Math.max(1, rest))));
            int podium = Math.min(230, box.h() - rest * pitch - (rest > 0 ? 9 : 0));
            podium(new Box(box.x(), box.y(), box.w(), podium));
            strips(3, new Box(box.x(), box.y() + podium + 9, box.w(), rest * pitch), 1);
        }
    }

    private void podium(Box b) {
        int w = Math.min(190, (b.w() - 4) / 3), left = b.x();
        head = b.h() >= 150 && w >= 118 ? 24 : 16;
        int top = head + 3 + (b.h() >= 96 ? 12 : 0), tall = b.h() - top;
        int second = Math.max(44, Math.round(tall * 0.80f)), third = Math.max(42, Math.round(tall * 0.64f));
        int[] heights = {tall, Math.min(tall, second), Math.min(tall, third)};
        listed = heights[2] >= 116;
        int[] column = {1, 0, 2};
        for (int i = 0; i < 3; i++) {
            Piece p = order.get(i);
            p.onPodium = true;
            p.at = new Box(left + column[i] * (w + 2), b.bottom() - heights[i], w, heights[i]);
        }
    }

    private void strips(int from, Box b, int columns) {
        int count = order.size() - from;
        if (count <= 0) return;
        int rows = (count + columns - 1) / columns, colW = (b.w() - (columns - 1) * 10) / columns;
        faces = colW >= 230;
        int pitch = Math.max(11, Math.min(22, b.h() / rows)), h = Math.min(18, pitch - 2);
        float best = Math.max(1, order.getFirst().score);
        int room = colW - PLACE_ROOM, need = 0;
        for (Piece p : order.subList(from, order.size())) {
            need = Math.max(need, Type.width(Type.title(p.team.name())) + Type.width(Type.title(Type.number(p.score))) + 40);
        }
        for (int i = 0; i < count; i++) {
            Piece p = order.get(from + i);
            p.onPodium = false;
            int w = Math.max(Math.min(room, need), Math.round(room * p.score / best));
            p.at = new Box(b.x() + i / rows * (colW + 10) + PLACE_ROOM, b.y() + i % rows * pitch, w, h);
        }
    }

    private void settle(Piece p, boolean moved) {
        boolean fresh = p.born == 0;
        if (fresh) p.born = Motion.now() + order.indexOf(p) * 45L;
        if (fresh || moved) {
            p.x.snap(p.at.x());
            p.y.snap(p.at.y());
            p.w.snap(p.at.w());
            p.h.snap(p.at.h());
            p.step.snap(p.onPodium ? 1f : 0f);
        }
        if (fresh) p.coins.snap(p.score * 0.6f);
    }

    /** Makes everything arrive again, for when the page comes back from another view. */
    void restart() {
        pieces.clear();
        detail = null;
    }

    /** @param pick called with a team's name when it is clicked */
    void paint(GuiGraphics g, Hits hits, Consumer<String> pick, float alpha, long now) {
        for (int i = order.size() - 1; i >= 0; i--) {
            Piece p = order.get(i);
            float in = Motion.out(Motion.progress(now, p.born, 0, 520)) * alpha;
            float x = p.x.to(p.at.x()), y = p.y.to(p.at.y());
            int w = Math.round(p.w.to(p.at.w())), h = Math.round(p.h.to(p.at.h()));
            float step = p.step.to(p.onPodium ? 1f : 0f);
            int coins = Hits.counted(p.coins, p.score);
            boolean over = hits.add(x, y, w, h, () -> pick.accept(p.team.name()), p.onPodium && listed ? null : () -> tip(p));
            g.pose().pushMatrix();
            g.pose().translate(x, y + (Motion.reduced() ? 0f : (1f - in) * 14f));
            if (step > 0.5f) block(g, p, w, h, coins, over, in);
            else strip(g, p, w, h, coins, over, in);
            g.pose().popMatrix();
            if (step > 0.02f) stand(g, p, hits, x, y, w, in * step);
        }
    }

    // ---- the podium ----

    private void block(GuiGraphics g, Piece p, int w, int h, int coins, boolean over, float alpha) {
        int rgb = over ? Ink.light(p.team.rgb(), 0.12f) : p.team.rgb();
        Kit.panel(g, 0, 0, w, h, rgb, alpha, 3, Kit.TOP, true);
        int text = Ink.a(alpha, Ink.textOn(rgb)), room = w - 32;
        Teams.emblem(g, p.team.teamId(), detail.event().theme(), 6, 6, 16, false, alpha);
        String name = p.team.name();
        int cut = name.lastIndexOf(' ');
        if (cut > 0) {
            Type.on(g, Type.fit(name.substring(0, cut), Type.TITLE, room), 26, 5, text, rgb, Type.LEFT);
            Type.on(g, Type.fit(name.substring(cut + 1), Type.TITLE, room), 26, 15, text, rgb, Type.LEFT);
        } else {
            Type.on(g, Type.fit(name, Type.TITLE, room), 26, 10, text, rgb, Type.LEFT);
        }
        if (h < 42) return;
        boolean medal = w >= 100;
        if (medal) Icon.place(g, p.place, 6, 26, alpha, rgb);
        boolean gold = p.place == 1 && Ink.luma(p.team.rgb()) < 0.65f;
        int scale = p == order.getFirst() && h >= 120 && w >= 140 ? 3 : 2, below = 33 + scale * 8;
        Type.big(g, Type.title(Type.number(coins)), medal ? 26 : 8, 27, scale, Ink.a(alpha, gold ? Ink.GOLD : Ink.CREAM), gold ? Ink.GOLD_OUTLINE : Ink.dark(rgb, 0.7f), Type.LEFT);
        Component gap = Type.body(gapText(p) + (p.gap == 0 ? "" : p == order.getFirst() ? " coins ahead" : " coins behind"));
        if (Type.width(gap) > w - 14) gap = Type.body(gapText(p) + (p.gap == 0 ? "" : p == order.getFirst() ? " ahead" : " behind"));
        if (h >= below + 13 && Type.width(gap) <= w - 12) Type.on(g, gap, 8, below, text, rgb, Type.LEFT);
        shares(g, p, w, h, below + 11, rgb, alpha);
    }

    private String gapText(Piece p) {
        if (p.gap == 0) return order.size() > 1 ? "Tied" : "";
        return Type.number(p.gap);
    }

    /** What each player brought in, at the foot of a block that is tall enough. */
    private void shares(GuiGraphics g, Piece p, int w, int h, int from, int rgb, float alpha) {
        List<PlayerResult> players = p.team.players();
        int n = Math.min(4, players.size()), y = h - 7 - n * 12, text = Ink.a(alpha, Ink.textOn(rgb));
        if (!listed || y < from) return;
        ToIntFunction<PlayerResult> score = score();
        for (int i = 0; i < n; i++) {
            PlayerResult r = players.get(i);
            Component coins = Type.title(Type.number(score.applyAsInt(r)));
            Type.on(g, Type.fit(StreamerMode.shown(r.name()), Type.TITLE, w - 22 - Type.width(coins)), 8, y + i * 12, text, rgb, Type.LEFT);
            Type.on(g, coins, w - 8, y + i * 12, text, rgb, Type.RIGHT);
        }
    }

    /** The team's players on top of its block, the champions with their crown. */
    private void stand(GuiGraphics g, Piece p, Hits hits, float x, float y, int w, float alpha) {
        List<PlayerResult> players = p.team.players();
        // A narrow step still carries the whole team, shoulder to shoulder.
        int n = Math.min(players.size(), 4 * Math.max(1, w / 90));
        int gap = n > 1 ? Math.min(4, Math.floorDiv(w - 4 - n * (head + 2), n - 1)) : 0;
        int total = n * (head + 2) + (n - 1) * gap;
        float hx = x + (w - total) / 2f, hy = y - head - 2;
        for (int i = 0; i < n; i++) {
            PlayerResult r = players.get(i);
            float px = hx + i * (head + 2 + gap);
            boolean over = hits.add(px, hy, head + 2, head + 2, () -> Profiles.open(r.uuid(), r.name()), () -> tip(r));
            g.pose().pushMatrix();
            g.pose().translate(px, hy - (over && !Motion.reduced() ? 2f : 0f));
            Heads.framed(g, r.uuid(), r.name(), 0, 0, head, p.team.rgb(), false, alpha);
            g.pose().popMatrix();
        }
        if (p.team.teamId().equals(champion)) Icon.sized(g, "crown_points", x + w / 2f - 8, hy - 14, 16, alpha);
    }

    // ---- the others ----

    private void strip(GuiGraphics g, Piece p, int w, int h, int coins, boolean over, float alpha) {
        int rgb = over ? Ink.light(p.team.rgb(), 0.12f) : p.team.rgb(), text = Ink.a(alpha, Ink.textOn(rgb)), ty = (h - 8) / 2;
        int emblem = h >= 16 ? 16 : 9;
        if (p.place > 0) Type.on(g, Type.title(Integer.toString(p.place)), -6, ty, Ink.a(alpha, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.RIGHT);
        Kit.strip(g, 0, 0, w, h, rgb, alpha, Math.min(8, h / 2 + 1));
        Teams.emblem(g, p.team.teamId(), detail.event().theme(), 2, (h - emblem) / 2f, emblem, false, alpha);
        Component number = Type.title(Type.number(coins));
        int numberAt = w - Math.min(8, h / 2 + 1) - 3, left = emblem + 6;
        Component name = Type.fit(p.team.name(), Type.TITLE, numberAt - Type.width(number) - left - 4);
        Type.on(g, name, left, ty, text, rgb, Type.LEFT);
        Type.on(g, number, numberAt, ty, text, rgb, Type.RIGHT);
        int heads = Math.min(4, p.team.players().size()), hx = numberAt - Type.width(number) - 8 - heads * 10;
        if (!faces || hx < left + Type.width(name) + 8) return;
        for (int i = 0; i < heads; i++) {
            PlayerResult r = p.team.players().get(i);
            Heads.draw(g, r.uuid(), r.name(), hx + i * 10, (h - 8) / 2f, 8, alpha);
        }
    }

    // ---- cards ----

    private ToIntFunction<PlayerResult> score() {
        return game.isEmpty() ? PlayerResult::coins : r -> r.perGame().getOrDefault(game, 0);
    }

    private Hits.Tip tip(Piece p) {
        ToIntFunction<PlayerResult> score = score();
        List<Hits.Line> lines = new ArrayList<>();
        p.team.players().stream().sorted(Comparator.comparingInt(score).reversed())
                .forEach(r -> lines.add(new Hits.Line(StreamerMode.shown(r.name()), Type.number(score.applyAsInt(r)))));
        if (order.size() > 1) lines.add(new Hits.Line(p == order.getFirst() ? "Ahead of 2nd by" : "Behind the next team by", Type.number(p.gap)));
        return new Hits.Tip(p.team.name(), p.team.rgb(), lines);
    }

    private Hits.Tip tip(PlayerResult r) {
        return new Hits.Tip(StreamerMode.shown(r.name()), Teams.look(r.team()).rgb(), List.of(new Hits.Line("Coins", Type.number(score().applyAsInt(r)))));
    }
}
