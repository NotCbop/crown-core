package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.games.ParkourWarriorCourse.Kind;
import com.github.NGoedix.videoplayer.hud.games.ParkourWarriorCourse.Spot;
import com.github.NGoedix.videoplayer.hud.games.ParkourWarriorHud.Runner;
import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A window onto the course that travels along with one runner: paths and prizes, their team as faces, everybody else as
 * specks in their team's colour under the path.
 */
final class ParkourWarriorMap {

    private static final int GROUND = 0x0E5F86;
    private static final int STONE = 0xF3E6C8, STONE_AHEAD = 0x5A86A8;
    /** Laid over a prize that is still to be won: its shape stays, its shine goes. */
    private static final int UNWON = 0x7C90A8;
    private static final String[] MEDALS = {"medal_bronze", "medal_silver", "medal_gold"};
    private static final String[] FROGS = {"frog_bronze", "frog_silver", "frog_gold"};
    private static final String FULL = "parkour_warrior/point_full", EMPTY = "parkour_warrior/point_empty";
    private static final int PATH_HALF = 3;
    private static final int FACE = 10;

    /** Somebody's marker, gliding to wherever they are now. */
    private static final class Token {
        final Motion.Glide x = new Motion.Glide(620f), up = new Motion.Glide(420f);
        final Motion.Glide dx = new Motion.Glide(420f), dy = new Motion.Glide(420f);

        /** Along the paths, never across: a runner leaves a bonus path by its crossroads. */
        void walk(Spot to) {
            float tx = to.x(), nowX = x.to(x.target()), nowUp = up.get();
            boolean straight = Motion.reduced() || to.kind() == Kind.ENDING || nowX > ParkourWarriorCourse.crossroadsX(6) + 1;
            boolean elsewhere = Math.abs(nowX - tx) > 1.5f;
            x.to(elsewhere && nowUp > 1.5f && !straight ? nowX : tx);
            up.to(elsewhere && !straight ? 0f : to.up());
        }

        void place(Spot at) {
            x.snap(at.x());
            up.snap(at.up());
        }
    }

    private final Map<UUID, Token> tokens = new HashMap<>();
    private final Motion.Glide camera = new Motion.Glide(900f);
    /** How far each main obstacle (0-14) and bonus level (15-29) has turned from open to won. */
    private final Motion.Glide[] won = new Motion.Glide[30];
    private UUID shown;

    ParkourWarriorMap() {
        for (int i = 0; i < won.length; i++) won[i] = new Motion.Glide(500f);
    }

    void render(GuiGraphics g, int x, int y, int w, int h, float alpha, ParkourWarriorHud.Course course, Runner runner) {
        boolean changed = !runner.id().equals(shown);
        shown = runner.id();
        float target = Math.max(ParkourWarriorCourse.FIRST_X, Math.min(ParkourWarriorCourse.LAST_X - w, runner.spot().x() - Math.round(w * 0.40f)));
        if (changed) camera.snap(target);
        float cam = camera.to(target);
        for (int i = 0; i < won.length; i++) {
            float to = (i < 15 ? runner.main() >> i : runner.bonus() >> i - 15) & 1;
            if (changed) won[i].snap(to);
            else won[i].to(to);
        }

        int trunk = y + h - 15;
        Draw.clip(g, x, y, w, h);
        Games.of("pkw").drawChecker(g, x, y, w, h, cam * 0.5f, alpha);
        Draw.rect(g, x, y, w, h, Ink.a(alpha * 0.62f, GROUND), Ink.a(alpha * 0.40f, Ink.dark(GROUND, 0.3f)));
        g.pose().pushMatrix();
        g.pose().translate(x - cam, trunk);
        for (int s = 1; s <= 6; s++) {
            int left = ParkourWarriorCourse.crossroadsX(s);
            if (left - ParkourWarriorCourse.PITCH > cam + w || left + ParkourWarriorCourse.PITCH * 2 < cam) continue;
            if (s <= 5) section(g, s, left, alpha, course, runner);
            else endings(g, left, alpha, runner);
        }
        for (int s = 1; s <= 6; s++) {
            boolean passed = s == 1 || (runner.main() >> s * 3 - 4 & 1) != 0;
            crossroads(g, ParkourWarriorCourse.crossroadsX(s), passed, alpha);
        }
        crowd(g, cam, w, alpha, course, runner);
        g.pose().popMatrix();
        faces(g, x, trunk, w, cam, alpha, course, runner);
        g.fill(x, y, x + w, y + 1, Ink.a(alpha * 0.45f, Ink.INK));
        Draw.unclip(g);
    }

