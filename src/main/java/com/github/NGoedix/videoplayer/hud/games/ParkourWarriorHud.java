package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.hud.games.ParkourWarriorCourse.Kind;
import com.github.NGoedix.videoplayer.hud.games.ParkourWarriorCourse.Spot;
import com.github.NGoedix.videoplayer.kit.Draw;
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
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Parkour Warrior: a map of the course that travels with you, and under it what you are on right now. The boss bar
 * already counts what you have cleared; this shows where that is, what is ahead and where your team has got to.
 */
public final class ParkourWarriorHud extends GameHud {

    /**
     * One player's run; the keys are described in the plugin's {@code ParkourWarriorCollector}.
     *
     * @param tookMs how long the last cleared level took, 0 when unknown
     * @param worth  base coins the next medal pays, 0 when there is none or it is secret
     */
    record Runner(UUID id, String team, Spot spot, int main, int bonus, int ending, int order, boolean out, int tries,
                  int falls, long tookMs, int worth) {
        int medals() {
            return Integer.bitCount(main) + Integer.bitCount(bonus);
        }

        boolean over() {
            return ending > 0 || out;
        }

        /** How far along the course, to find the leader. */
        int progress() {
            return ending > 0 ? 10_000 - order : spot.x() * 10 + medals();
        }
    }

    /** The course of this game and everybody on it, read once per message from the server. */
    record Course(List<String> themes, Map<String, String> names, Map<String, Integer> tiers, boolean overtime,
                  List<Runner> runners, Map<UUID, Runner> byId) {
        static final Course EMPTY = new Course(List.of(), Map.of(), Map.of(), false, List.of(), Map.of());

        String theme(int path) {
            return path >= 1 && path <= themes.size() ? themes.get(path - 1) : "";
        }

        int tier(String level) {
            return tiers.getOrDefault(level, 0);
        }
    }

    private static final String MEASURE = "medals";

    private Course course = Course.EMPTY;
    private GameData readFrom, readNames;
    private Map<UUID, CrownState.Player> readPlayers;
    /** The record as it stood when this game began, so that breaking it does not move the target. */
    private long record = -1;

    public ParkourWarriorHud() {
        super("pkw");
    }

