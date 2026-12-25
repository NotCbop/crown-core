package com.github.NGoedix.videoplayer.records;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything one account has achieved, per game. */
public final class Shelf {

    private final Map<String, Map<String, Track>> games = new HashMap<>();
    /** When the player last looked at the page: newer bests get a star there. */
    long seenAt;

    public Track track(String game, String measure) {
        Map<String, Track> tracks = games.get(game);
        return tracks == null ? null : tracks.get(measure);
    }

    /** The game's measures, the most telling one first; empty when nothing is stored. */
    public List<Track> tracks(String game) {
        Map<String, Track> tracks = games.get(game);
        if (tracks == null) return List.of();
        List<Track> out = new ArrayList<>(tracks.values());
        out.sort(Comparator.comparingInt((Track t) -> Wording.rank(t.measure)).thenComparing(Track::label));
        return out;
    }

    public Collection<String> played() {
        return games.keySet();
    }

    /** The best that was set last, over all games; null on an empty shelf. */
    public Map.Entry<String, Track> latest() {
        Map.Entry<String, Track> latest = null;
        for (var game : games.entrySet()) {
            for (Track t : game.getValue().values()) {
                if (latest == null || t.best().at() > latest.getValue().best().at()) latest = Map.entry(game.getKey(), t);
            }
        }
        return latest;
    }

    public boolean isNew(Track t) {
        return t.before() != null && t.best().at() > seenAt;
    }

    Track add(String game, Track t) {
        games.computeIfAbsent(game, k -> new LinkedHashMap<>()).put(t.measure, t);
        return t;
    }

    Track.Outcome put(String game, String measure, String label, Kind kind, Mark mark, long since) {
        Track t = track(game, measure);
        // The meaning of a measure changed in an update: the old numbers cannot be compared any more.
        if (t == null || t.kind != kind) t = add(game, new Track(measure, label, kind));
        return t.put(mark, label, since);
    }

    void forget(String game) {
        games.remove(game);
    }
}