    // ---- the course ----

    private void section(GuiGraphics g, int s, int left, float alpha, ParkourWarriorHud.Course course, Runner runner) {
        int right = left + ParkourWarriorCourse.PITCH;
        if (s == 1) path(g, ParkourWarriorCourse.FIRST_X, 0, Ink.dark(STONE, 0.25f), alpha);
        int rgb = ParkourWarriorCourse.themeRgb(course.theme(s), 0x3FA7C9);
        path(g, left, right, Ink.dark(rgb, 0.48f), alpha);
        for (int i = 1; i <= 3; i++) {
            float done = won[(s - 1) * 3 + i - 1].get();
            int from = i == 1 ? left : left + ParkourWarriorCourse.mainOffset(i) - 8;
            int to = i == 3 ? right : left + ParkourWarriorCourse.mainOffset(i) + 8;
            if (done > 0.01f) path(g, from, from + Math.round((to - from) * done), rgb, alpha);
        }
        for (int i = 1; i <= 3; i++) {
            float done = won[(s - 1) * 3 + i - 1].get();
            int nx = left + ParkourWarriorCourse.mainOffset(i);
            prize(g, EMPTY, nx, 0, 11, Ink.a(alpha * (1f - done), Ink.WHITE));
            prize(g, FULL, nx, 0, 11, Ink.a(alpha * done, Ink.WHITE));
        }
        for (int i = 3; i >= 1; i--) {
            int tier = course.tier("b" + s + "-" + i);
            float done = won[15 + (s - 1) * 3 + i - 1].get();
            int from = i == 1 ? 0 : ParkourWarriorCourse.bonusUp(i - 1), to = ParkourWarriorCourse.bonusUp(i);
            int plank = ParkourWarriorCourse.tierRgb(tier);
            climb(g, left, from, i == 3 ? to + 6 : to, Ink.mix(Ink.dark(plank, 0.48f), plank, done), alpha);
        }
        int top = -ParkourWarriorCourse.bonusUp(3) - 7;
        g.fill(left - 8, top, left + 8, top + 1, Ink.a(alpha, Ink.dark(ParkourWarriorCourse.tierRgb(course.tier("b" + s + "-3")), 0.7f)));
        for (int i = 1; i <= 3; i++) {
            float done = won[15 + (s - 1) * 3 + i - 1].get();
            medal(g, MEDALS[i - 1], left, -ParkourWarriorCourse.bonusUp(i), Ink.a(alpha, Ink.mix(UNWON, Ink.WHITE, done)));
        }
    }

    private void endings(GuiGraphics g, int left, float alpha, Runner runner) {
        for (int e = 1; e <= 3; e++) {
            boolean mine = runner.spot().kind() == Kind.ENDING && runner.spot().path() == e;
            int up = ParkourWarriorCourse.laneUp(e);
            int first = left + ParkourWarriorCourse.endingOffset(1), frog = left + ParkourWarriorCourse.endingOffset(e + 1);
            int rgb = ParkourWarriorCourse.tierRgb(e), dim = Ink.dark(rgb, 0.45f);
            if (e > 1) {
                Draw.line(g, left, 0, first, -up, 8f, Ink.a(alpha, Ink.dark(dim, 0.6f)));
                Draw.line(g, left, 0, first, -up, 5f, Ink.a(alpha, mine ? rgb : dim));
            }
            path(g, e == 1 ? left : first - 3, frog, -up, mine ? rgb : dim, alpha);
            for (int i = 1; i <= e; i++) {
                boolean cleared = mine && runner.spot().step() > i;
                prize(g, cleared ? FULL : EMPTY,
                        left + ParkourWarriorCourse.endingOffset(i), -up, 11, Ink.a(alpha, Ink.WHITE));
            }
            prize(g, "parkour_warrior/" + FROGS[e - 1], frog, -up, 16, Ink.a(alpha, runner.ending() == e ? Ink.WHITE : UNWON));
        }
    }

