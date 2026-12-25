package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Build Mart: the team's plots as a little street of miniatures that fill up from the ground as the build grows.
 *
 * <p>Keys: {@code g.v} "bp" (blueprints) or "n" (the older version), per team {@code n} builds finished. The rest comes
 * through {@link OwnTeam}: {@code g.b.<id>} the builds in use: {@code n} name, {@code s} stars, {@code au} golden,
 * {@code p}/{@code c} the layout for {@link BuildMartModel}. Per team {@code l.<plot>}: {@code b} build, {@code p}
 * percent, {@code d} just finished. Per player {@code at} the plot they stand at. A golden blueprint is built from
 * memory, so the server sends neither its layout nor a percent.
 */
public final class BuildMartHud extends GameHud {

    /** Blueprint games restock the gallery when this much is left and every 90 seconds after. */
    private static final long FIRST_RESTOCK = 630_000, RESTOCK = 90_000;

    private BuildMartSamples.Kind kind = BuildMartSamples.Kind.BLUEPRINT, nextKind = kind;
    private float lastDemo = Float.MAX_VALUE;

    public BuildMartHud() {
        super("bm");
        CrownState.listen(new CrownState.Listener() {
            private int built;

            @Override
            public void onGame(GameData was, GameData now) {
                CrownState.Team mine = CrownState.myTeam();
                if (game.equals(now.id()) && mine != null) built = now.team(mine.id()).i("n", built);
            }

            @Override
            public void onEvent(CrownState.Event was, CrownState.Event now) {
                if (!game.equals(now.game())) {
                    built = 0;
                } else if (now.phase() == CrownState.Phase.RESULTS && was.phase() != now.phase() && built > 0) {
                    PersonalBests.report(game, "builds", "Most builds with your team", built, false);
                    built = 0;
                }
            }

            @Override
            public void onClear() {
                built = 0;
            }
        });
    }

    @Override
    public List<HudPiece> pieces() {
        scene("hud.bm.classic", "Build Mart HUD, without blueprints", BuildMartSamples.Kind.CLASSIC);
        scene("hud.bm.final", "Build Mart HUD as the secret last game", BuildMartSamples.Kind.SECRET);
        return List.of(new Street());
    }

