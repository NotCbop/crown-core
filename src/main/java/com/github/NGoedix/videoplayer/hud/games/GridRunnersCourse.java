package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;

/** One reading of the race: the rooms in play order and where every team is, the team in front first. */
final class GridRunnersCourse {

    enum Stage {
        /** Not launched yet. */
        START,
        /** Gathering on the pads in front of the next room. */
        DOOR,
        /** The doors are moving. */
        ENTERING, ROOM, SPRINT, DONE
    }

    /**
     * @param room     the room they are in or came from, 1-based; one more than there are rooms is the sprint
     * @param progress how much of the room is solved, 0..1
     * @param pads     players standing at the next entrance, {@code runners} how many have to
     * @param startMs  race clock when they entered the room
     * @param splits   time per cleared room in ms, empty while the scores are secret
     * @param totalMs  time for the whole course, -1 until they are done
     */
    record Lane(CrownState.Team team, Stage stage, int room, int cleared, float progress, int pads, int runners,
                long startMs, long[] splits, long lastMs, long totalMs) {

        long split(int index) {
            return index >= 0 && index < splits.length ? splits[index] : -1;
        }

        boolean ahead(Lane o) {
            boolean done = stage == Stage.DONE, otherDone = o.stage == Stage.DONE;
            if (done != otherDone) return done;
            if (cleared != o.cleared) return cleared > o.cleared;
            return lastMs < o.lastMs;
        }
    }

    final List<String> rooms;
    final List<String> tasks;
    final List<Lane> lanes = new ArrayList<>();
    final boolean over;
    private final List<Integer> doors = new ArrayList<>();

    GridRunnersCourse(GameData data, List<CrownState.Team> teams) {
        GameData.Bag all = data.all();
        rooms = all.strings("r");
        tasks = all.strings("h");
        for (String s : all.strings("d")) doors.add("2".equals(s) ? 2 : "4".equals(s) ? 4 : 1);
        over = all.b("e", false);
        for (CrownState.Team team : teams) {
            GameData.Bag t = data.team(team.id());
            if (t.has("s")) lanes.add(lane(team, t));
        }
        // the server's own ranking: finished, rooms cleared, who got there first, team number
        lanes.sort((a, b) -> a.ahead(b) ? -1 : b.ahead(a) ? 1 : Integer.compare(a.team().number(), b.team().number()));
    }

    private static Lane lane(CrownState.Team team, GameData.Bag t) {
        Stage stage = switch (t.s("s", "")) {
            case "p" -> Stage.DOOR;
            case "e" -> Stage.ENTERING;
            case "r" -> Stage.ROOM;
            case "f" -> Stage.SPRINT;
            case "d" -> Stage.DONE;
            default -> Stage.START;
        };
        long[] splits = new long[0];
        if (t.json().get("sp") instanceof JsonArray a) {
            splits = new long[a.size()];
            int i = 0;
            for (JsonElement e : a) splits[i++] = e.getAsLong();
        }
        return new Lane(team, stage, t.i("r", 0), t.i("n", 0), t.i("p", 0) / 100f, t.i("w", 0), t.i("m", 0),
                t.l("b", 0), splits, t.l("l", 0), t.l("tt", -1));
    }

    Lane lane(String team) {
        for (Lane l : lanes) if (l.team().id().equals(team)) return l;
        return null;
    }

    int roomCount() {
        return rooms.isEmpty() ? 8 : rooms.size();
    }

    /** How many entrances room {@code n} (1-based) has; the team must spread over them. */
    int doorsOf(int n) {
        return n >= 1 && n <= doors.size() ? doors.get(n - 1) : 1;
    }

    int finished() {
        int n = 0;
        for (Lane l : lanes) if (l.stage() == Stage.DONE) n++;
        return n;
    }

    /** Place in the race, shared by teams that cannot be told apart yet; 0 before anybody cleared a room. */
    int place(Lane lane) {
        int place = 1;
        boolean started = false;
        for (Lane l : lanes) {
            started |= l.cleared() > 0;
            if (l.ahead(lane)) place++;
        }
        return started ? place : 0;
    }

    /** Place of the lane's time in a room among the times so far (what the room's coins go by), 0 without one. */
    int splitPlace(Lane lane, int index) {
        long mine = lane.split(index);
        if (mine < 0) return 0;
        int place = 1;
        for (Lane l : lanes) if (l.split(index) >= 0 && l.split(index) < mine) place++;
        return place;
    }

    /** The rival with the best time in a room so far, or null. */
    Lane fastest(int index, Lane except) {
        Lane best = null;
        for (Lane l : lanes) {
            if (l != except && l.split(index) >= 0 && (best == null || l.split(index) < best.split(index))) best = l;
        }
        return best;
    }
}