    private static void path(GuiGraphics g, int from, int to, int rgb, float alpha) {
        path(g, from, to, 0, rgb, alpha);
    }

    /** A stretch of walkway: lit top edge, dark underside, hard outline. */
    private static void path(GuiGraphics g, int from, int to, int y, int rgb, float alpha) {
        if (to <= from) return;
        Draw.begin();
        int line = Ink.a(alpha, Ink.dark(rgb, 0.68f));
        Draw.fill(g, from, y - PATH_HALF - 1, to, y - PATH_HALF, line);
        Draw.fill(g, from, y + PATH_HALF, to, y + PATH_HALF + 2, line);
        Draw.fill(g, from, y - PATH_HALF, to, y - PATH_HALF + 1, Ink.a(alpha, Ink.light(rgb, 0.35f)));
        Draw.fill(g, from, y - PATH_HALF + 1, to, y + PATH_HALF - 1, Ink.a(alpha, rgb));
        Draw.fill(g, from, y + PATH_HALF - 1, to, y + PATH_HALF, Ink.a(alpha, Ink.dark(rgb, 0.28f)));
        Draw.end(g);
    }

    /** A bonus path: upright and just wide enough to frame its medals. */
    private static void climb(GuiGraphics g, int x, int fromUp, int toUp, int rgb, float alpha) {
        Draw.begin();
        Draw.fill(g, x - 9, -toUp, x + 9, -fromUp, Ink.a(alpha, Ink.dark(rgb, 0.68f)));
        Draw.fill(g, x - 8, -toUp, x + 8, -fromUp, Ink.a(alpha, rgb));
        Draw.fill(g, x - 8, -toUp, x - 7, -fromUp, Ink.a(alpha, Ink.light(rgb, 0.35f)));
        Draw.end(g);
    }

    private static void crossroads(GuiGraphics g, int x, boolean passed, float alpha) {
        Draw.begin();
        int rgb = passed ? STONE : STONE_AHEAD;
        int line = Ink.a(alpha, Ink.dark(rgb, 0.78f));
        Kit.cut(g, x - 8, -7, 16, 15, 4, Kit.ALL, line, line);
        Kit.cut(g, x - 7, -6, 14, 12, 3, Kit.ALL, Ink.a(alpha, Ink.light(rgb, 0.3f)), Ink.a(alpha, Ink.dark(rgb, 0.18f)));
        Kit.rhombus(g, x - 3, -3, 7, Ink.a(alpha, Ink.dark(rgb, 0.30f)));
        Draw.end(g);
    }

    private static void prize(GuiGraphics g, String art, int x, int y, int cell, int argb) {
        Art.crisp(g, "_fonts/" + art, x - cell / 2f, y - cell / 2f, 16, cell, argb);
    }

    /** The medal without its ribbon, so that three fit on top of each other. */
    private static void medal(GuiGraphics g, String art, int x, int y, int argb) {
        Art.crisp(g, Art.pack("_fonts/parkour_warrior/" + art), x - 6, y - 5, 2, 6, 12, 10, 16, 16, 12, 10, argb);
    }

    // ---- the runners ----

    private Token token(Runner r) {
        Token t = tokens.get(r.id());
        if (t == null) {
            tokens.put(r.id(), t = new Token());
            t.place(r.spot());
        }
        return t;
    }

    private void crowd(GuiGraphics g, float cam, int w, float alpha, ParkourWarriorHud.Course course, Runner runner) {
        Map<Integer, Integer> filled = new HashMap<>();
        Draw.begin();
        for (Runner r : course.runners()) {
            if (r.team().equals(runner.team()) || r.out() || r.ending() > 0) continue;
            CrownState.Team team = CrownState.team(r.team());
            if (team == null) continue;
            Token t = token(r);
            boolean lane = r.spot().kind() == Kind.ENDING;
            int up = lane ? r.spot().up() : 0;
            int n = filled.merge(r.spot().x() * 64 + up, 1, Integer::sum) - 1;
            float px = t.x.to(r.spot().x()) + t.dx.to(n % 4 * 4 - 7), py = -t.up.to(up) + t.dy.to(7 + n / 4 * 4);
            if (n >= 8 || px < cam - 4 || px > cam + w) continue;
            Draw.rect(g, px, py + 1, 3, 3, Ink.a(alpha, Ink.dark(team.rgb(), 0.7f)));
            Draw.rect(g, px, py, 3, 3, Ink.a(alpha, team.rgb()));
        }
        Draw.end(g);
    }

