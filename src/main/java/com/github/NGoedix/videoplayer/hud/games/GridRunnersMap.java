package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.games.GridRunnersCourse.Lane;
import com.github.NGoedix.videoplayer.hud.games.GridRunnersCourse.Stage;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The course as a floor plan: rooms in a winding path of three per row, doors between them. The room your team is in
 * shows the game's pink checker, which turns into the logo's green as the room gets solved; every team's animal stands
 * in the room it has reached, yours on a gold tile. A cleared room keeps the place your time has in it.
 */
final class GridRunnersMap {

    static final int WIDTH = 172;
    private static final int COLUMNS = 3, CELL_W = 52, CELL_H = 19, GAP = 2, LEFT = 6, TOP = 20;
    private static final int OWN = 20, RIVAL = 10, OWN_IN_CROWD = 12;

    /** The dark teal behind the game's logo, and the greens of its blocks. */
    private static final int SURFACE = 0x15514A, FLOOR = 0x0B302D, GREEN = 0x46A30F, GREEN_LIGHT = 0x5DBD18, LIME = 0xC8F552;

    private static final long CLEARED_NOTE_MS = 3000;

    /** An animal's place on the plan, gliding from room to room. */
    private static final class Spot {
        final Motion.Glide x = new Motion.Glide(620f), y = new Motion.Glide(620f);
    }

    private final Map<String, Spot> spots = new HashMap<>();
    private final Motion.Glide[] solved = new Motion.Glide[COLUMNS * 4];
    private final Motion.Glide[] lit = new Motion.Glide[COLUMNS * 4];
    private final Motion.Glide[] ranked = new Motion.Glide[COLUMNS * 4];
    private final Motion.Glide[] numbered = new Motion.Glide[COLUMNS * 4];
    private final Motion.Glide ownSize = new Motion.Glide(420f);
    private final Motion.Glide plateWidth = new Motion.Glide(420f);
    private final Motion.Glide pace = new Motion.Glide(300f);
    private final GridRunnersClock clock = new GridRunnersClock();

    private GameData data;
    private List<CrownState.Team> teams;
    private GridRunnersCourse course;

    private String focusId = "";
    private int clearedSeen;
    private long clearedAt = -CLEARED_NOTE_MS;
    private String title = "";
    private Component titleText = Component.empty();
    private long titleAt;
    private String note = "";
    private long noteAt;

    GridRunnersMap() {
        for (int i = 0; i < solved.length; i++) {
            solved[i] = new Motion.Glide(650f, 0f);
            lit[i] = new Motion.Glide(420f, 0f);
            ranked[i] = new Motion.Glide(420f, 0f);
            numbered[i] = new Motion.Glide(420f, 1f);
        }
    }

    int height() {
        int rows = (cells() + COLUMNS - 1) / COLUMNS;
        return TOP + rows * CELL_H + (rows - 1) * GAP + 15;
    }

    /** The rooms and the sprint behind them. */
    private int cells() {
        return Math.min(solved.length, (course == null ? 8 : course.roomCount()) + 1);
    }

    void render(GuiGraphics g, GameData now, String team, float alpha, long time) {
        // while it fades out after the game its last picture stays
        boolean live = now.id().equals("gr") || course == null;
        if (live) {
            read(now);
            clock.update(now);
        }
        Lane focus = focus(live ? team : focusId, time);

        Kit.panel(g, 0, 6, WIDTH, height() - 6, SURFACE, alpha);
        for (int i = 0; i < cells(); i++) room(g, i, focus, alpha);
        for (int i = 0; i + 1 < cells(); i++) door(g, i, solved[i].get(), alpha);
        for (int i = 0; i < cells(); i++) animals(g, i, focus, alpha);
        header(g, focus, alpha, time);
        if (focus != null) footer(g, focus, alpha, time);
    }

    private void read(GameData now) {
        if (now == data && teams == CrownState.teams()) return;
        data = now;
        teams = CrownState.teams();
        course = new GridRunnersCourse(now, teams);
    }

