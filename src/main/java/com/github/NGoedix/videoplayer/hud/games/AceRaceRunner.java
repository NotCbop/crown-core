package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.GameData;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/** One racer as the server's updates describe them, with the splits of this lap and of the fastest one to beat. */
final class AceRaceRunner {

    /** Race time that means "not yet". */
    static final long NONE = -1;

    final UUID id;
    int lap = 1;
    int next = 1;
    long lapStart;
    long finish = NONE;
    final List<Long> laps = new ArrayList<>();

    /** The lap to beat, or null. */
    AceRaceSplits.Best best;
    /** Difference to it at the last checkpoint, and when that was passed ({@link Motion#now}); 0 = nothing to show. */
    long gap;
    long gapAt;
    /** When the last lap was completed; 0 = none seen. */
    long lapAt;

    /** Fades a rival in while they are one of the few worth a dot. */
    final Motion.Glide marked = new Motion.Glide(300f, 0f);

    private long[] splits;
    private boolean seen;
    private float serverPlace;
    private float place;
    private long movedAt;

    AceRaceRunner(UUID id, int checkpoints) {
        this.id = id;
        splits = blank(checkpoints);
    }

    boolean finished() {
        return finish != NONE;
    }

    /**
     * Takes over an update.
     *
     * @return true when it completed a lap that beat {@link #best}
     */
    boolean update(GameData.Bag b, AceRaceTrack track, long now) {
        int wasLap = laps.size(), wasNext = next;
        laps.clear();
        laps.addAll(times(b));
        lap = b.i("l", 1);
        next = Math.max(1, b.i("c", 1));
        finish = b.has("f") ? b.l("f", 0) : NONE;
        serverPlace = finished() ? lap * track.corners : (lap - 1) * track.corners + b.f("a", 0f) / 100f;
        boolean first = !seen;
        seen = true;
        boolean faster = false;
        if (first) {
            place = serverPlace;
        } else if (laps.size() > wasLap) {
            faster = completeLap(laps.getLast(), now);
            Arrays.fill(splits, NONE);
        } else if (next > wasNext) {
            pass(next - 1, b.l("k", 0) - b.l("s", 0), now);
        }
        lapStart = b.l("s", 0);
        return faster;
    }

    private static List<Long> times(GameData.Bag b) {
        List<Long> out = new ArrayList<>();
        for (String s : b.strings("t")) out.add(Long.parseLong(s));
        return out;
    }

    private void pass(int checkpoint, long time, long now) {
        splits[Math.min(checkpoint, splits.length) - 1] = time;
        compare(checkpoint, time, now);
    }

    private boolean completeLap(long time, long now) {
        lapAt = now;
        splits[splits.length - 1] = time;
        compare(splits.length, time, now);
        if (time <= 0 || best != null && best.lap() <= time) return false;
        best = new AceRaceSplits.Best(time, splits.clone());
        return true;
    }

    private void compare(int checkpoint, long time, long now) {
        gapAt = 0;
        if (best == null || best.at().length != splits.length) return;
        long before = best.at()[Math.min(checkpoint, splits.length) - 1];
        if (before < 0) return;
        gap = time - before;
        gapAt = now;
    }

    /** Moves on to where they are now. @param seenAt their place when the client can see them itself, or -1 */
    float follow(float seenAt, int corners, long now) {
        float target = seenAt >= 0f ? (lap - 1) * corners + seenAt : serverPlace;
        float dt = now - movedAt;
        movedAt = now;
        if (dt > 1000f || Motion.reduced() || Math.abs(target - place) > corners * 0.6f) place = target;
        else place += (target - place) * (1f - (float) Math.exp(-dt / (seenAt >= 0f ? 90f : 320f)));
        return place;
    }

    float place() {
        return place;
    }

    /** The server's word for how far they are, for finding the leader. */
    float serverPlace() {
        return serverPlace;
    }

    private static long[] blank(int checkpoints) {
        long[] out = new long[checkpoints];
        Arrays.fill(out, NONE);
        return out;
    }
}