    @Override
    public List<HudPiece> pieces() {
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onEvent(CrownState.Event was, CrownState.Event now) {
                if (game.equals(now.game()) && was.phase() == CrownState.Phase.LIVE && ended()) report(read(CrownState.game(), OwnTeam.data(game)));
            }

            @Override
            public void onGame(GameData was, GameData now) {
                if (!game.equals(now.id())) return;
                if (!game.equals(was.id())) {
                    record = PersonalBests.best(game, MEASURE);
                    return;
                }
                GameData names = OwnTeam.data(game);
                Course after = read(now, names);
                // A medal won in the last moment arrives just behind the end of the game.
                if (ended()) report(after);
                celebrate(read(was, names), after);
            }
        });
        Scenes.add("hud.pkw.bonus", "Parkour Warrior: up a bonus path", () -> ParkourWarriorDemo.start(4.2f, false));
        Scenes.add("hud.pkw.ending", "Parkour Warrior: the hard ending", () -> ParkourWarriorDemo.start(24f, false));
        Scenes.add("hud.pkw.overtime", "Parkour Warrior: overtime", () -> ParkourWarriorDemo.start(26.8f, true));
        return List.of(new CoursePiece());
    }

    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        ParkourWarriorDemo.fill(g, teams, players, t);
    }

    // ---- reading ----

    /** Read again only when there is something new; on the way out the last picture stays. */
    private Course course() {
        GameData data = CrownState.game();
        Map<UUID, CrownState.Player> players = CrownState.players();
        GameData names = OwnTeam.data(game);
        if (game.equals(data.id()) && (data != readFrom || names != readNames || players != readPlayers)) {
            readFrom = data;
            readNames = names;
            readPlayers = players;
            course = read(data, names);
        }
        return course;
    }

    /** @param own the names of the levels your team has reached; a spectator gets every team's */
    private static Course read(GameData data, GameData own) {
        GameData.Bag all = data.all();
        Map<String, String> names = new HashMap<>();
        Map<String, Integer> tiers = new HashMap<>();
        for (CrownState.Team t : CrownState.teams()) {
            for (Map.Entry<String, JsonElement> e : own.team(t.id()).bag("lv").json().entrySet()) {
                if (!(e.getValue() instanceof JsonArray a) || a.size() < 2) continue;
                names.put(e.getKey(), a.get(0).getAsString());
                tiers.put(e.getKey(), a.get(1).getAsInt());
            }
        }
        List<Runner> runners = new ArrayList<>();
        Map<UUID, Runner> byId = new HashMap<>();
        for (CrownState.Player p : CrownState.players().values()) {
            // In the secret final only your own team's medals are sent, by the way of the names.
            GameData.Bag shared = data.player(p.id()), mine = own.player(p.id());
            Runner r = runner(p, shared, mine.has("m") || mine.has("b") ? mine : shared);
            runners.add(r);
            byId.put(r.id(), r);
        }
        return new Course(all.strings("th"), names, tiers, all.b("ot", false), runners, byId);
    }

    private static Runner runner(CrownState.Player p, GameData.Bag b, GameData.Bag medals) {
        return new Runner(p.id(), p.team(), Spot.of(b.s("l", "")), medals.i("m", 0), medals.i("b", 0), b.i("f", 0), b.i("o", 0),
                b.b("x", false), b.i("a", 1), b.i("c", 0), b.l("s", 0), b.i("v", 0));
    }

    /** Your record is handed in when your run is over; a teammate through the hard ending is worth a cheer. */
    private void celebrate(Course before, Course after) {
        UUID self = CrownState.selfId();
        CrownState.Team mine = CrownState.myTeam();
        for (Runner r : after.runners()) {
            Runner old = before.byId().get(r.id());
            if (old == null || old.over() || !r.over()) continue;
            if (r.id().equals(self)) report(after);
            else if (r.ending() == 3 && mine != null && r.team().equals(mine.id())) {
                Moments.show("round_win", CrownState.player(r.id()).shownName() + " beat the hard ending",
                        "Extra coins for the whole team", mine);
            }
        }
    }

    private static boolean ended() {
        return CrownState.phase() == CrownState.Phase.BREAK || CrownState.phase() == CrownState.Phase.RESULTS;
    }

    /** May be called again with more medals: the records keep one result per game. */
    private void report(Course course) {
        Runner r = course.byId().get(CrownState.selfId());
        if (r == null || Demo.active() || r.medals() == 0) return;
        PersonalBests.report(game, MEASURE, "Most medals", r.medals(), false);
    }

    // ---- the piece ----

    /** What the lower half says. */
    private record Caption(String plate, String title, int dot, String text, int textRgb, int coins) {}

    private final class CoursePiece extends Piece {

        private static final int WIDTH = 168, HEIGHT = 101;
        private static final int PANEL_TOP = 6, MAP_TOP = 12, MAP_HEIGHT = 59;
        private static final int TITLE_Y = 74, TEXT_Y = 86;
        private static final int SURFACE = 0x0F3F6B, QUIET = 0x9DD3EF;
        private static final long CLEARED_MS = 2600;

        private final ParkourWarriorMap map = new ParkourWarriorMap();
        private final Motion.Glide medals = new Motion.Glide(500f), plateWidth = new Motion.Glide(320f);
        private Caption caption, previous;
        private long captionAt, clearedAt = -CLEARED_MS, clearedMs, glintAt;
        private Runner last;

        CoursePiece() {
            super("course", "Parkour Warrior course");
        }

        @Override
        public int width() {
            return WIDTH;
        }

        @Override
        public int height() {
            return HEIGHT;
        }

        @Override
        public boolean wanted() {
            return super.wanted() && !course().runners().isEmpty();
        }

        /** Beside the hotbar where there is room, above it in a narrow window. */
        @Override
        public int bottomMargin() {
            return clearOfHotbar();
        }

        /** The one you watch, else you; staff flying about follow whoever leads. */
        private Runner subject() {
            Runner r = course().byId().get(Spectate.subject());
            if (r != null) return r;
            for (Runner other : course.runners()) if (r == null || other.progress() > r.progress()) r = other;
            // Two racing side by side must not make the map jump between them.
            Runner current = last == null ? null : course.byId().get(last.id());
            boolean close = current != null && !current.over() && r.progress() - current.progress() < ParkourWarriorCourse.PITCH * 10;
            return close ? current : r;
        }

        @Override
        public void render(GuiGraphics g, float alpha, long now) {
            Runner r = subject();
            if (r == null) return;
            notice(r, now);
            Kit.panel(g, 0, PANEL_TOP, WIDTH, HEIGHT - PANEL_TOP, SURFACE, alpha, 4, Kit.DIAGONAL, true);
            map.render(g, 4, MAP_TOP, WIDTH - 8, MAP_HEIGHT, alpha, course, r);
            write(g, r, alpha, now);
        }

        /** Remembers what just happened, for the texts and the glint. */
        private void notice(Runner r, long now) {
            boolean same = last != null && last.id().equals(r.id());
            if (same && r.medals() > last.medals()) glintAt = now;
            if (same && r.tookMs() > 0 && !r.spot().equals(last.spot())
                    && (r.medals() > last.medals() || r.spot().kind() == Kind.ENDING && last.spot().kind() == Kind.ENDING)) {
                clearedAt = now;
                clearedMs = r.tookMs();
            }
            if (!same) {
                medals.snap(r.medals());
                clearedAt = now - CLEARED_MS;
            }
            last = r;
            Caption next = caption(r, now);
            if (next.equals(caption)) return;
            previous = same ? caption : null;
            caption = next;
            captionAt = now;
        }

        private void write(GuiGraphics g, Runner r, float alpha, long now) {
            float in = Motion.progress(now, captionAt, 90, 260), out = 1f - Motion.progress(now, captionAt, 0, 140);
            int room = numbers(g, r, alpha) - 6;
            int plate = Math.round(plateWidth.to(Type.width(Type.title(caption.plate())) + 28));
            float glint = Motion.reduced() ? -1f : (now - glintAt) / 700f;
            Kit.plate(g, 4, 0, plate, 15, alpha, Kit.BOTTOM, glintAt > 0 && glint <= 1f ? glint : -1f);
            Games.of(game).drawIcon(g, 6, -2, 16, alpha);
            Draw.clip(g, 4, 0, plate - 3, 15);
            boolean samePlate = previous != null && previous.plate().equals(caption.plate());
            if (previous != null && !samePlate) plateTitle(g, previous, alpha * out);
            plateTitle(g, caption, samePlate ? alpha : alpha * in);
            Draw.unclip(g);
            if (previous != null && out > 0f) lines(g, previous, alpha * out, 0f, room);
            lines(g, caption, alpha * in, Motion.slide(in, 5f), room);
        }

        private static void plateTitle(GuiGraphics g, Caption c, float alpha) {
            Kit.plateText(g, Type.title(c.plate()), 24, 3, alpha, Type.LEFT);
        }

        private static void lines(GuiGraphics g, Caption c, float alpha, float slide, int room) {
            g.pose().pushMatrix();
            g.pose().translate(slide, 0);
            int x = 7;
            if (c.dot() != 0) {
                Kit.rhombus(g, x, TITLE_Y + 1, 7, Ink.a(alpha, Ink.dark(c.dot(), 0.6f)));
                Kit.rhombus(g, x + 1, TITLE_Y + 2, 5, Ink.a(alpha, c.dot()));
                x += 10;
            }
            Type.on(g, shortened(c.title(), room - x), x, TITLE_Y, Ink.a(alpha, Ink.CREAM), SURFACE, Type.LEFT);
            int coins = c.coins() > 0 ? 30 : 0;
            var text = Type.fit(c.text(), FontDescription.DEFAULT, room - 7 - coins);
            Type.on(g, text, 7, TEXT_Y, Ink.a(alpha, c.textRgb()), SURFACE, Type.LEFT);
            if (coins > 0) {
                int end = 7 + Type.width(text) + 6;
                Type.on(g, Type.body("+" + c.coins()), end, TEXT_Y, Ink.a(alpha, Ink.GOLD), SURFACE, Type.LEFT);
                Icon.draw(g, "coin", end + Type.width(Type.body("+" + c.coins())) + 1, TEXT_Y - 1, alpha);
            }
            g.pose().popMatrix();
        }

        /** Long level names lose their article before they lose letters. */
        private static Component shortened(String title, int room) {
            boolean tight = title.startsWith("The ") && Type.width(Type.title(title)) > room;
            return Type.fit(tight ? title.substring(4) : title, Type.TITLE, room);
        }

        /** The medals in big; under them your record to beat, or whose run this is. Returns where they begin. */
        private int numbers(GuiGraphics g, Runner r, float alpha) {
            String count = Type.number(Math.round(medals.to(r.medals())));
            int right = WIDTH - 7;
            Type.gold(g, count, right, 72, 2, alpha, Type.RIGHT);
            int left = right - Type.width(Type.title(count)) * 2;
            Icon.large(g, "medal", left - 18, 71, alpha);
            long best = data().player(r.id()).l("pb", r.id().equals(CrownState.selfId()) ? record : -1);
            boolean beaten = best > 0 && r.medals() > best;
            CrownState.Player p = CrownState.player(r.id());
            var under = r.id().equals(CrownState.selfId())
                    ? Type.title(best <= 0 ? "" : beaten ? "New best" : "Best " + best)
                    : Type.fit(p == null ? "" : p.shownName(), Type.TITLE, 64);
            Type.on(g, under, right, 90, Ink.a(alpha, beaten ? Ink.GOLD : QUIET), SURFACE, Type.RIGHT);
            return Math.min(left - 18, right - Type.width(under));
        }

        // ---- wording ----

        private Caption caption(Runner r, long now) {
            int quiet = QUIET;
            Spot at = r.spot();
            CrownState.Phase phase = CrownState.phase();
            if (r.ending() > 0) {
                String place = r.order() > 0 && !CrownState.hideScores() ? Type.ordinal(r.order()) + " to finish" : "Course complete";
                return new Caption(ParkourWarriorCourse.ENDINGS[Math.min(3, r.ending()) - 1], place, 0, falls(r), quiet, 0);
            }
            if (r.out()) return new Caption("Out in overtime", "Made it to " + where(at), 0, falls(r), quiet, 0);
            if (phase == CrownState.Phase.BREAK) return new Caption("Time is up", "Made it to " + where(at), 0, falls(r), quiet, 0);

            String text = r.tries() > 1 ? Type.ordinal(r.tries()) + " try" : "First try";
            int rgb = quiet;
            if (now - clearedAt < CLEARED_MS) {
                text = "Cleared in " + took(clearedMs);
                rgb = Ink.GOOD;
            } else if (course.overtime()) {
                text = "One fall and it's over";
                rgb = Ink.WARN;
            }
            return switch (at.kind()) {
                case START -> new Caption("The start", course.theme(1).isEmpty() ? "15 obstacles" : course.theme(1) + " comes first",
                        0, "5 bonus paths", quiet, 0);
                case CROSSROADS -> crossroads(r, at.path(), rgb == quiet ? "" : text, rgb);
                case MAIN -> new Caption(course.theme(at.path()).isEmpty() ? "Path " + at.path() : course.theme(at.path()),
                        "Obstacle " + at.step() + " of 3", 0, text, rgb, 0);
                case BONUS -> level("Bonus path " + at.path(), "b" + at.path() + "-" + at.step(), "Level " + at.step() + " of 3", text, rgb, r.worth());
                case ENDING -> level(ParkourWarriorCourse.ENDINGS[at.path() - 1], "e" + at.path() + "-" + at.step(),
                        "Level " + at.step() + " of " + at.path(), text, rgb, 0);
            };
        }

        private Caption level(String plate, String level, String unnamed, String text, int rgb, int coins) {
            return new Caption(plate, course.names().getOrDefault(level, unnamed), ParkourWarriorCourse.tierRgb(course.tier(level)),
                    text, rgb, CrownState.hideScores() || rgb == Ink.GOOD ? 0 : coins);
        }

        private Caption crossroads(Runner r, int n, String text, int rgb) {
            if (n > 5) {
                return new Caption("The endings", "Pick a frog", 0, text.isEmpty() ? "Harder pays more" : text, rgb, 0);
            }
            int bonus = Integer.bitCount(r.bonus() >> (n - 1) * 3 & 7);
            String left = bonus == 3 ? "Bonus path cleared" : bonus == 0 ? "Bonus path open" : bonus + " of 3 bonus medals";
            String theme = course.theme(n).isEmpty() ? "Path " + n : course.theme(n);
            return new Caption("Crossroads " + n, theme + " ahead", 0, text.isEmpty() ? left : text, rgb, 0);
        }

        private String where(Spot at) {
            return switch (at.kind()) {
                case START -> "the start";
                case CROSSROADS -> at.path() > 5 ? "the endings" : "crossroads " + at.path();
                case MAIN -> course.theme(at.path()).isEmpty() ? "path " + at.path() : course.theme(at.path());
                case BONUS -> "bonus path " + at.path();
                case ENDING -> "the last stretch";
            };
        }

        private static String falls(Runner r) {
            return r.falls() == 0 ? "Without a fall" : Type.count(r.falls(), "fall", "falls") + " on the way";
        }

        private static String took(long ms) {
            return ms >= 60_000 ? Type.clock(ms) : String.format(Locale.ROOT, "%.1fs", ms / 1000f);
        }
    }
}
