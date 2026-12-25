package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.hud.games.TgttosRace.Runner;
import com.github.NGoedix.videoplayer.hud.games.TgttosRace.Stage;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.moments.Moments;
import com.github.NGoedix.videoplayer.records.PersonalBests;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Games;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;

/** TGTTOSAWAF: the crossing itself, with everybody on their way to the chicken and the places filling up below. */
public final class TgttosHud extends GameHud {

    public TgttosHud() {
        super("tgttos");
    }

    /** Demo variant: you never get there. Chosen by a scene, used up when its demo begins. */
    private boolean missNext, missing;

    @Override
    public List<HudPiece> pieces() {
        Crossing crossing = new Crossing();
        Scenes.add("hud.tgttos.miss", "TGTTOSAWAF HUD, not across", () -> {
            missNext = true;
            Demo.start(game);
        });
        Scenes.add("hud.tgttos.watch", "TGTTOSAWAF HUD, without a team", () -> {
            Demo.start(game);
            Demo.roster().removeIf(m -> m.id.equals(CrownState.selfId()));
        });
        CrownState.listen(crossing);
        return List.of(crossing);
    }

    /**
     * A round of 26 seconds: waiting, everybody sets off, some fall back to the start, most arrive, round over. You
     * finish in the middle of the field.
     */
    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        if (t < 0.1f) {
            missing = missNext;
            missNext = false;
        }
        String[] maps = {"Las Vegas", "Chilli Con Carnage", "Boats", "Trainyard Tumble", "To The Dome!", "Badlands"};
        int round = (int) (t / 26f) % maps.length;
        float clock = t % 26f - 3f;
        boolean over = clock > 18f;
        List<String> ids = new ArrayList<>(players.keySet());
        float[] arrive = new float[ids.size()];
        for (int i = 0; i < arrive.length; i++) {
            arrive[i] = ids.get(i).equals(CrownState.selfId().toString()) ? (missing ? 24f : 10.4f) : 5f + 16f * random.nextFloat();
        }
        int next = 1;
        for (int i = 0; i < arrive.length; i++) {
            JsonObject p = players.getAsJsonObject(ids.get(i));
            if (arrive[i] <= Math.min(clock, 18f)) {
                int place = 1;
                for (float other : arrive) if (other < arrive[i]) place++;
                p.addProperty("n", place);
                p.addProperty("ms", (long) (arrive[i] * 3300f));
                next++;
            } else if (clock > 0f && !over) {
                boolean falls = i % 4 == 1;
                float way = falls && clock < arrive[i] * 0.45f ? clock / arrive[i] * 1.3f
                        : falls ? (clock - arrive[i] * 0.45f) / (arrive[i] * 0.55f) : clock / arrive[i];
                p.addProperty("x", Math.round(way * 20f));
            }
        }
        g.addProperty("r", round + 1);
        g.addProperty("rs", maps.length);
        g.addProperty("m", maps[round]);
        g.addProperty("s", clock < 0f ? 0 : over ? 2 : 1);
        g.addProperty("n", next);
        g.addProperty("w", next <= 10 ? 260 - next * 16 : Math.max(0, 102 - next * 2));
    }

    /** The panel: a gap between two chequered ledges, the finish order as a tape under it, and one plain line. */
    private final class Crossing extends Piece implements CrownState.Listener {

        private static final int W = 168, H = 85, TOP = 8;
        /** Where the runners' feet are, and the depth of the ledges. */
        private static final int GROUND = 46, LEDGE = 9;
        private static final int GAP_FROM = 42, GAP_TO = 120, START = 21;
        private static final int TAPE_X = 4, TAPE_Y = 61, TAPE_W = 160;
        private static final int FOOT = 72;
        /** Room a teammate's face keeps from the next one. */
        private static final int ELBOW = 11;

        private final TgttosRace race = new TgttosRace();
        private final int rgb = Games.of("tgttos").rgb();
        private final Motion.Glide pointer = new Motion.Glide(300f, 0f);
        private final Swap line = new Swap();
        private String title = "";
        private long titleAt;
        /** The round in which you beat your record. */
        private int bestRound;

        Crossing() {
            super("crossing", "The crossing");
        }

        @Override
        public int width() {
            return W;
        }

        @Override
        public int height() {
            return H;
        }

        /** On small or strongly scaled windows the panel reaches over the hotbar's end, so it stands on top of it. */
        @Override
        public int bottomMargin() {
            return clearOfHotbar();
        }

        @Override
        public void onClear() {
            race.clear();
        }

        @Override
        public void render(GuiGraphics g, float alpha, long now) {
            race.update(data(), now);
            Runner you = you();
            Kit.panel(g, 0, TOP, W, H - TOP, rgb, alpha);
            crossing(g, you, alpha, now);
            tape(g, you, alpha, now);
            standing(g, you, alpha, now);
            plate(g, alpha, now);
        }

        private Runner you() {
            UUID id = Spectate.subject();
            Runner r = race.runner(id);
            if (r != null || !CrownState.selfId().equals(id)) return r;
            CrownState.Player me = CrownState.me();
            return me == null ? null : race.runner(me.id());
        }

        // ---- things that happen once ----

        @Override
        public void onGame(GameData was, GameData now) {
            if (Demo.active() || !game.equals(was.id()) || !game.equals(now.id())) return;
            if (was.me().i("n", 0) == 0 && now.me().i("n", 0) > 0) arrived(now.all(), now.me().l("ms", 0));
            CrownState.Team mine = CrownState.myTeam();
            if (mine == null || CrownState.hideScores() || now.all().i("s", 0) != 1) return;
            if (was.team(mine.id()).i("f", 0) != 1 && now.team(mine.id()).i("f", 0) == 1) {
                Moments.show("round_win", mine.name() + " are all across", "The first full team to make it", mine);
            }
        }

        private void arrived(GameData.Bag all, long ms) {
            if (ms <= 0) return;
            String map = all.s("m", CrownState.event().map());
            String measure = "cross_" + map.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
            long old = PersonalBests.best(game, measure);
            bestRound = old > 0 && ms < old ? all.i("r", 0) : 0;
            PersonalBests.report(game, measure, "Fastest on " + map, ms, true);
        }

        // ---- the crossing ----

        private void crossing(GuiGraphics g, Runner you, float alpha, long now) {
            Draw.rect(g, 1, GROUND - 16, W - 2, 16 + LEDGE, Ink.a(0f, 0x1A0A05), Ink.a(alpha * 0.75f, 0x1A0A05));
            ledge(g, 1, GAP_FROM - 1, alpha);
            ledge(g, GAP_TO, W - 1 - GAP_TO, alpha);
            route(g, you, alpha);
            Draw.begin();
            for (Runner r : race.runners) if (you == null || !r.team.equals(you.team)) dot(g, r, alpha, now);
            Draw.end(g);
            Icon.sized(g, "chicken", 130, GROUND - 31, 32, alpha);
            if (you != null) {
                race.follow(you);
                float mine = wayX(you.way.to(you.target));
                List<Runner> mates = race.mates(you, 3);
                for (int i = 0; i < mates.size(); i++) mate(g, mates, i, you, mine, alpha, now);
                head(g, you, mine, true, alpha, now);
                if (you.home()) result(g, you, alpha, now);
            }
        }

        private void ledge(GuiGraphics g, int x, int w, float alpha) {
            Games.of(game).drawChecker(g, x, GROUND, w, LEDGE, 0f, alpha);
            g.fill(x, GROUND, x + w, GROUND + 1, Ink.a(alpha, Ink.light(rgb, 0.45f)));
            g.fill(x, GROUND + LEDGE - 1, x + w, GROUND + LEDGE, Ink.a(alpha, Ink.dark(rgb, 0.6f)));
        }

        /** Broken white line over the gap; the part behind you is gold. */
        private void route(GuiGraphics g, Runner you, float alpha) {
            float done = you == null ? 0f : wayX(you.way.get());
            Draw.begin();
            for (int x = GAP_FROM + 3; x + 5 <= GAP_TO; x += 9) {
                boolean behind = x + 3 < done;
                Draw.fill(g, x, GROUND, x + 5, GROUND + 1, behind ? Ink.a(alpha, Ink.GOLD) : Ink.a(alpha * 0.55f, Ink.WHITE));
            }
            Draw.end(g);
        }

        private void dot(GuiGraphics g, Runner r, float alpha, long now) {
            float seen = alpha * presence(r, now);
            if (seen <= 0.02f) return;
            race.follow(r);
            float x = wayX(r.way.to(r.target)) + r.column - 2.5f;
            g.pose().pushMatrix();
            g.pose().translate(x, GROUND - 6 - r.lane * 4);
            Draw.begin();
            Kit.rhombus(g, -1, -1, 7, Ink.a(seen, Ink.dark(r.rgb, 0.72f)));
            Kit.rhombus(g, 0, 0, 5, Ink.a(seen, r.rgb));
            Draw.end(g);
            g.pose().popMatrix();
        }

        /** A teammate stands next to whoever is already there instead of behind them. */
        private void mate(GuiGraphics g, List<Runner> mates, int index, Runner you, float mine, float alpha, long now) {
            Runner r = mates.get(index);
            race.follow(r);
            float x = wayX(r.way.to(r.target)), free = x;
            for (int step = 0; step <= 3 && crowded(free, mates, index, you, mine); step++) {
                float left = x - ELBOW * step, right = x + ELBOW * step;
                free = left >= 7f && !crowded(left, mates, index, you, mine) ? left : right;
            }
            r.stand = free;
            head(g, r, x + r.aside.to(free - x), false, alpha, now);
        }

        private boolean crowded(float x, List<Runner> mates, int index, Runner you, float mine) {
            if (!you.home() && Math.abs(x - mine) < ELBOW - 0.5f) return true;
            for (int i = 0; i < index; i++) {
                Runner other = mates.get(i);
                if (!other.home() && other.online && Math.abs(x - other.stand) < ELBOW - 0.5f) return true;
            }
            return false;
        }

        private void head(GuiGraphics g, Runner r, float middle, boolean main, float alpha, long now) {
            float seen = main && !r.home() ? alpha : alpha * presence(r, now), x = middle - 5f;
            if (seen <= 0.02f) return;
            g.pose().pushMatrix();
            g.pose().translate(x, GROUND - 10);
            if (main) {
                Kit.cut(g, -1, -1, 12, 12, 1, Kit.ALL, Ink.a(seen, Ink.GOLD_OUTLINE), Ink.a(seen, Ink.GOLD_OUTLINE));
                Kit.cut(g, 0, 0, 10, 10, 1, Kit.ALL, Ink.a(seen, Ink.GOLD), Ink.a(seen, Ink.GOLD));
                Heads.draw(g, r.id, r.name, 1, 1, 8, seen);
            } else {
                Heads.framed(g, r.id, r.name, 0, 0, 8, r.rgb, false, seen);
            }
            g.pose().popMatrix();
        }

        /** 1 on the way, fading once they have reached the chicken; who never got there stays behind, faint. */
        private float presence(Runner r, long now) {
            if (!r.home()) return !r.online ? 0f : race.stage == Stage.OVER ? 0.5f : 1f;
            return r.homeAt == 0 ? 0f : 1f - Motion.progress(now, r.homeAt, 350, 300);
        }

        private float wayX(float way) {
            return Motion.lerp(START, GAP_TO + 6f, way);
        }

        /** The one big thing once you are there: your place, with your time beside it. */
        private void result(GuiGraphics g, Runner you, float alpha, long now) {
            boolean secret = CrownState.hideScores();
            String shown = secret ? "Across" : Type.ordinal(you.place);
            float p = you.homeAt == 0 ? 1f : Motion.progress(now, you.homeAt, 450, 420);
            Component big = Type.title(shown);
            float y = 19f + Motion.slide(p, 5f);
            Type.big(g, big, 8, y, 2, Ink.a(alpha * p, Ink.GOLD), Ink.GOLD_OUTLINE, Type.LEFT);
            if (you.ms <= 0) return;
            Type.on(g, Type.title(seconds(you.ms)), 8 + Type.width(big) * 2 + 5, y + 8,
                    Ink.a(alpha * p, bestRound == race.round && you.id.equals(CrownState.selfId()) ? Ink.GOLD : Ink.CREAM), rgb, Type.LEFT);
        }

        // ---- the finish order ----

        /** One cell per runner, coloured by whoever took that place. Your team's cells stand taller. */
        private void tape(GuiGraphics g, Runner you, float alpha, long now) {
            int n = race.finish.length;
            if (n == 0) return;
            Draw.begin();
            Kit.cut(g, TAPE_X - 1, TAPE_Y - 1, cell(n, n) - TAPE_X + 1, 7, 1, Kit.ALL, Ink.a(alpha, Ink.dark(rgb, 0.62f)), Ink.a(alpha, Ink.dark(rgb, 0.62f)));
            for (int i = 0; i < n; i++) {
                int x = cell(i, n), w = cell(i + 1, n) - x - 1;
                Runner r = race.finish[i];
                if (r == null) {
                    Draw.fill(g, x, TAPE_Y, x + w, TAPE_Y + 5, Ink.a(alpha, Ink.dark(rgb, 0.34f)));
                    continue;
                }
                float p = r.homeAt == 0 ? 1f : Motion.progress(now, r.homeAt, 300, 320);
                boolean ours = you != null && r.team.equals(you.team);
                g.pose().pushMatrix();
                g.pose().translate(0f, -Motion.slide(p, 6f));
                int y = ours ? TAPE_Y - 2 : TAPE_Y;
                Draw.fill(g, x, y, x + w, TAPE_Y + 5, Ink.a(alpha * p, r.rgb));
                Draw.fill(g, x, y, x + w, y + 1, Ink.a(alpha * p, r == you ? Ink.GOLD : Ink.light(r.rgb, ours ? 0.8f : 0.4f)));
                g.pose().popMatrix();
            }
            Draw.end(g);
            if (race.stage != Stage.OVER && race.next <= n) pointer(g, n, alpha);
        }

        private void pointer(GuiGraphics g, int n, float alpha) {
            int x = cell(race.next - 1, n), w = cell(race.next, n) - x - 1;
            g.pose().pushMatrix();
            g.pose().translate(pointer.to(x + w / 2f), TAPE_Y - 5);
            Draw.poly(g, Ink.a(alpha, Ink.GOLD_OUTLINE), -4f, -1f, 4f, -1f, 0f, 5f);
            Draw.poly(g, Ink.a(alpha, Ink.GOLD), -2.5f, 0f, 2.5f, 0f, 0f, 3.5f);
            g.pose().popMatrix();
        }

        /** Whole pixels, so every cell is as wide as the next. */
        private int cell(int i, int n) {
            return TAPE_X + i * Math.max(2, Math.min(8, TAPE_W / n));
        }

        // ---- the bottom row ----

        /** One plain line: what the next place pays, who of your team is missing, or how it ended. */
        private void standing(GuiGraphics g, Runner you, float alpha, long now) {
            boolean across = you != null && you.home(), over = race.stage == Stage.OVER;
            boolean pays = !over && !across && you != null && race.reward > 0 && !CrownState.hideScores();
            String text = over || you == null ? race.home() + " of " + race.finish.length + (over ? " made it" : " across")
                    : across ? waitingFor(you)
                    : Type.ordinal(race.next) + (pays ? " place pays" : " place is next");
            // Only another sentence slides in; a number that moves on just changes.
            float p = line.to(over ? "over" : you == null ? "count" : across ? "team" : "next", now);
            Component c = Type.title(text);
            Type.on(g, c, 8, FOOT + Motion.slide(p, 3f), Ink.a(alpha * p, Ink.CREAM), rgb, Type.LEFT);
            if (pays) {
                int x = 8 + Type.width(c) + 5;
                Component coins = Type.title(Type.number(race.reward));
                Type.on(g, coins, x, FOOT + Motion.slide(p, 3f), Ink.a(alpha * p, Ink.GOLD), rgb, Type.LEFT);
                Icon.draw(g, "coin", x + Type.width(coins) + 2, FOOT - 1, alpha);
            }
            int rounds = Math.min(race.rounds, 6);
            Kit.pips(g, W - 7 - rounds * 8, FOOT, rounds, Math.min(race.round, 6), alpha, rgb);
        }

        private String waitingFor(Runner you) {
            int missing = 0;
            for (Runner r : race.runners) if (r.team.equals(you.team) && r.online && !r.home()) missing++;
            return missing == 0 ? "Your team is across" : Type.count(missing, "teammate", "teammates") + " to go";
        }

        private void plate(GuiGraphics g, float alpha, long now) {
            String name = race.map.isEmpty() ? Games.name(game) : race.map;
            if (!name.equals(title)) {
                title = name;
                titleAt = now;
            }
            float glint = Motion.progress(now, titleAt, 300, 700);
            String fitted = Type.fit(title, Type.TITLE, 104).getString();
            Kit.titlePlate(g, fitted, 6, 0, alpha, glint >= 1f || Motion.reduced() ? -1f : glint);
        }

        /** "42.3s": the server looks five times a second, so a second digit would be made up. */
        private static String seconds(long ms) {
            long tenths = ms / 100;
            return tenths < 600 ? tenths / 10 + "." + tenths % 10 + "s"
                    : tenths / 600 + ":" + String.format(Locale.ROOT, "%02d", tenths / 10 % 60);
        }
    }

    /** A text that slides in whenever it changes. */
    private static final class Swap {
        private String text = "";
        private long since;

        float to(String now, long at) {
            if (!now.equals(text)) {
                text = now;
                since = at;
            }
            return Motion.progress(at, since, 0, 240);
        }
    }
}