    /** Your team (or the one you watch); without one the plan follows the leaders. */
    private Lane focus(String team, long time) {
        Lane lane = course.lane(team);
        if (lane == null && !course.lanes.isEmpty()) lane = course.lanes.getFirst();
        if (lane == null) return null;
        if (!lane.team().id().equals(focusId)) {
            focusId = lane.team().id();
            clearedSeen = lane.cleared();
            clearedAt = time - CLEARED_NOTE_MS;
        }
        if (lane.cleared() != clearedSeen) {
            if (lane.cleared() > clearedSeen) clearedAt = time;
            clearedSeen = lane.cleared();
        }
        return lane;
    }

    // ---- the plan ----

    /** The path winds: every other row runs from right to left. */
    private static boolean mirrored(int cell) {
        return cell / COLUMNS % 2 == 1;
    }

    private static int cellX(int cell) {
        int column = cell % COLUMNS;
        return LEFT + (mirrored(cell) ? COLUMNS - 1 - column : column) * (CELL_W + GAP);
    }

    private static int cellY(int cell) {
        return TOP + cell / COLUMNS * (CELL_H + GAP);
    }

    /** Where an animal's room is on the plan; before the launch everybody stands in the first one. */
    private int cellOf(Lane lane) {
        return Math.max(0, Math.min(cells() - 1, lane.room() - 1));
    }

    private void room(GuiGraphics g, int cell, Lane focus, float alpha) {
        int x = cellX(cell), y = cellY(cell);
        boolean sprint = cell == cells() - 1;
        boolean here = focus != null && cellOf(focus) == cell;
        boolean done = focus != null && (focus.stage() == Stage.DONE || !sprint && cell < focus.cleared());
        float green = solved[cell].to(done ? 1f : here && focus.stage() == Stage.ROOM ? focus.progress() : 0f);
        float pink = lit[cell].to(here && !done ? 1f : 0f);

        Draw.rect(g, x, y, CELL_W, CELL_H, Ink.a(alpha, FLOOR));
        g.fill(x, y, x + CELL_W, y + 1, Ink.a(alpha, Ink.dark(FLOOR, 0.45f)));
        if (pink > 0f) Games.of("gr").drawChecker(g, x, y, CELL_W, CELL_H, 0f, alpha * pink);
        if (green > 0f) solvedFloor(g, x, y, green, mirrored(cell), alpha);
        if (sprint) {
            finishLine(g, x, y, mirrored(cell), alpha);
        } else {
            float number = alpha * (1f - Math.max(pink, green)) * numbered[cell].to(occupied(cell) ? 0f : 1f);
            Type.plain(g, Type.title(String.valueOf(cell + 1)), x + CELL_W / 2f, y + 6, Ink.a(number, Ink.light(SURFACE, 0.4f)), Type.CENTER);
            float rank = ranked[cell].to(showsRank(cell, focus) ? 1f : 0f);
            if (rank > 0f && focus != null) splitPlace(g, course.splitPlace(focus, cell), cell, alpha * rank);
        }
    }

    private boolean occupied(int cell) {
        for (Lane lane : course.lanes) if (cellOf(lane) == cell) return true;
        return false;
    }

    /** A cleared room shows your place, unless you are still standing in it in a crowd. */
    private boolean showsRank(int cell, Lane focus) {
        if (focus == null || cell == cells() - 1 || cell >= focus.cleared() || CrownState.hideScores()) return false;
        if (cellOf(focus) != cell) return true;
        int here = 0;
        for (Lane lane : course.lanes) if (cellOf(lane) == cell) here++;
        return here <= 3;
    }

    /** The place your time has in a cleared room, at the entrance end: a medal for the first three. */
    private static void splitPlace(GuiGraphics g, int place, int cell, float alpha) {
        boolean right = mirrored(cell);
        int x = cellX(cell), y = cellY(cell);
        if (place >= 1 && place <= 3) {
            Icon.place(g, place, right ? x + CELL_W - 18 : x + 2, y + 1, alpha, GREEN);
        } else if (place > 3) {
            Type.on(g, Type.title(Type.ordinal(place)), right ? x + CELL_W - 4 : x + 4, y + 6, Ink.a(alpha, Ink.quietOn(GREEN)), GREEN,
                    right ? Type.RIGHT : Type.LEFT);
        }
    }