    private void scene(String id, String title, BuildMartSamples.Kind what) {
        Scenes.add(id, title, () -> {
            nextKind = what;
            Demo.start(game);
        });
    }

    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        if (t < lastDemo) {
            kind = nextKind;
            nextKind = BuildMartSamples.Kind.BLUEPRINT;
        }
        lastDemo = t;
        BuildMartSamples.fill(g, teams, players, random, t, kind);
    }

    /** The plots next to each other; the golden one joins at the end while there is a golden build. */
    private final class Street extends Piece {
        private static final int LOT = 42, EDGE = 5, HEIGHT = 88, TOP = 11;
        /** Where the back corner of every floor is. */
        private static final int GROUND = 50;

        private final int surface = Ink.dark(Games.of(game).rgb(), 0.46f);
        private final Lot[] lots = {new Lot(1), new Lot(2), new Lot(3), new Lot(4)};
        private final Motion.Glide room = new Motion.Glide(500f, 0f);
        private final Motion.Glide count = new Motion.Glide(500f, 0f);
        private String team = "";
        private GameData seen, seenOwn;
        private int built = -1;
        private long countedAt;

        Street() {
            super("plots", "Your plots");
        }

        @Override
        public int width() {
            return 2 * EDGE + 3 * LOT + Math.round(room.get() * LOT);
        }

        @Override
        public int height() {
            return HEIGHT;
        }

        /** Where there is no room beside the hotbar, the piece stays above it. */
        @Override
        public int bottomMargin() {
            return clearOf(HOTBAR_HALF, ABOVE_HOTBAR, 2 * EDGE + 4 * LOT);
        }

        @Override
        public boolean wanted() {
            CrownState.Player subject = CrownState.player(Spectate.subject());
            return super.wanted() && subject != null && subject.teamInfo() != null;
        }

        @Override
        public void render(GuiGraphics g, float alpha, long now) {
            read(now);
            room.to(lots[3].shown() ? 1f : 0f);
            int w = width();
            Kit.panel(g, 0, TOP, w, HEIGHT - TOP, surface, alpha);
            Games.of(game).drawChecker(g, 1, HEIGHT - 29, w - 2, 12, 0f, alpha * 0.55f);
            header(g, w, alpha);
            for (Lot lot : lots) {
                if (lot.plot == 4 && room.get() < 0.02f) continue;
                float a = lot.plot == 4 ? alpha * Ink.clamp01(room.get() * 1.6f - 0.6f) : alpha;
                int x = EDGE + LOT * (lot.plot - 1);
                if (lot.plot > 1) divider(g, x, a);
                lot.draw(g, x + LOT / 2, a, now);
            }
        }

        /** A leaning notch between two plots' figures, so that each pair reads as one. */
        private void divider(GuiGraphics g, int x, float alpha) {
            int dark = Ink.a(alpha, Ink.dark(surface, 0.5f));
            Draw.begin();
            for (int row = 0; row < 9; row++) Draw.fill(g, x + 1 - row / 3, HEIGHT - 13 + row, x + 2 - row / 3, HEIGHT - 12 + row, dark);
            Draw.end(g);
        }

        /** Takes over new data once, not every frame. */
        private void read(long now) {
            GameData data = data();
            CrownState.Player subject = CrownState.player(Spectate.subject());
            if (subject == null || !game.equals(data.id())) return;
            boolean other = !subject.team().equals(team);
            GameData own = OwnTeam.data(game);
            if (data == seen && own == seenOwn && !other) return;
            seen = data;
            seenOwn = own;
            team = subject.team();
            GameData.Bag mine = data.team(team), all = own.team(team).bag("l"), layouts = own.all().bag("b");
            for (Lot lot : lots) {
                lot.read(all.bag(String.valueOf(lot.plot)), layouts, other, now);
                lot.people.clear();
            }
            for (CrownState.Player p : CrownState.members(team)) {
                int at = own.player(p.id()).i("at", 0);
                if (at >= 1 && at <= lots.length) lots[at - 1].people.add(p);
            }
            int n = mine.i("n", -1);
            if (other || built < 0 || n < built) count.snap(Math.max(0, n));
            else if (n > built) countedAt = now;
            built = n;
        }

        /**
         * How many builds are done, on a plate hanging over the edge, and when the gallery gets new ones. In the secret
         * final the server does not tell the number, so the plate has the game's name.
         */
        private void header(GuiGraphics g, int w, float alpha) {
            if (built >= 0) {
                var words = Type.title(built == 1 ? "build" : "builds");
                String number = Type.number(Math.round(count.to(built)));
                int digits = Type.width(Type.title(number)) * 2;
                int plate = 8 + digits + 5 + Type.width(words) + 9;
                float glint = countedAt == 0 || Motion.reduced() ? -1f : Motion.progress(Motion.now(), countedAt, 100, 700);
                Kit.plate(g, 6, 1, plate, 21, alpha, Kit.BOTTOM, glint < 1f ? glint : -1f);
                Type.draw(g, Type.title(number), 14, 3, 2f, Ink.a(alpha, Ink.GOLD_OUTLINE), Ink.GOLD_LIGHT, Type.LEFT);
                Kit.plateText(g, words, 14 + digits + 4, 9, alpha, Type.LEFT);
            } else {
                Kit.titlePlate(g, Games.of(game).name(), 6, 4, alpha, -1f);
            }
            long left = restock();
            if (left >= 0) {
                String when = Type.clock(left);
                int argb = Ink.a(alpha, left <= 10_000 ? Ink.GOLD_LIGHT : Ink.quietOn(surface));
                Type.on(g, Type.body("Restock " + when), w - 7, TOP + 5, argb, surface, Type.RIGHT);
            }
        }

        /** Time until the gallery is filled again, -1 when it is not (any more). */
        private long restock() {
            CrownState.Timer timer = CrownState.timer();
            if (CrownState.phase() != CrownState.Phase.LIVE || !timer.shown() || !data().all().s("v", "").equals("bp")) return -1;
            long left = timer.left();
            if (left > FIRST_RESTOCK) return left - FIRST_RESTOCK;
            return left > RESTOCK ? left % RESTOCK : -1;
        }

        /** One plot: what stands on it, and what just left it. */
        private final class Lot {
            private static final long LEAVE = 260, ARRIVE = 460;

            final int plot;
            final List<CrownState.Player> people = new ArrayList<>();
            private final Motion.Glide percent = new Motion.Glide(450f, 0f);
            private String build = "";
            private BuildMartModel model;
            private long[] placedAt = {};
            private int stars;
            private boolean golden, done, counted;
            private long changedAt = -10_000, doneAt;
            private BuildMartModel gone;
            private long[] gonePlaced = {};

            Lot(int plot) {
                this.plot = plot;
            }

            boolean shown() {
                return !build.isEmpty();
            }

            void read(GameData.Bag lot, GameData.Bag layouts, boolean otherTeam, long now) {
                String id = lot.s("b", "");
                boolean fresh = otherTeam || !id.equals(build) || done && !lot.b("d", false);
                GameData.Bag layout = layouts.bag(id);
                BuildMartModel next = id.isEmpty() ? null : BuildMartModel.of(id, layout);
                if (fresh) {
                    gone = otherTeam ? null : model;
                    gonePlaced = placedAt;
                    changedAt = now;
                    build = id;
                    done = false;
                    percent.snap(lot.i("p", 0));
                }
                if (fresh || next != model) placedAt = new long[next == null ? 0 : next.blocks()];
                model = next;
                stars = layout.i("s", 0);
                golden = layout.b("au", false);
                counted = lot.has("p");
                place(lot, fresh ? now - 10_000 : now);
                if (lot.b("d", false) && !done) {
                    done = true;
                    doneAt = now;
                    percent.to(100f);
                    if (golden && !fresh && mine() && !Hud.editing) {
                        Moments.show("round_win", "Golden build finished", layout.s("n", ""), CrownState.team(team));
                    }
                }
                if (!done) percent.to(lot.i("p", 0));
            }

            private boolean mine() {
                CrownState.Player me = CrownState.me();
                return me != null && me.team().equals(team);
            }

            /** The build fills from the ground up; which blocks are right is for the players to find out. */
            private void place(GameData.Bag lot, long at) {
                boolean all = lot.b("d", false);
                int upTo = Math.round(lot.i("p", 0) / 100f * placedAt.length);
                for (int i = 0; i < placedAt.length; i++) {
                    if (!all && i >= upTo) placedAt[i] = 0;
                    else if (placedAt[i] == 0) placedAt[i] = at;
                }
            }

            void draw(GuiGraphics g, int x, float alpha, long now) {
                boolean still = Motion.reduced();
                float out = Motion.progress(now, changedAt, 0, LEAVE);
                float in = Motion.progress(now, changedAt, model != null && gone != null ? 160 : 0, ARRIVE);
                ground(g, x, model == null ? alpha * in : alpha * (1f - in));
                if (gone != null && out < 1f) {
                    gone.draw(g, x, GROUND - (still ? 0f : Motion.in(out) * 16f), alpha * (1f - out), gonePlaced, now, still);
                } else {
                    gone = null;
                }
                if (model != null) model.draw(g, x, GROUND + Motion.slide(in, 8f), alpha * in, placedAt, now, still);
                people(g, x, alpha);
                foot(g, x, alpha, alpha * in, now);
            }

            /** The bare plot: a sunken floor with a broken white outline, waiting for a blueprint. */
            private void ground(GuiGraphics g, int x, float a) {
                if (a <= 0.02f) return;
                float cy = GROUND + 10.5f;
                Draw.begin();
                Draw.quad(g, Ink.a(a, Ink.dark(surface, 0.42f)), x, cy - 10.5f, x - 21, cy, x, cy + 10.5f, x + 21, cy);
                int white = Ink.a(a * 0.85f, Ink.WHITE);
                float[][] corners = {{0, -8.5f}, {17, 0}, {0, 8.5f}, {-17, 0}};
                for (int i = 0; i < 4; i++) {
                    float[] p = corners[i], q = corners[(i + 1) % 4];
                    for (float s : new float[]{0f, 0.38f, 0.76f}) {
                        float e = s + 0.24f;
                        Draw.line(g, x + p[0] + (q[0] - p[0]) * s, cy + p[1] + (q[1] - p[1]) * s,
                                x + p[0] + (q[0] - p[0]) * e, cy + p[1] + (q[1] - p[1]) * e, 1f, white);
                    }
                }
                Draw.end(g);
            }

            /** Teammates at work here, standing before the plot. */
            private void people(GuiGraphics g, int x, float alpha) {
                CrownState.Team t = CrownState.team(team);
                int rgb = t == null ? Ink.ROYAL : t.rgb();
                int n = people.size(), step = n > 3 ? 10 : 11, left = x - (n * step - 1) / 2;
                for (int i = 0; i < n; i++) {
                    CrownState.Player p = people.get(i);
                    Heads.framed(g, p.id(), p.name(), left + i * step, GROUND + 12, 8, rgb, false, alpha);
                }
            }

            private void foot(GuiGraphics g, int x, float alpha, float in, long now) {
                int y = HEIGHT - 12;
                if (model == null) {
                    Type.on(g, Type.title("Empty"), x, y, Ink.a(in, Ink.quietOn(surface)), surface, Type.CENTER);
                    return;
                }
                if (done) {
                    float p = Motion.progress(now, doneAt, 120, 360);
                    int w = 36;
                    Kit.plate(g, x - w / 2, y - 3 + Math.round(Motion.slide(p, 5f)), w, 13, alpha * p, Kit.ALL, Motion.reduced() ? -1f : Motion.progress(now, doneAt, 420, 700));
                    Kit.plateText(g, Type.title("Done"), x, y - 1 + Math.round(Motion.slide(p, 5f)), alpha * p, Type.CENTER);
                    return;
                }
                var text = Type.title(Math.round(percent.get()) + "%");
                int wide = counted ? Type.width(text) : -3;
                int total = stars > 0 ? wide + 3 + 11 + Type.width(Type.title(String.valueOf(stars))) : wide;
                int left = x - total / 2;
                if (counted) Type.on(g, text, left, y, Ink.a(in, golden ? Ink.GOLD_LIGHT : Ink.CREAM), surface, Type.LEFT);
                if (stars > 0) {
                    Type.on(g, Type.title(String.valueOf(stars)), left + wide + 3, y, Ink.a(in, Ink.GOLD), surface, Type.LEFT);
                    Icon.sized(g, "star", left + total - 10, y - 1, 9, in);
                }
            }
        }
    }
}
