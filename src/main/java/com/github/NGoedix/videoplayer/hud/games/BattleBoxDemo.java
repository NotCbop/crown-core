package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;

/** A pretend Battle Box: a win, a loss and a draw in turn, 21 seconds each, from the kit pick to the next opponent. */
final class BattleBoxDemo {

    enum Mode { PLAY, BREAK, WATCH }

    private static final float CYCLE = 21f;
    private static final float OPEN = 5f, DECIDED = 13.5f, END = 15f;
    private static final String ME = "blue";
    private static final List<String> OTHERS = List.of("red", "lime", "pink", "yellow", "cyan", "orange", "purple", "green", "aqua");
    /** Results of the first three rounds, then what the demo plays out. */
    private static final String STORY = "WLWWLDWWL";
    private static final int FIRST_ROUND = 4;
    /** Seconds after the centre opens at which the winning and the losing side place their blocks. */
    private static final float[] WINNER = {0.6f, 1.3f, 2.4f, 3.2f, 4.3f, 5.6f, 6.6f, 7.6f, 8.5f};
    private static final float[] LOSER = {0.9f, 2.0f, 3.6f, 4.8f, 6.1f};

    private static Mode mode = Mode.PLAY;
    private static Mode asked = Mode.PLAY;
    private static float last = Float.MAX_VALUE;

    private BattleBoxDemo() {}

    static void start(Mode wanted) {
        asked = wanted;
        last = Float.MAX_VALUE;
        Demo.start("bb");
        // The first push used the roster as it was before this mode changed it.
        Demo.push();
    }

    static void fill(JsonObject g, JsonObject teams, JsonObject players, float t) {
        if (t < last) {
            mode = asked;
            asked = Mode.PLAY;
        }
        last = t;
        int step = (int) (t / CYCLE);
        float u = t % CYCLE;
        int round = FIRST_ROUND + step % (STORY.length() - FIRST_ROUND + 1);
        char mine = STORY.charAt(round - 1);
        String phase = u < 3f ? "kit" : u < 4f ? "glass" : u < END ? "fight" : "end";
        g.addProperty("ph", phase);
        g.addProperty("r", round);
        if (u >= OPEN) g.addProperty("open", true);

        for (String id : teams.keySet()) {
            JsonObject team = teams.getAsJsonObject(id);
            JsonArray road = new JsonArray();
            for (int r = 1; r <= OTHERS.size(); r++) road.add(r <= round || r == round + 1 && u >= END ? opponent(id, r) : "?");
            team.add("road", road);
            team.addProperty("m", arena(id, round));
            char result = result(id, round, mine);
            boolean decided = u >= DECIDED;
            team.addProperty("res", STORY.substring(0, round - 1) + (decided ? String.valueOf(result) : ""));
            if (decided) team.addProperty("e", true);
            float[] times = result == 'L' || result == 'D' ? LOSER : WINNER;
            int blocks = range(times, Math.min(u, DECIDED) - OPEN);
            if (blocks > 0) team.addProperty("b", blocks);
        }
        people(players, round, u, mine);
    }

    private static void people(JsonObject players, int round, float u, char mine) {
        String foe = opponent(ME, round);
        int ours = u < OPEN + 2f ? 0 : mine == 'W' ? 1 : u < OPEN + 5f ? 1 : 3;
        int theirs = u < OPEN + 1f ? 0 : u < OPEN + 4f ? 1 : mine != 'W' ? 1 : u < OPEN + 7f ? 2 : 4;
        int us = 0, them = 0;
        for (Demo.Member m : Demo.roster()) {
            boolean self = m.id.equals(CrownState.selfId());
            m.status = m.team.equals(ME) && foe.equals("bye") ? "spec" : "alive";
            if (self) {
                if (mode == Mode.WATCH) m.team = "";
                if (mode != Mode.PLAY && (mode == Mode.WATCH || u >= OPEN - 1f)) {
                    JsonObject p = players.has(m.id.toString()) ? players.getAsJsonObject(m.id.toString()) : new JsonObject();
                    p.addProperty("m", arena(OTHERS.get((round + 1) % 9), round));
                    players.add(m.id.toString(), p);
                }
            }
            // you fall last, so the demo also shows the others greying out around you
            if (m.team.equals(ME) && ++us > 4 - ours && mode == Mode.PLAY) m.status = "out";
            if (m.team.equals(foe) && ++them > 4 - theirs) m.status = "out";
        }
    }

    private static int range(float[] times, float at) {
        int n = 0;
        for (float t : times) if (at >= t) n++;
        return n;
    }

    /** Every team meets every other once: you stand still, the rest pair up mirror-wise around your opponent. */
    private static String opponent(String id, int round) {
        if (id.equals(ME)) return mode == Mode.BREAK && round == FIRST_ROUND ? "bye" : OTHERS.get(round - 1);
        int i = OTHERS.indexOf(id), other = Math.floorMod(2 * (round - 1) - i, 9);
        return other == i ? ME : OTHERS.get(other);
    }

    private static int arena(String id, int round) {
        if (id.equals(ME)) return 1;
        int away = Math.floorMod(OTHERS.indexOf(id) - (round - 1), 9);
        return 1 + Math.min(away, 9 - away);
    }

    private static char result(String id, int round, char mine) {
        if (id.equals(ME)) return mine;
        String other = opponent(id, round);
        if (other.equals(ME)) return mine == 'W' ? 'L' : mine == 'L' ? 'W' : 'D';
        return OTHERS.indexOf(id) < OTHERS.indexOf(other) ? 'W' : 'L';
    }
}