    /** The runner's team on their spots; whoever is out of the picture waits at the edge they are beyond. */
    private void faces(GuiGraphics g, int x, int trunk, int w, float cam, float alpha, ParkourWarriorHud.Course course, Runner runner) {
        List<Runner> team = new ArrayList<>();
        team.add(runner);
        for (Runner r : course.runners()) if (r.team().equals(runner.team()) && !r.id().equals(runner.id())) team.add(r);
        Map<Spot, Integer> onSpot = new HashMap<>();
        int before = 0, beyond = 0;
        float[][] at = new float[team.size()][];
        for (int i = 0; i < team.size(); i++) {
            Runner r = team.get(i);
            Token t = token(r);
            t.walk(r.spot());
            float sx = t.x.get() - cam;
            int side = r == runner ? 0 : sx < 2 ? -1 : sx > w - 2 ? 1 : 0;
            float dx = 0, dy;
            if (side != 0) {
                dy = -13 - 12 * (side < 0 ? before++ : beyond++) + t.up.get();
            } else {
                int n = onSpot.merge(r.spot(), 1, Integer::sum) - 1;
                dx = besideX(r.spot(), n);
                dy = r.spot().kind() == Kind.MAIN ? -10 - 11 * (n < 3 ? n : 1) : 0;
            }
            sx = Math.max(10, Math.min(w - 10, sx + t.dx.to(dx)));
            at[i] = new float[]{sx, t.dy.to(dy) - t.up.get(), side};
        }
        for (int i = team.size() - 1; i >= 0; i--) {
            face(g, team.get(i), x + at[i][0], trunk + at[i][1], (int) at[i][2], i == 0, alpha);
        }
    }

    private static float besideX(Spot spot, int n) {
        return switch (spot.kind()) {
            case BONUS -> 16 + 11 * n;
            case CROSSROADS -> n == 0 ? 0 : n == 1 ? -12 : n == 2 ? 12 : -23;
            case ENDING -> spot.finished() ? 15 + 11 * n : -10 * n;
            case START -> -12 * n;
            case MAIN -> n < 3 ? 0 : spot.step() == 1 ? 11 : -11;
        };
    }

    private static void face(GuiGraphics g, Runner r, float cx, float cy, int side, boolean lead, float alpha) {
        CrownState.Player p = CrownState.player(r.id());
        CrownState.Team team = CrownState.team(r.team());
        int rgb = team == null ? Ink.ROYAL : team.rgb();
        float half = FACE / 2f;
        g.pose().pushMatrix();
        g.pose().translate(cx - half, cy - half);
        if (side != 0) {
            float tip = side < 0 ? -4 : FACE + 4, base = side < 0 ? 0 : FACE;
            Draw.poly(g, Ink.a(alpha, Ink.CREAM), tip, half, base, half - 4, base, half + 4);
        }
        if (lead) {
            Kit.cut(g, -2, -2, FACE + 4, FACE + 4, 2, Kit.ALL, Ink.a(alpha, Ink.GOLD_OUTLINE), Ink.a(alpha, Ink.GOLD_OUTLINE));
            Kit.cut(g, -1, -1, FACE + 2, FACE + 2, 1, Kit.ALL, Ink.a(alpha, Ink.GOLD_LIGHT), Ink.a(alpha, Ink.GOLD_WARM));
        } else {
            Kit.cut(g, -1, -1, FACE + 2, FACE + 2, 1, Kit.ALL, Ink.a(alpha, rgb), Ink.a(alpha, rgb));
        }
        Heads.framed(g, r.id(), p == null ? null : p.name(), 0, 0, FACE - 2, rgb, r.out(), alpha);
        g.pose().popMatrix();
    }
}
