package com.github.NGoedix.videoplayer.replay.ui;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.replay.format.Replay;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Actor;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Mark;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.TeamInfo;
import com.github.NGoedix.videoplayer.replay.format.Track;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Who was still in, when: worked out once from the tracks, so the timeline can draw the whole game and the stands can
 * grey out a player at any moment without asking the recording again.
 */
final class Story {

    /** One team and its players, in the order of the stands. */
    record Side(String id, String name, int rgb, List<Actor> players) {}

    /** A stretch of time in which nobody left or came back; {@code in} counts the players of each side. */
    record Stretch(int from, int to, int[] in, int total) {}

    private static final int STEP = 5;
    /** Jumping to a kill lands a little before it, so it can be seen happening. */
    private static final int LEAD = 40;

    final ReplayHeader header;
    final List<Side> sides = new ArrayList<>();
    /** Indexes into {@link #sides}, the ones that lasted longest first: the timeline stacks them from the bottom. */
    final List<Integer> byStaying = new ArrayList<>();
    final List<Stretch> stretches = new ArrayList<>();
    final List<Mark> marks = new ArrayList<>();
    final int players;
    /** The part of the arena anybody walked on. */
    final double minX, minZ, maxX, maxZ;

    private final BitSet[] in;
    private final int[] jumps;

    Story(Replay replay) {
        header = replay.header;
        in = new BitSet[header.actors.size()];
        double x0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
        for (Actor a : header.actors) {
            Track track = replay.tracks.get(a.index());
            in[a.index()] = stays(track, a.index());
            for (int t = 0; t < header.ticks; t += 100) {
                if (!playing(track.flags(t))) continue;
                x0 = Math.min(x0, track.x(t));
                x1 = Math.max(x1, track.x(t));
                z0 = Math.min(z0, track.z(t));
                z1 = Math.max(z1, track.z(t));
            }
        }
        boolean nobody = x1 < x0;
        minX = nobody ? header.originX - 20 : x0;
        maxX = nobody ? header.originX + 20 : x1;
        minZ = nobody ? header.originZ - 20 : z0;
        maxZ = nobody ? header.originZ + 20 : z1;
        gatherSides();
        players = sides.stream().mapToInt(s -> s.players.size()).sum();
        gatherStretches();
        for (Mark m : header.marks) if (!m.kind().equals(Mark.CHAT)) marks.add(m);
        TreeSet<Integer> to = new TreeSet<>();
        for (Mark m : marks) to.add(jump(m));
        jumps = to.stream().mapToInt(i -> i).toArray();
    }

    private static boolean playing(int flags) {
        return (flags & Track.PRESENT) != 0 && (flags & (Track.DEAD | Track.SPECTATOR)) == 0;
    }

    /** Somebody out of sight is still in the game, unless the recording says they went out. */
    private BitSet stays(Track track, int actor) {
        BitSet out = new BitSet();
        if (track.firstTick < 0) return out;
        boolean now = playing(track.flags(track.firstTick));
        int[] exits = header.marks.stream().filter(m -> m.actor() == actor && (m.kind().equals(Mark.KILL) || m.kind().equals(Mark.OUT)))
                .mapToInt(Mark::tick).toArray();
        int next = 0;
        for (int s = 0; s * STEP < header.ticks; s++) {
            int t = s * STEP, flags = track.flags(t);
            while (next < exits.length && exits[next] <= t) {
                now = false;
                next++;
            }
            if ((flags & Track.PRESENT) != 0) now = playing(flags);
            out.set(s, now);
        }
        return out;
    }

    private void gatherSides() {
        Map<String, Side> byId = new LinkedHashMap<>();
        for (TeamInfo t : header.teams) byId.put(t.id(), new Side(t.id(), t.name(), t.rgb() & 0xFFFFFF, new ArrayList<>()));
        for (Actor a : header.actors) {
            if (in[a.index()].isEmpty()) continue;
            byId.computeIfAbsent(a.team(), id -> new Side(id, "", a.rgb() == 0 ? Ink.BRIGHT : a.rgb() & 0xFFFFFF, new ArrayList<>())).players.add(a);
        }
        for (Side s : byId.values()) if (!s.players.isEmpty()) sides.add(s);
        for (int i = 0; i < sides.size(); i++) byStaying.add(i);
        byStaying.sort(Comparator.comparingInt((Integer i) -> sides.get(i).players.stream().mapToInt(a -> in[a.index()].cardinality()).sum()).reversed());
    }

    private void gatherStretches() {
        int[] before = null;
        int from = 0;
        for (int s = 0; s * STEP < header.ticks; s++) {
            int[] now = new int[sides.size()];
            for (int i = 0; i < now.length; i++) for (Actor a : sides.get(i).players) if (in[a.index()].get(s)) now[i]++;
            if (before != null && !Arrays.equals(before, now)) {
                stretches.add(new Stretch(from, s * STEP, before, Arrays.stream(before).sum()));
                from = s * STEP;
            }
            before = now;
        }
        if (before != null) stretches.add(new Stretch(from, header.ticks, before, Arrays.stream(before).sum()));
    }

    boolean in(int actor, double tick) {
        return actor >= 0 && actor < in.length && in[actor].get((int) (tick / STEP));
    }

    int total(double tick) {
        for (Stretch s : stretches) if (tick < s.to) return s.total;
        return 0;
    }

    /** The round running at a moment, "" when the game has none. */
    String round(double tick) {
        String now = "";
        for (Mark m : marks) if (m.kind().equals(Mark.ROUND) && m.tick() <= tick) now = m.text();
        return now;
    }

    /** When a player last went out before {@code tick}, -1 when nobody wrote it down. */
    int leftAt(int actor, double tick) {
        int at = -1;
        for (Mark m : marks) {
            if (m.actor() == actor && m.tick() <= tick && (m.kind().equals(Mark.KILL) || m.kind().equals(Mark.OUT))) at = m.tick();
        }
        return at;
    }

    // ---- jumping ----

    int jump(Mark m) {
        boolean exact = m.kind().equals(Mark.ROUND) || m.kind().equals(Mark.START) || m.kind().equals(Mark.END);
        return exact ? m.tick() : Math.max(0, m.tick() - LEAD);
    }

    int next(double tick) {
        for (int j : jumps) if (j > tick + 1) return j;
        return header.ticks - 1;
    }

    /** With a little patience, so pressing it twice while playing goes back twice. */
    int previous(double tick) {
        for (int i = jumps.length - 1; i >= 0; i--) if (jumps[i] < tick - 25) return jumps[i];
        return 0;
    }
}
