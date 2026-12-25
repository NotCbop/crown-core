package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.records.PersonalBests;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Follows the race from update to update: the track, the clock, who passed what, and your records. */
final class AceRaceFeed implements CrownState.Listener {

    private static final String GAME = "ar";
    /** Share of a lap within which the lead counts as shared. */
    private static final float SIDE_BY_SIDE = 0.03f;

    private final int mapWidth, mapHeight;
    private final Map<UUID, AceRaceRunner> runners = new LinkedHashMap<>();

    private AceRaceRunner leader;
    private List<String> trackKey = List.of();
    private AceRaceTrack track;
    private String map = "";
    private String mapName = "";
    private int laps = 1;
    private boolean racing;
    private long raceMs;
    /** Race clock minus the client's clock. */
    private long clockOffset;

    AceRaceFeed(int mapWidth, int mapHeight) {
        this.mapWidth = mapWidth;
        this.mapHeight = mapHeight;
    }

    @Override
    public void onClear() {
        runners.clear();
        track = null;
        trackKey = List.of();
        racing = false;
        raceMs = 0;
    }

    @Override
    public void onGame(GameData was, GameData now) {
        if (!GAME.equals(now.id())) {
            if (track != null) onClear();
            return;
        }
        GameData.Bag g = now.all();
        readTrack(g);
        if (track == null) return;
        laps = Math.max(1, g.i("laps", 1));
        mapName = g.s("name", "");
        readClock(g);
        long at = Motion.now();
        UUID me = CrownState.selfId();
        runners.keySet().retainAll(CrownState.players().keySet());
        for (UUID id : CrownState.players().keySet()) {
            GameData.Bag b = now.player(id);
            if (b.json().isEmpty() && racing) {
                runners.remove(id);
                continue;
            }
            readRunner(runners.computeIfAbsent(id, k -> newRunner(k, id.equals(me))), b, id.equals(me), at);
        }
    }

    private void readTrack(GameData.Bag g) {
        String newMap = g.s("map", "");
        List<String> path = g.strings("path"), ends = g.strings("cps");
        if (path.equals(trackKey) && newMap.equals(map)) return;
        runners.clear();
        map = newMap;
        trackKey = path;
        // Three corners make a circuit; anything less is a map without a racing line.
        track = path.size() < 6 || ends.isEmpty() ? null : new AceRaceTrack(ints(path), ints(ends), mapWidth, mapHeight);
    }

    private static int[] ints(List<String> values) {
        return values.stream().mapToInt(Integer::parseInt).toArray();
    }

    private void readClock(GameData.Bag g) {
        long ms = g.l("ms", 0);
        if (ms < raceMs - 1500) runners.clear();
        long offset = ms - Motion.now();
        // The update that took the shortest way tells the time best; the server's own hiccups are followed slowly.
        if (!racing || Math.abs(offset - clockOffset) > 600) clockOffset = offset;
        else if (offset > clockOffset) clockOffset = offset;
        else clockOffset += (offset - clockOffset) / 12;
        raceMs = ms;
        racing = g.b("on", false);
    }

    private AceRaceRunner newRunner(UUID id, boolean mine) {
        AceRaceRunner r = new AceRaceRunner(id, track.checkpoints.length);
        if (mine) r.best = Demo.active() ? AceRaceDemo.best() : AceRaceSplits.of(map);
        return r;
    }

    private void readRunner(AceRaceRunner r, GameData.Bag b, boolean mine, long now) {
        boolean wasFinished = r.finished();
        int wasLaps = r.laps.size();
        boolean faster = r.update(b, track, now);
        if (!mine || Demo.active()) return;
        if (faster) AceRaceSplits.save(map, r.best);
        for (long lap : r.laps.subList(Math.min(wasLaps, r.laps.size()), r.laps.size())) {
            if (lap > 0) PersonalBests.report(GAME, "lap." + map, "Fastest lap on " + mapName, lap, true);
        }
        if (r.finished() && !wasFinished && r.finish > 0) {
            PersonalBests.report(GAME, "race." + map, "Fastest race on " + mapName, r.finish, true);
        }
    }

    // ---- reading ----

    /** Null while the server has not said what the map looks like. */
    AceRaceTrack track() {
        return track;
    }

    int laps() {
        return laps;
    }

    String mapName() {
        return mapName;
    }

    boolean racing() {
        return racing;
    }

    /** The race clock right now. */
    long clock() {
        return racing ? Math.max(0, Motion.now() + clockOffset) : raceMs;
    }

    AceRaceRunner runner(UUID id) {
        return id == null ? null : runners.get(id);
    }

    Collection<AceRaceRunner> runners() {
        return runners.values();
    }

    /** Whoever is furthest and still running, or null. Of two side by side the one shown stays, or the panel would jump between them. */
    AceRaceRunner leader() {
        AceRaceRunner first = null;
        for (AceRaceRunner r : runners.values()) {
            if (!r.finished() && (first == null || r.serverPlace() > first.serverPlace())) first = r;
        }
        boolean close = leader != null && runners.get(leader.id) == leader && !leader.finished()
                && first.serverPlace() - leader.serverPlace() < track.corners * SIDE_BY_SIDE;
        if (!close) leader = first;
        return leader;
    }
}
