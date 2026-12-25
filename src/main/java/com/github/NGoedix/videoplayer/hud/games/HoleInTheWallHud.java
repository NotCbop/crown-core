package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.records.PersonalBests;
import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Games;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.FontDescription;

import java.util.List;
import java.util.Random;

/**
 * Hole in the Wall: the platform with everybody on it and the walls coming over it ({@link HoleInTheWallStage}), how
 * fast they are, and the walls you have survived, laid as a row of bricks towards your best.
 */
public final class HoleInTheWallHud extends GameHud {

    private static final String BEST = "walls";
    /** The slime green of the game's icon. */
    static final int GREEN = 0x27B43C;
    /** What the walls are like at each speed step. */
    private static final String[] PACE = {"Slow walls", "Faster walls", "Fast walls", "Very fast walls", "Walls at full speed"};

    public HoleInTheWallHud() {
        super("hitw");
    }

    @Override
    public List<HudPiece> pieces() {
        Platform platform = new Platform();
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onGame(GameData was, GameData now) {
                if (game.equals(now.id())) handIn(was.me(), now.me());
            }

            @Override
            public void onClear() {
                platform.fresh = true;
            }
        });
        return List.of(platform);
    }

    /** Your count is final the moment the server sends it for you. */
    private static void handIn(GameData.Bag was, GameData.Bag now) {
        int walls = now.i("w", 0);
        if (Demo.active() || walls <= 0 || was.i("w", -1) == walls) return;
        PersonalBests.report("hitw", BEST, "Walls survived in a round", walls, false);
    }

    private final class Platform extends Piece {

        private static final int W = 170, H = 95, TOP = 5;
        private static final int SURFACE = 0x321560;
        private static final int STAGE_Y = 6, YOU_Y = 73;
        private static final int STEPS = 5;

        private final HoleInTheWallStage stage = new HoleInTheWallStage();
        private final Motion.Glide speed = new Motion.Glide(700f, 0f);
        private final Swap headline = new Swap();
        private final Swap count = new Swap();
        private final Swap caption = new Swap();
        private GameData seen;
        private boolean wasLive;
        /** What comes next has nothing to do with what was shown last: another server, or the end of a demo. */
        private boolean fresh = true;
        /** Your best before this round, so that passing it stays visible. */
        private long target = -1;
        private int laid;
        private long laidAt;

        private Platform() {
            super("platform", "Walls and platform");
        }

        @Override
        public int width() {
            return W;
        }

        @Override
        public int height() {
            return H;
        }

        /** On small or strongly scaled screens there is no room beside the hotbar, so the panel sits above the food bar. */
        @Override
        public int bottomMargin() {
            return clearOfHotbar();
        }

        @Override
        public void render(GuiGraphics g, float alpha, long now) {
            // On the way out the game's data is already gone: the last picture stays for the exit.
            boolean gone = seen != null && !game.equals(data().id());
            GameData data = gone ? seen : data();
            GameData.Bag all = data.all();
            boolean live = gone ? wasLive : CrownState.phase() == CrownState.Phase.LIVE;
            if (data != seen || live != wasLive) follow(data, all, live, now);
            CrownState.Player subject = CrownState.player(Spectate.subject());
            stage.teams(now, subject == null ? "" : subject.team());

            Kit.panel(g, 0, TOP, W, H - TOP - 2, SURFACE, alpha);
            Games.of(game).drawIcon(g, 4, 0, 16, alpha);
            headline(g, all, live, alpha, now);
            steps(g, live ? all.i("v", 0) : 0, alpha);
            Draw.clip(g, 1, 0, W - 2, H - 3);
            g.pose().pushMatrix();
            g.pose().translate(0f, STAGE_Y);
            stage.draw(g, W / 2f, alpha, now);
            g.pose().popMatrix();
            Draw.unclip(g);
            if (subject == null) crowd(g, live, alpha, now);
            else you(g, subject, data.player(subject.id()), all, live, alpha, now);
        }

        /** New data: hand the changes to the stage, and start over when a new round begins. */
        private void follow(GameData data, GameData.Bag all, boolean live, long now) {
            if (fresh || live && !wasLive || all.i("in", 0) < seen.all().i("in", 0)) {
                fresh = false;
                stage.reset(now);
                target = Demo.active() ? 12 : PersonalBests.best(game, BEST);
                laid = 0;
            }
            stage.walls(all.i("in", 0), all.i("w", 0), all.f("ms", 6000f), now);
            if (!live && wasLive) stage.clearWalls(now);
            stage.floor(all.i("shs", 2), live ? all.i("sh", 0) : 0, live && all.b("fl", false), now);
            wasLive = live;
            seen = data;
        }

        // ---- top: what the round is like ----

        private void headline(GuiGraphics g, GameData.Bag all, boolean live, float alpha, long now) {
            String key, text;
            int argb = Ink.CREAM;
            if (!live) {
                CrownState.Event e = CrownState.event();
                key = "round";
                text = e.rounds() > 0 ? "Round " + Math.max(1, e.round()) + " of " + e.rounds() : "Get ready";
            } else if (all.b("fl", false)) {
                key = "falling";
                text = "The floor is falling";
                argb = Ink.WARN;
            } else {
                key = text = PACE[Math.max(0, Math.min(PACE.length - 1, all.i("v", 0)))];
            }
            float p = headline.enter(key, now);
            Type.on(g, Type.body(text), 24, TOP + 5 + Motion.slide(p, 5f), Ink.a(alpha * (0.3f + 0.7f * p), argb), SURFACE, Type.LEFT);
        }

        /** Wall speed as a staircase: one step more each time they get faster. */
        private void steps(GuiGraphics g, int level, float alpha) {
            float lit = speed.to(level + 1f);
            Draw.begin();
            for (int i = 0; i < STEPS; i++) {
                int h = 3 + i * 2, x = W - 8 - (STEPS - i) * 5, y = TOP + 16 - h;
                float on = Ink.clamp01(lit - i);
                Draw.rect(g, x, y, 5, h, Ink.a(alpha, Ink.dark(SURFACE, 0.55f)));
                int rgb = Ink.mix(Ink.GOLD, Ink.BAD, i / (float) (STEPS - 1));
                Draw.rect(g, x, y + h * (1f - on), 5, h * on, Ink.a(alpha, rgb));
                if (on > 0.99f) Draw.rect(g, x, y, 5, 1, Ink.a(alpha, Ink.light(rgb, 0.5f)));
            }
            Draw.end(g);
        }

        // ---- bottom: you ----

        private void you(GuiGraphics g, CrownState.Player subject, GameData.Bag own, GameData.Bag all, boolean live, float alpha, long now) {
            boolean over = own.has("w");
            int walls = over ? own.i("w", 0) : live ? all.i("w", 0) : 0;
            boolean self = subject.id().equals(CrownState.selfId());
            int x = number(g, walls, alpha, now);

            Type.on(g, Type.body(walls == 1 ? "wall" : "walls"), x, YOU_Y, Ink.a(alpha, Ink.CREAM), SURFACE, Type.LEFT);
            boolean beaten = self && target > 0 && walls > target;
            String text = !self ? subject.shownName()
                    : beaten ? "New best"
                    : over ? "Lasted " + Type.clock(own.l("t", 0))
                    : target > 0 ? "Your best is " + target : "";
            caption(g, text, x + 34, beaten ? Ink.GOLD : Ink.quietOn(SURFACE), alpha, now);
            bricks(g, x, walls, self ? (int) target : -1, alpha, now);
        }

        /** Spectators and staff see how the whole field is doing instead. */
        private void crowd(GuiGraphics g, boolean live, float alpha, long now) {
            int left = 0, all = 0;
            for (CrownState.Player p : CrownState.players().values()) {
                all++;
                if (p.status() == CrownState.Status.ALIVE) left++;
            }
            int x = number(g, left, alpha, now);
            String word = (left == 1 ? "player" : "players") + (live ? " left" : "");
            Type.on(g, Type.body(word), x, YOU_Y, Ink.a(alpha, Ink.CREAM), SURFACE, Type.LEFT);
            Kit.gauge(g, x, YOU_Y + 10, W - 9 - x, 6, all == 0 ? 0f : left / (float) all, GREEN, SURFACE, alpha);
        }

        /** The big number; returns where the text beside it starts. */
        private int number(GuiGraphics g, int value, float alpha, long now) {
            String s = Type.number(value);
            float p = count.enter(s, now);
            int box = Math.max(27, Type.width(Type.title(s)) * 3);
            Type.gold(g, s, 9 + box / 2f, YOU_Y - 6 - Motion.slide(p, 3f), 3, alpha * (0.8f + 0.2f * p), Type.CENTER);
            return 9 + box + 6;
        }

        private void caption(GuiGraphics g, String text, int minX, int rgb, float alpha, long now) {
            float p = caption.enter(text, now);
            Type.on(g, Type.fit(text, FontDescription.DEFAULT, W - 9 - minX), W - 9, YOU_Y + Motion.slide(p, 4f), Ink.a(alpha * p, rgb), SURFACE, Type.RIGHT);
        }

        /** One brick per wall survived, with a diamond where your best ended; bricks past it are gold. */
        private void bricks(GuiGraphics g, int x, int walls, int best, float alpha, long now) {
            if (walls != laid) {
                if (walls > laid) laidAt = now;
                laid = walls;
            }
            int room = W - 9 - x, places = Math.max(14, Math.max(best + 2, walls));
            int step = Math.max(2, room / places), y = YOU_Y + 10;
            places = Math.min(places, room / step);
            Draw.begin();
            Draw.rect(g, x, y + 5, places * step - 1, 1, Ink.a(alpha, Ink.dark(SURFACE, 0.5f)));
            float drop = Motion.progress(now, laidAt, 0, 320);
            for (int i = 0; i < Math.min(places, walls); i++) {
                boolean last = i == walls - 1;
                int rgb = best > 0 && i >= best ? Ink.GOLD : GREEN;
                float by = y - (last ? Motion.slide(drop, 6f) : 0f), a = last ? alpha * drop : alpha;
                Draw.rect(g, x + i * step, by, step - 1, 5, Ink.a(a, rgb), Ink.a(a, Ink.dark(rgb, 0.18f)));
                Draw.rect(g, x + i * step, by, step - 1, 1, Ink.a(a, Ink.light(rgb, 0.45f)));
            }
            if (best > 0 && best < places) Kit.diamond(g, x + best * step - 3, y - 1, 7, alpha);
            Draw.end(g);
        }
    }

    /** Notices when a text changes, so the new one can slide in. */
    private static final class Swap {
        private String key;
        private long since;

        /** Progress 0..1 of the text shown now. */
        float enter(String text, long now) {
            if (!text.equals(key)) {
                key = text;
                since = now;
            }
            return Motion.progress(now, since, 0, 260);
        }
    }

    /** One round of 24 seconds: walls get faster, the floor shrinks once, the field thins out and you fall near the end. */
    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        float c = t % 24f;
        int in = 6, out = 6;
        for (float at : new float[]{1.2f, 4.2f, 7f, 9.6f, 12f, 14.2f, 16.2f, 18.2f, 20.2f}) {
            if (c >= at) in++;
            if (c >= at + 2.3f) out++;
        }
        g.addProperty("in", in);
        g.addProperty("w", out);
        g.addProperty("ms", 2500);
        g.addProperty("v", Math.min(4, (int) (c / 5f)));
        g.addProperty("shs", 2);
        g.addProperty("sh", c < 11f ? 0 : 1);
        if (c >= 8f && c < 11f) g.addProperty("fl", true);
        int i = 0;
        for (Demo.Member m : Demo.roster()) {
            boolean me = m.id.equals(CrownState.selfId());
            float falls = me ? 17f : 2f + (i * 7 % 40) * 0.62f + m.team.length() * 0.5f;
            m.status = c < falls ? "alive" : "out";
            if (me && c >= falls && players.has(m.id.toString())) {
                JsonObject mine = players.getAsJsonObject(m.id.toString());
                mine.addProperty("w", 12);
                mine.addProperty("t", 84_000);
            }
            i++;
        }
    }
}