    /** The logo's two-tone green block, growing from the entrance towards the exit. */
    private static void solvedFloor(GuiGraphics g, int x, int y, float part, boolean mirrored, float alpha) {
        Draw.begin();
        float w = CELL_W * part;
        float from = mirrored ? x + CELL_W - w : x;
        Draw.rect(g, from, y, w, CELL_H, Ink.a(alpha, GREEN));
        float slope = Math.min(w, CELL_H * 1.6f);
        Draw.poly(g, Ink.a(alpha, GREEN_LIGHT), from, y, from + slope, y, from, y + CELL_H * slope / (CELL_H * 1.6f));
        Draw.rect(g, from, y, w, 1f, Ink.a(alpha * 0.7f, LIME));
        Draw.rect(g, from, y + CELL_H - 1f, w, 1f, Ink.a(alpha, Ink.dark(GREEN, 0.35f)));
        if (part < 0.995f) Draw.rect(g, mirrored ? from : from + w - 1f, y, 1f, CELL_H, Ink.a(alpha, LIME));
        Draw.end(g);
    }

    /** Two columns of black and white squares across the end of the sprint. */
    private static void finishLine(GuiGraphics g, int x, int y, boolean mirrored, float alpha) {
        int size = 3, left = mirrored ? x + 1 : x + CELL_W - 1 - 2 * size;
        Draw.begin();
        for (int row = 0; row * size < CELL_H; row++) {
            int bottom = Math.min(y + CELL_H, y + (row + 1) * size);
            for (int column = 0; column < 2; column++) {
                Draw.fill(g, left + column * size, y + row * size, left + (column + 1) * size, bottom,
                        Ink.a(alpha, (row + column) % 2 == 0 ? Ink.WHITE : Ink.INK));
            }
        }
        Draw.end(g);
    }

    /** An opening in the wall once the room before it is solved. */
    private static void door(GuiGraphics g, int cell, float open, float alpha) {
        int x = cellX(cell), y = cellY(cell);
        boolean turn = cell % COLUMNS == COLUMNS - 1;
        int dx = turn ? x + CELL_W / 2 - 5 : mirrored(cell) ? x - GAP : x + CELL_W;
        int dy = turn ? y + CELL_H : y + CELL_H / 2 - 4;
        int w = turn ? 10 : GAP, h = turn ? GAP : 9;
        g.fill(dx, dy, dx + w, dy + h, Ink.a(alpha, Ink.mix(FLOOR, GREEN, Ink.clamp01((open - 0.9f) * 10f))));
    }

    // ---- the teams ----

    /** Everybody in one room, the first in line nearest the exit. Up to four fit side by side, more make two rows. */
    private void animals(GuiGraphics g, int cell, Lane focus, float alpha) {
        List<Lane> ahead = new ArrayList<>(), behind = new ArrayList<>();
        boolean own = false;
        for (Lane lane : course.lanes) {
            if (cellOf(lane) != cell) continue;
            if (lane == focus) own = true;
            else (own ? behind : ahead).add(lane);
        }
        boolean sprint = cell == cells() - 1;
        float start = sprint ? 8f : 1f;
        float room = CELL_W - start - 1f - (showsRank(cell, focus) ? 20f : 0f) - (own ? OWN : 0f);
        int rows = (ahead.size() + behind.size()) * (RIVAL + 1) > room + 1 ? 2 : 1;
        int columns = (ahead.size() + rows - 1) / rows + (behind.size() + rows - 1) / rows;
        float pitch = columns == 0 ? 0f : Math.min(RIVAL + 1, room / columns);
        if (own && columns > 0 && pitch < 8f) {
            crowd(g, cell, focus, start, alpha);
            return;
        }

        float at = line(g, cell, ahead, start, pitch, rows, alpha);
        line(g, cell, behind, at + (own ? OWN : 0f), pitch, rows, alpha);
        if (own) own(g, cell, focus, at, cellY(cell) - 0.5f, OWN, alpha);
    }

    /** Too many for a big tile of your own: everybody in two even rows, yours still on gold. */
    private void crowd(GuiGraphics g, int cell, Lane focus, float start, float alpha) {
        List<Lane> here = new ArrayList<>();
        for (Lane lane : course.lanes) if (cellOf(lane) == cell) here.add(lane);
        float pitch = Math.min(RIVAL + 1, (CELL_W - start - 1f) / ((here.size() + 1) / 2));
        line(g, cell, here, start, pitch, 2, alpha);
        int i = here.indexOf(focus);
        own(g, cell, focus, start + i / 2 * pitch - 1f, cellY(cell) + i % 2 * 9f - 1.5f, OWN_IN_CROWD, alpha);
    }

