package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Draws the race: the circuit with your team and the rivals who matter to you, the lap time with the split against the
 * best lap, and how fast you are.
 */
final class AceRacePanel {

    static final int WIDTH = 169, HEIGHT = 86;
    static final int MAP_WIDTH = 77, MAP_HEIGHT = 52;

    private static final String GAME = "ar";
    /** The split sticks out of the panel by this much. */
    private static final int PANEL_X = 3;
    private static final int PANEL_Y = 6, PANEL_W = 165;
    private static final int LEFT = PANEL_X + 9;
    /** Room for text left of the track. */
    private static final int COLUMN = 64;
    private static final int MAP_X = 81, MAP_Y = 20;
    private static final int TIME_Y = 26, SPLIT_Y = 46, SPEED_Y = 70;
    /** The speedometer: slanted bars, the last ones gold. All of them are lit at this many blocks a second. */
    private static final int BARS = 9, GOLD_BARS = 3;
    private static final float TOP_SPEED = 40f;
    /** The longest name that fits the plate. */
    private static final int NAME_ROOM = 112;
    /** How long a split stays before it tucks away, and how long the clock rests on a finished lap. */
    private static final long SPLIT_MS = 2600, LAP_MS = 3000;

    private final int green = Games.of(GAME).rgb();
    private final int surface = Ink.dark(green, 0.42f);

    private final Motion.Glide speed = new Motion.Glide(600f, 0f);
    private final Motion.Glide gauge = new Motion.Glide(400f, 0f);
    private String plate = "";
    private long plateAt;

    /**
     * @param runner whose race it is
     * @param pace   their blocks a second, or -1 when the client cannot see them
     */
    void draw(GuiGraphics g, AceRaceFeed race, AceRaceRunner runner, float pace, float alpha, long now) {
        Kit.panel(g, PANEL_X, PANEL_Y, PANEL_W, HEIGHT - PANEL_Y - 2, surface, alpha);
        map(g, race, runner, alpha, now);
        titlePlate(g, race, runner, alpha, now);
        time(g, race, runner, alpha, now);
        speed(g, pace, alpha * gauge.to(pace >= 0f && !runner.finished() ? 1f : 0f));
    }

    // ---- the circuit ----

    private void map(GuiGraphics g, AceRaceFeed race, AceRaceRunner runner, float alpha, long now) {
        AceRaceTrack track = race.track();
        g.pose().pushMatrix();
        g.pose().translate(MAP_X + (MAP_WIDTH - track.width) / 2, MAP_Y + (MAP_HEIGHT - track.height) / 2);
        float done = runner.finished() ? track.corners : lapPlace(runner, track);
        float glow = runner.lapAt == 0 || runner.finished() ? 0f : 1f - Motion.progress(now, runner.lapAt, 0, 800);
        track.draw(g, done, glow, surface, alpha);
        flag(g, track, alpha);
        CrownState.Player subject = CrownState.player(runner.id);
        String team = subject == null ? "" : subject.team();
        for (AceRaceRunner r : race.runners()) if (r != runner) teammate(g, track, r, team, alpha * present(r, now));
        rivals(g, race, runner, team, alpha, now);
        face(g, track, runner, true, alpha * present(runner, now));
        g.pose().popMatrix();
    }

    /** Whoever is over the line for good leaves the track. */
    private static float present(AceRaceRunner r, long now) {
        if (!r.finished()) return 1f;
        return r.lapAt == 0 ? 0f : 1f - Motion.progress(now, r.lapAt, 250, 400);
    }

    private static float lapPlace(AceRaceRunner r, AceRaceTrack track) {
        return Math.max(0f, Math.min(track.corners, r.place() - (r.lap - 1) * track.corners));
    }

    private static void flag(GuiGraphics g, AceRaceTrack track, float alpha) {
        int x = Math.round(track.x(0)), y = Math.round(track.y(0));
        Icon.draw(g, "flag", x - 1, y - 9, alpha);
    }

    /**
     * Forty dots would be a string of beads that hides the road, so only three rivals are drawn: whoever leads, under
     * a crown, and the next one ahead and behind.
     */
    private static void rivals(GuiGraphics g, AceRaceFeed race, AceRaceRunner runner, String team, float alpha, long now) {
        AceRaceRunner leader = null, ahead = null, behind = null;
        if (race.racing() && !CrownState.hideScores()) {
            leader = race.leader();
            for (AceRaceRunner r : race.runners()) {
                if (r == runner || r.finished()) continue;
                CrownState.Player p = CrownState.player(r.id);
                if (p == null || p.team().equals(team)) continue;
                if (r.place() >= runner.place()) {
                    if (ahead == null || r.place() < ahead.place()) ahead = r;
                } else if (behind == null || r.place() > behind.place()) behind = r;
            }
        }
        for (AceRaceRunner r : race.runners()) {
            float shown = r.marked.to(r == leader || r == ahead || r == behind ? 1f : 0f);
            if (r != runner && shown > 0.02f) rival(g, race.track(), r, team, r == leader, alpha * shown * present(r, now));
        }
    }

