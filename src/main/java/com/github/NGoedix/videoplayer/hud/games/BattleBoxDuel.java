package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.spectate.Spectate;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;

import java.util.ArrayList;
import java.util.List;

/**
 * Which duel to show and how it stands, worked out from the server's state. Built only when that state changes.
 *
 * @param own     your team, or that of the player you watch; null for spectators
 * @param left    that team, or the first one of the arena you watch without a match of your own
 * @param right   the opponent; null on a break round
 * @param outcome 1 when left won, -1 when right did, 0 for a draw or an open match
 * @param onBreak {@code own} has no match this round
 * @param road    that team's opponents round by round; empty when nobody's
 */
record BattleBoxDuel(Stage stage, CrownState.Team own, CrownState.Team left, CrownState.Team right, int leftBlocks, int rightBlocks,
                     int outcome, boolean onBreak, int round, List<Stop> road) {

    enum Stage {
        /** Kits, glass, and the first seconds while the centre is still closed. */
        VERSUS,
        CAPTURE,
        OVER
    }

    /** One round of a team: whom it meets. {@code team} is null for a break or while it is not {@code known}; {@code result} is W, L, D or -. */
    record Stop(CrownState.Team team, char result, boolean known) {}

    record Pair(int arena, CrownState.Team a, CrownState.Team b, boolean over, char resultOfA) {}

    /** Null while there is nothing to show yet. */
    static BattleBoxDuel read() {
        GameData data = CrownState.game();
        String phase = data.all().s("ph", "");
        int round = data.all().i("r", 0);
        if (!data.id().equals("bb") || phase.isEmpty() || round < 1) return null;

        CrownState.Player subject = CrownState.player(Spectate.subject());
        if (subject == null) subject = CrownState.me();
        CrownState.Team team = subject == null ? null : CrownState.team(subject.team());
        List<Pair> pairs = pairs(data, round);
        List<Stop> road = team == null ? List.of() : road(data, team);
        int watched = data.player(Spectate.subject()).i("m", 0);

        if (road.size() >= round) {
            CrownState.Team opponent = road.get(round - 1).team();
            if (opponent != null) return of(data, phase, round, team, team, opponent, road.get(round - 1).result(), false, road);
            Pair other = watched > 0 ? pair(pairs, watched) : null;
            if (other == null) {
                Stage stage = phase.equals("end") ? Stage.OVER : Stage.VERSUS;
                return new BattleBoxDuel(stage, team, team, null, 0, 0, 0, true, round, road);
            }
            return of(data, phase, round, team, other.a(), other.b(), other.resultOfA(), true, road);
        }
        Pair pair = pair(pairs, watched);
        return pair == null ? null : of(data, phase, round, null, pair.a(), pair.b(), pair.resultOfA(), false, List.of());
    }

    private static BattleBoxDuel of(GameData data, String phase, int round, CrownState.Team own, CrownState.Team left,
                                    CrownState.Team right, char result, boolean onBreak, List<Stop> road) {
        GameData.Bag l = data.team(left.id()), r = data.team(right.id());
        boolean over = phase.equals("end") || phase.equals("fight") && l.b("e", false);
        Stage stage = over ? Stage.OVER : phase.equals("fight") && data.all().b("open", false) ? Stage.CAPTURE : Stage.VERSUS;
        int outcome = !over ? 0 : result == 'W' ? 1 : result == 'L' ? -1 : 0;
        return new BattleBoxDuel(stage, own, left, right, blocks(l), blocks(r), outcome, onBreak, round, road);
    }

    private static int blocks(GameData.Bag team) {
        return Math.max(0, Math.min(9, team.i("b", 0)));
    }

    private static List<Stop> road(GameData data, CrownState.Team team) {
        GameData.Bag bag = data.team(team.id());
        String results = bag.s("res", "");
        List<Stop> out = new ArrayList<>();
        for (String id : bag.strings("road")) out.add(new Stop(CrownState.team(id), at(results, out.size()), !id.equals("?")));
        return out;
    }

    private static List<Pair> pairs(GameData data, int round) {
        List<Pair> out = new ArrayList<>();
        for (int arena = 1; arena <= 5; arena++) {
            CrownState.Team a = null, b = null;
            for (CrownState.Team t : CrownState.teams()) {
                if (data.team(t.id()).i("m", 0) != arena) continue;
                // the lower team number stands left whatever the order by coins is
                if (a == null) a = t;
                else if (t.number() < a.number()) {
                    b = a;
                    a = t;
                } else b = t;
            }
            if (a == null || b == null) continue;
            GameData.Bag bag = data.team(a.id());
            out.add(new Pair(arena, a, b, bag.b("e", false), at(bag.s("res", ""), round - 1)));
        }
        return out;
    }

    /** The arena asked for, otherwise the first one still being fought over. */
    private static Pair pair(List<Pair> pairs, int arena) {
        Pair open = null;
        for (Pair p : pairs) {
            if (p.arena() == arena) return p;
            if (open == null && !p.over()) open = p;
        }
        return open != null || pairs.isEmpty() ? open : pairs.get(0);
    }

    private static char at(String results, int i) {
        return i < 0 || i >= results.length() ? '-' : results.charAt(i);
    }

    /** The stop after this round, or null after the last one and while the server keeps it to itself. */
    Stop next() {
        return road.size() > round && road.get(round).known() ? road.get(round) : null;
    }
}
