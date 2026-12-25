package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Teams;

/**
 * The final as the server last told it. Keys: {@code a}/{@code b} the finalists (a plays the half with positive x),
 * {@code sa}/{@code sb} rounds won, {@code ph} the part of the round, {@code lv} how often the floor has shrunk,
 * {@code w} who won the last round.
 */
record DodgeboltDuel(String a, String b, int scoreA, int scoreB, Part part, int level, String winner) {

    enum Part {
        /** In the cages before a round. */
        WAIT,
        LIVE,
        /** A round was just won. */
        OVER,
        /** Somebody has three. */
        WON
    }

    /** Room for the caption, in GUI px. */
    static final int LINE = 154;

    static DodgeboltDuel of(GameData data) {
        GameData.Bag g = data.all();
        Part part = switch (g.s("ph", "wait")) {
            case "live" -> Part.LIVE;
            case "over" -> Part.OVER;
            case "won" -> Part.WON;
            default -> Part.WAIT;
        };
        return new DodgeboltDuel(g.s("a", ""), g.s("b", ""), g.i("sa", 0), g.i("sb", 0), part, g.i("lv", 0), g.s("w", ""));
    }

    boolean ready() {
        return !a.isEmpty() && !b.isEmpty();
    }

    boolean plays(String team) {
        return a.equals(team) || b.equals(team);
    }

    /** Which round is on, or was just played. */
    int round() {
        return Math.max(1, scoreA + scoreB + (part == Part.OVER || part == Part.WON ? 0 : 1));
    }

    /** The floor blocks' colour and the name, also when the server's team list has not arrived. */
    static int rgb(String team) {
        CrownState.Team t = CrownState.team(team);
        return t != null ? t.rgb() : Teams.look(team).rgb();
    }

    static String name(String team) {
        CrownState.Team t = CrownState.team(team);
        return t != null ? t.name() : Teams.look(team).name();
    }

    /** One plain line about what matters right now. */
    String caption(GameData data, String first, CrownState.Player subject) {
        switch (part) {
            case WON:
                return name(winner) + " win the final";
            case OVER:
                return winner.isEmpty() ? "Round over" : name(winner) + " take round " + (scoreA + scoreB);
            case WAIT:
                if (scoreA == 2 && scoreB == 2) return "This round decides it all";
                if (scoreA == 2 || scoreB == 2) return "Match point, " + name(scoreA == 2 ? a : b);
                return "First to three rounds";
            default:
                return liveCaption(data, first, subject);
        }
    }

    private String liveCaption(GameData data, String first, CrownState.Player subject) {
        if (subject != null && plays(subject.team())) {
            int hits = data.player(subject.id()).i("h", 0);
            String own = (subject.isMe() ? "You have " : subject.shownName() + " has ") + hits + (hits == 1 ? " hit" : " hits");
            if (hits > 0 && fits(own)) return own;
        }
        CrownState.Player best = null;
        int most = 0;
        boolean shared = false;
        for (CrownState.Player p : CrownState.players().values()) {
            if (!plays(p.team())) continue;
            int hits = data.player(p.id()).i("h", 0);
            if (hits > most) {
                most = hits;
                best = p;
                shared = false;
            } else if (hits == most) {
                shared = true;
            }
        }
        String lead = most < 2 || shared ? "" : best.shownName() + " leads with " + most + " hits";
        return lead.isEmpty() || !fits(lead) ? standing(first) : lead;
    }

    /** A long name makes way for another line instead of being cut. */
    private static boolean fits(String text) {
        return Type.width(Type.body(text)) <= LINE;
    }

    /** "3 against 4", in the order the picture shows the sides. */
    private String standing(String first) {
        int here = 0, there = 0;
        for (CrownState.Player p : CrownState.players().values()) {
            if (p.status() != CrownState.Status.ALIVE) continue;
            if (p.team().equals(first)) here++;
            else if (plays(p.team())) there++;
        }
        return here + " against " + there;
    }
}