    private static void rival(GuiGraphics g, AceRaceTrack track, AceRaceRunner r, String team, boolean leads, float alpha) {
        CrownState.Player p = CrownState.player(r.id);
        if (alpha < 0.02f || p == null || p.team().equals(team) || p.teamInfo() == null) return;
        float at = lapPlace(r, track);
        int rgb = p.teamInfo().rgb();
        int edge = Ink.a(alpha, Ink.dark(rgb, 0.72f)), light = Ink.a(alpha, Ink.light(rgb, 0.55f)), body = Ink.a(alpha, rgb);
        g.pose().pushMatrix();
        g.pose().translate(track.x(at), track.y(at));
        Kit.cut(g, -4, -4, 9, 9, 2, Kit.ALL, edge, edge);
        Kit.cut(g, -3, -3, 7, 7, 2, Kit.ALL, light, light);
        Kit.cut(g, -2, -2, 5, 5, 1, Kit.ALL, body, body);
        if (leads) Icon.draw(g, "crown", -4, -12, alpha);
        g.pose().popMatrix();
    }

    private static void teammate(GuiGraphics g, AceRaceTrack track, AceRaceRunner r, String team, float alpha) {
        CrownState.Player p = CrownState.player(r.id);
        if (p != null && p.team().equals(team)) face(g, track, r, false, alpha);
    }

    /** The runner the panel is about wears gold and stands in front. */
    private static void face(GuiGraphics g, AceRaceTrack track, AceRaceRunner r, boolean main, float alpha) {
        if (alpha < 0.02f) return;
        CrownState.Player p = CrownState.player(r.id);
        CrownState.Team team = p == null ? null : p.teamInfo();
        float at = lapPlace(r, track);
        g.pose().pushMatrix();
        g.pose().translate(track.x(at), track.y(at));
        if (main) {
            Kit.cut(g, -6, -6, 13, 13, 2, Kit.ALL, Ink.a(alpha, Ink.GOLD_OUTLINE), Ink.a(alpha, Ink.GOLD_OUTLINE));
            Kit.cut(g, -5, -5, 11, 11, 1, Kit.ALL, Ink.a(alpha, Ink.GOLD_LIGHT), Ink.a(alpha, Ink.GOLD_WARM));
        } else {
            int rgb = team == null ? Ink.ROYAL : team.rgb();
            Kit.cut(g, -5, -5, 10, 10, 1, Kit.ALL, Ink.a(alpha, Ink.dark(rgb, 0.45f)), Ink.a(alpha, Ink.dark(rgb, 0.45f)));
        }
        int size = main ? 9 : 8;
        Heads.draw(g, r.id, p == null ? null : p.name(), -4, -4, size, alpha);
        g.pose().popMatrix();
    }

    // ---- which lap ----

    /** Your lap; for somebody else's race their name, and the lap stands under the time. */
    private void titlePlate(GuiGraphics g, AceRaceFeed race, AceRaceRunner runner, float alpha, long now) {
        CrownState.Player other = mine(runner) ? null : CrownState.player(runner.id);
        String text = other == null ? lap(race, runner) : other.shownName();
        if (!text.equals(plate)) {
            plate = text;
            plateAt = now;
        }
        float glint = Motion.reduced() ? -1f : (now - plateAt) / 700f;
        Component title = Type.fit(text, Type.TITLE, NAME_ROOM);
        int x = PANEL_X + 9;
        Kit.plate(g, x, 0, Type.width(title) + 24, 15, alpha, Kit.BOTTOM, glint > 1f ? -1f : glint);
        Kit.plateText(g, title, x + 15, 3, alpha, Type.LEFT);
        Games.of(GAME).drawIcon(g, x - 5, -1, 16, alpha);
    }

    private static boolean mine(AceRaceRunner runner) {
        return runner.id.equals(CrownState.selfId());
    }

    private static String lap(AceRaceFeed race, AceRaceRunner runner) {
        if (runner.finished()) return "Finished";
        if (!race.racing() && race.clock() == 0) return Type.count(race.laps(), "lap", "laps");
        return runner.lap >= race.laps() && race.laps() > 1 ? "Final lap" : "Lap " + runner.lap + " of " + race.laps();
    }

    // ---- the lap time ----

