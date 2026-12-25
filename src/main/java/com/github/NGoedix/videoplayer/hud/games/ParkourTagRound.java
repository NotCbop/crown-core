package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * One round of Parkour Tag seen from one player: the chase they are part of, the one in the other dome that decides
 * whether theirs is fast enough, and everybody else's. Keys: see the plugin's {@code ParkourTagCollector}.
 *
 * @param own     the chase the subject hunts or runs in; null on a break round and for spectators
 * @param other   the same two teams the other way round
 * @param subject whose view this is
 * @param hunts   the subject is this round's hunter
 * @param result  "W", "L", "D" or "" for the subject's team
 */
record ParkourTagRound(Stage stage, Chase own, Chase other, CrownState.Player subject, boolean hunts, String result,
                       List<Chase[]> arenas) {

    enum Stage { NONE, PICK, READY, LIVE, END }

    static final int LENGTH_MS = 60_000;

    /** @param caughtMs how long they lasted; {@link #RUNNING}, or {@link #UNSEEN} when nobody timed the tag */
    record Runner(CrownState.Player player, int caughtMs) {
        static final int RUNNING = -2;
        static final int UNSEEN = -1;

        boolean running() {
            return caughtMs == RUNNING;
        }
    }

    /** @param hunter null while the team has not picked one */
    record Chase(CrownState.Team hunters, CrownState.Player hunter, CrownState.Team prey, List<Runner> runners) {
        int caught() {
            int n = 0;
            for (Runner r : runners) if (!r.running()) n++;
            return n;
        }

        boolean done() {
            return !runners.isEmpty() && caught() == runners.size();
        }

        /** The time of the last tag, -1 when it is not known. */
        int lastTagMs() {
            int last = -1;
            for (Runner r : runners) last = Math.max(last, r.caughtMs());
            return last;
        }

        /** Every tag was timed, so {@link #lastTagMs()} really is how long the hunt took. */
        boolean timed() {
            for (Runner r : runners) if (r.caughtMs() < 0) return false;
            return done();
        }
    }

    static ParkourTagRound read(GameData data, UUID subject) {
        Stage stage = switch (data.all().s("st", "")) {
            case "pick" -> Stage.PICK;
            case "ready" -> Stage.READY;
            case "live" -> Stage.LIVE;
            case "end" -> Stage.END;
            default -> Stage.NONE;
        };
        CrownState.Player player = CrownState.player(subject);
        CrownState.Team mine = player == null ? null : player.teamInfo();
        CrownState.Team theirs = opponent(data, mine);
        boolean hunts = data.player(subject).s("r", "").equals("h");
        Chase own = null, other = null;
        if (theirs != null) {
            own = hunts ? chase(data, mine, theirs) : chase(data, theirs, mine);
            other = hunts ? chase(data, theirs, mine) : chase(data, mine, theirs);
        }
        String result = mine == null ? "" : data.team(mine.id()).s("w", "");
        return new ParkourTagRound(stage, own, other, player, hunts, result, arenas(data));
    }

    /** Both chases of every arena, each pair once, in the teams' fixed order so the rows never jump. */
    private static List<Chase[]> arenas(GameData data) {
        List<CrownState.Team> teams = new ArrayList<>(CrownState.teams());
        teams.sort(Comparator.comparingInt(CrownState.Team::number));
        List<Chase[]> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (CrownState.Team a : teams) {
            CrownState.Team b = opponent(data, a);
            if (b == null || seen.contains(a.id())) continue;
            seen.add(b.id());
            out.add(new Chase[]{chase(data, a, b), chase(data, b, a)});
        }
        return List.copyOf(out);
    }

    static CrownState.Team opponent(GameData data, CrownState.Team team) {
        return team == null ? null : CrownState.team(data.team(team.id()).s("o", ""));
    }

    private static Chase chase(GameData data, CrownState.Team hunters, CrownState.Team prey) {
        CrownState.Player hunter = null;
        for (CrownState.Player p : hunters.players()) if (data.player(p.id()).s("r", "").equals("h")) hunter = p;
        List<Runner> runners = new ArrayList<>();
        for (CrownState.Player p : prey.players()) {
            GameData.Bag bag = data.player(p.id());
            if (bag.s("r", "").equals("r")) runners.add(new Runner(p, bag.i("d", Runner.RUNNING)));
        }
        return new Chase(hunters, hunter, prey, List.copyOf(runners));
    }

    /** One stop of the way through the game: the opponent's team id ("" for a break) and "W", "L" or "D". */
    record Past(String opponent, String result) {}

    static List<Past> road(GameData data, CrownState.Team team) {
        List<Past> out = new ArrayList<>();
        for (String s : data.team(team.id()).strings("rd")) {
            int cut = s.length() - 1;
            if (cut >= 0) out.add(new Past(s.substring(0, cut), s.substring(cut)));
        }
        return out;
    }
}