    /** @return the distance from the exit after the last column */
    private float line(GuiGraphics g, int cell, List<Lane> lanes, float at, float pitch, int rows, float alpha) {
        for (int i = 0; i < lanes.size(); i++) {
            if (lanes.get(i).team().id().equals(focusId)) continue;
            float x = fromExit(cell, at + i / rows * pitch, RIVAL);
            float y = rows == 1 ? cellY(cell) + 4.5f : cellY(cell) + i % 2 * 9f - 0.5f;
            Spot spot = spots.computeIfAbsent(lanes.get(i).team().id(), k -> new Spot());
            Teams.emblem(g, lanes.get(i).team(), spot.x.to(x), spot.y.to(y), RIVAL, false, alpha);
        }
        return at + (lanes.size() + rows - 1) / rows * pitch;
    }

    private void own(GuiGraphics g, int cell, Lane lane, float at, float top, int size, float alpha) {
        Spot spot = spots.computeIfAbsent(lane.team().id(), k -> new Spot());
        float x = spot.x.to(fromExit(cell, at, size)), y = spot.y.to(top);
        int tile = Math.round(ownSize.to(size));
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        if (tile > OWN_IN_CROWD + 2) {
            Kit.plate(g, 0, 0, tile, tile, alpha, Kit.DIAGONAL, -1f);
            Teams.emblem(g, lane.team(), 2f, 1.5f, tile - 4f, false, alpha);
        } else {
            // a plate this small would vanish behind the animal: a gold ring around it instead
            Kit.cut(g, 0, 0, tile, tile, 1, Kit.ALL, Ink.a(alpha, Ink.GOLD_LIGHT), Ink.a(alpha, Ink.GOLD_WARM));
            Kit.cut(g, 1, 1, tile - 2, tile - 2, 1, Kit.ALL, Ink.a(alpha, Ink.GOLD_OUTLINE), Ink.a(alpha, Ink.GOLD_OUTLINE));
            Teams.emblem(g, lane.team(), 1f, 1f, tile - 2f, false, alpha);
        }
        g.pose().popMatrix();
    }

    private static float fromExit(int cell, float distance, float size) {
        return mirrored(cell) ? cellX(cell) + distance : cellX(cell) + CELL_W - distance - size;
    }

    // ---- words ----

    private void header(GuiGraphics g, Lane focus, float alpha, long time) {
        String name = name(focus);
        if (!name.equals(title)) {
            title = name;
            titleText = shortened(name);
            titleAt = time;
        }
        float p = Motion.progress(time, titleAt, 0, 500);
        int w = Math.round(plateWidth.to(Type.width(titleText) + 31));
        Kit.plate(g, 4, 0, w, 15, alpha, Kit.BOTTOM, Motion.reduced() ? -1f : Motion.progress(time, titleAt, 120, 900));
        Games.of("gr").drawIcon(g, 7, -1, 16f, alpha);
        Kit.plateText(g, titleText, 26 + Motion.slide(p, 5f), 3, alpha * p, Type.LEFT);

        int place = focus == null || CrownState.hideScores() ? 0 : course.place(focus);
        if (place > 0) Type.gold(g, Type.ordinal(place), WIDTH - 7, 1, 2, alpha, Type.RIGHT);
    }

    /** Drops last words rather than cutting into one: "Hey! Watch Out! Piston" has to share its line with "10th". */
    private static Component shortened(String name) {
        String s = name;
        while (s.indexOf(' ') > 0 && Type.width(Type.title(s)) > 84) s = s.substring(0, s.lastIndexOf(' '));
        return Type.fit(s, Type.TITLE, 84);
    }