    /** The lap so far; over the line the race time stays, in gold. */
    private void time(GuiGraphics g, AceRaceFeed race, AceRaceRunner runner, float alpha, long now) {
        boolean resting = runner.finished() || runner.lapAt > 0 && now - runner.lapAt < LAP_MS && !runner.laps.isEmpty();
        long ms = runner.finished() ? runner.finish : resting ? runner.laps.getLast() : Math.max(0, race.clock() - runner.lapStart);
        String text = Type.split(ms);
        BigClock.draw(g, resting ? text : text.substring(0, text.length() - 1), LEFT, TIME_Y, resting ? Ink.GOLD : Ink.WHITE,
                resting ? Ink.GOLD_OUTLINE : Ink.dark(surface, 0.7f), alpha);

        String target = !mine(runner) ? lap(race, runner)
                : runner.best == null || runner.finished() ? race.mapName() : "Best " + Type.split(runner.best.lap());
        comparison(g, runner, target, alpha, now);
    }

    /** Under the time: what there is to beat, or for a moment how the last checkpoint compared to it. */
    private void comparison(GuiGraphics g, AceRaceRunner runner, String target, float alpha, long now) {
        float shown = splitShown(runner, now);
        if (shown < 0.5f) {
            quiet(g, target, alpha * (1f - 2f * shown));
        }
        if (shown > 0.01f) split(g, runner.gap, shown, alpha);
    }

    /** One line, or two when a map's name is too long for one. */
    private void quiet(GuiGraphics g, String text, float alpha) {
        int colour = Ink.a(alpha, Ink.quietOn(surface)), space = text.lastIndexOf(' ');
        if (space < 0 || Type.width(Type.title(text)) <= COLUMN) {
            Type.on(g, Type.fit(text, Type.TITLE, COLUMN), LEFT + 1, SPLIT_Y + 5, colour, surface, Type.LEFT);
            return;
        }
        Type.on(g, Type.fit(text.substring(0, space), Type.TITLE, COLUMN), LEFT + 1, SPLIT_Y, colour, surface, Type.LEFT);
        Type.on(g, Type.fit(text.substring(space + 1), Type.TITLE, COLUMN), LEFT + 1, SPLIT_Y + 10, colour, surface, Type.LEFT);
    }

    private static float splitShown(AceRaceRunner runner, long now) {
        if (runner.gapAt == 0) return 0f;
        long age = now - runner.gapAt;
        if (age < SPLIT_MS) return Motion.out(Motion.progress(now, runner.gapAt, 0, 420));
        return 1f - Motion.in(Motion.progress(now, runner.gapAt + SPLIT_MS, 0, 240));
    }

    /** The difference to the best lap on a flag that comes in from the left and sticks out of the panel. */
    private static void split(GuiGraphics g, long gap, float shown, float alpha) {
        int rgb = gap <= 0 ? 0x3FB52E : 0xD8392F;
        String sign = gap == 0 ? "" : gap < 0 ? "-" : "+";
        Component text = Type.title(sign + String.format(Locale.ROOT, Math.abs(gap) < 10_000 ? "%.2f" : "%.1f", Math.abs(gap) / 1000f));
        int w = Type.width(text) * 2 + 25;
        float a = alpha * shown;
        g.pose().pushMatrix();
        g.pose().translate(Motion.reduced() ? 0f : (shown - 1f) * 18f, 0f);
        Kit.strip(g, 0, SPLIT_Y - 2, w + 1, 23, Ink.dark(rgb, 0.62f), a, 11);
        Kit.strip(g, 1, SPLIT_Y - 1, w - 1, 21, rgb, a, 10);
        Type.big(g, text, LEFT, SPLIT_Y + 2, 2, Ink.a(a, Ink.WHITE), Ink.dark(rgb, 0.62f), Type.LEFT);
        g.pose().popMatrix();
    }

    // ---- the speed ----

    /** Running lights a third of the bars and a good boost most of them, hence the root. */
    private void speed(GuiGraphics g, float pace, float alpha) {
        float now = speed.to(Math.max(0f, pace));
        if (alpha < 0.02f) return;
        float lit = BARS * (float) Math.sqrt(Math.min(1f, now / TOP_SPEED));
        int off = Ink.dark(surface, 0.4f);
        Draw.begin();
        for (int i = 0; i < BARS; i++) {
            int on = i >= BARS - GOLD_BARS ? Ink.GOLD : Ink.light(green, 0.7f);
            int colour = Ink.a(alpha, Ink.mix(off, on, lit - i));
            for (int row = 0; row < 6; row++) {
                int x = LEFT + 1 + i * 5 + (5 - row) / 2;
                Draw.fill(g, x, SPEED_Y + row, x + 4, SPEED_Y + row + 1, colour);
            }
        }
        Draw.end(g);
        Type.on(g, Type.title(Integer.toString(Math.round(now))), LEFT + 1 + BARS * 5 + 6, SPEED_Y - 1, Ink.a(alpha, Ink.WHITE), surface, Type.LEFT);
    }
}