    private String name(Lane focus) {
        if (focus == null || focus.stage() == Stage.START || course.rooms.isEmpty()) return "Grid Runners";
        if (focus.stage() == Stage.DONE) return "Finished";
        // on the pads the next room is the news
        int room = focus.stage() == Stage.DOOR || focus.stage() == Stage.ENTERING ? focus.room() + 1 : focus.room();
        if (room > course.rooms.size()) return "Sprint";
        // the first team to get there is not told by the server state, their own title and sidebar say it
        String known = course.rooms.get(Math.max(0, room - 1));
        return known.isEmpty() ? "Room " + Math.max(1, room) : known;
    }

    private void footer(GuiGraphics g, Lane focus, float alpha, long time) {
        int y = height() - 12;
        boolean gathering = focus.stage() == Stage.DOOR || focus.stage() == Stage.ENTERING;
        int index = focus.room() - 1;
        Lane rival = focus.stage() == Stage.ROOM && !course.over ? course.fastest(index, focus) : null;
        if (CrownState.hideScores()) rival = null;

        long left = rival == null ? 0 : rival.split(index) - (clock.ms() - focus.startMs());
        String key = rival != null ? (left >= 0 ? "left" : "over") + rival.team().id() : sentence(focus, time);
        if (!key.equals(note)) {
            note = key;
            noteAt = time;
        }
        float p = Motion.progress(time, noteAt, 0, 350);
        float x = LEFT + 1 + Motion.slide(p, 6f), shown = alpha * p;
        if (rival != null) {
            pace(g, rival, left, rival.split(index), x, y, shown);
        } else {
            Type.on(g, Type.body(key), x, y, Ink.a(shown, Ink.CREAM), SURFACE, Type.LEFT);
        }
        if (gathering && !course.over && focus.runners() > 0 && time - clearedAt >= CLEARED_NOTE_MS) {
            int total = Math.min(8, focus.runners());
            Kit.pips(g, WIDTH - LEFT - total * 8, y, total, focus.stage() == Stage.ENTERING ? total : focus.pads(), shown, SURFACE);
        }
    }

    /** How your time in this room stands against the best one so far: that decides the room's coins. */
    private void pace(GuiGraphics g, Lane rival, long left, long best, float x, int y, float alpha) {
        Component text = Type.body(left >= 0 ? Type.clock(left) + " left to beat" : Type.clock(-left) + " slower than");
        Type.on(g, text, x, y, Ink.a(alpha, left >= 0 ? Ink.CREAM : 0xFFC2B0), SURFACE, Type.LEFT);
        float after = x + Type.width(text) + 3;
        Teams.emblem(g, rival.team(), after, y - 1.5f, RIVAL, false, alpha);
        float used = pace.to(1f - Ink.clamp01(left / (float) Math.max(1, best)));
        int rgb = Ink.mix(LIME, Ink.WARN, (used - 0.55f) * 4f);
        if (used > 0.8f) rgb = Ink.mix(Ink.WARN, Ink.BAD, (used - 0.8f) * 5f);
        int from = LEFT + 98;
        Kit.gauge(g, from, y + 1, WIDTH - LEFT - from, 6, used, rgb, SURFACE, alpha);
    }

    private String sentence(Lane focus, long time) {
        boolean secret = CrownState.hideScores();
        if (focus.stage() == Stage.DONE) {
            return focus.totalMs() >= 0 && !secret ? "Course done in " + Type.split(focus.totalMs()) : "Everybody is home";
        }
        if (course.over) return Type.count(focus.cleared(), "room", "rooms") + " cleared";
        return switch (focus.stage()) {
            case START -> Type.count(course.roomCount(), "room", "rooms") + " and a sprint to go";
            case SPRINT -> course.finished() == 0 ? "Nobody has finished yet" : Type.count(course.finished(), "team is", "teams are") + " home";
            case ROOM -> {
                if (!secret) yield "No team is through here yet";
                String task = focus.room() <= course.tasks.size() ? course.tasks.get(focus.room() - 1) : "";
                yield task.isEmpty() ? "No team is through here yet" : task;
            }
            default -> {
                long split = secret ? -1 : focus.split(focus.cleared() - 1);
                if (split >= 0 && time - clearedAt < CLEARED_NOTE_MS) yield "Cleared in " + Type.split(split);
                int doors = course.doorsOf(focus.room() + 1);
                yield doors > 1 ? "Spread over " + doors + " doors" : "Everybody to the door";
            }
        };
    }
}
