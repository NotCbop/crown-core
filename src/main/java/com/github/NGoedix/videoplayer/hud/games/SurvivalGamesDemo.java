package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.state.Demo;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * A pretend Survival Games: eleven minutes cut down to the scenes that matter, a little over half a minute in all. The
 * demo world has no arena and no opponents, so it also says where you, a teammate and the airdrop are.
 */
final class SurvivalGamesDemo {

    /** Demo second, game second it cuts to, game seconds per second from there. */
    private static final float[][] CUTS = {{0, 637, 1}, {4, 434, 4}, {12, 379, 1}, {16, 281, 5}, {24, 158, 6}, {30, 58, 3}, {37, 0, 0}};
    /** Game second against players left, and against how far you are from the middle. */
    private static final float[][] ALIVE = {{660, 40}, {637, 40}, {434, 33}, {402, 29}, {375, 26}, {281, 20}, {241, 13}, {158, 9}, {122, 5}, {58, 4}, {37, 2}};
    private static final float[][] AWAY = {{660, 262}, {434, 236}, {402, 200}, {379, 176}, {281, 126}, {262, 141}, {254, 120}, {244, 58}, {158, 11}, {122, 5}, {58, 6}, {37, 3}};

    private static float skip;
    private static float pendingSkip;
    private static boolean pendingOut;
    private static boolean out;
    private static float last = Float.MAX_VALUE;
    private static List<UUID> order = List.of();

    private SurvivalGamesDemo() {}

    /** Starts the demo {@code from} seconds in; {@code eliminated} makes you a spectator. */
    static void start(float from, boolean eliminated) {
        pendingSkip = from;
        pendingOut = eliminated;
        last = Float.MAX_VALUE;
        Demo.start("sg");
    }

    static void fill(JsonObject g, JsonObject players, float t) {
        if (t < last) {
            skip = pendingSkip;
            out = pendingOut;
            pendingSkip = 0f;
            pendingOut = false;
            order = shuffled();
        }
        last = t;
        float second = second();
        int stage = SurvivalGamesClock.stageAt(second);
        g.addProperty("st", stage);
        if (stage == SurvivalGamesClock.OVERTIME) g.addProperty("cap", Math.max(1, 10 - (int) ((61 - second) / 5)));
        people(players, Math.round(at(ALIVE, second)));
    }

    private static void people(JsonObject players, int alive) {
        for (Demo.Member m : Demo.roster()) {
            int place = order.indexOf(m.id) + 1;
            boolean fallen = place > alive;
            m.status = fallen ? "out" : "alive";
            m.kills = place <= 8 ? Math.max(0, (40 - alive) / (4 + place)) : place % 5 == 0 ? 1 : 0;
            if (fallen && players.getAsJsonObject(m.id.toString()) != null) {
                players.getAsJsonObject(m.id.toString()).addProperty("pl", place);
            }
        }
    }

    /** Who lasts how long: you to the very end, or 14th in the scene that has you out. */
    private static List<UUID> shuffled() {
        List<UUID> ids = new ArrayList<>();
        for (Demo.Member m : Demo.roster()) ids.add(m.id);
        Collections.shuffle(ids, new Random(5));
        UUID me = me();
        if (me != null) {
            ids.remove(me);
            ids.add(out ? 13 : 1, me);
        }
        return ids;
    }

    private static UUID me() {
        for (Demo.Member m : Demo.roster()) if (m.team.equals("blue")) return m.id;
        return null;
    }

    static float second() {
        float t = (Demo.seconds() + skip) % CUTS[CUTS.length - 1][0];
        for (int i = CUTS.length - 2; i >= 0; i--) {
            if (t >= CUTS[i][0]) return CUTS[i][1] - (t - CUTS[i][0]) * CUTS[i][2];
        }
        return CUTS[0][1];
    }

    static SurvivalGamesMap.Spot you() {
        float second = second(), away = at(AWAY, second);
        double angle = 0.7 + second / 140.0;
        return new SurvivalGamesMap.Spot(Math.cos(angle) * away, Math.sin(angle) * away,
                (float) Math.toDegrees(angle) + 90f + 25f * (float) Math.sin(second / 7.0));
    }

    static List<SurvivalGamesMap.Crate> crates(float landsIn) {
        float second = second();
        if (second <= 421 && second > 367) return List.of(new SurvivalGamesMap.Crate(-96, 74, landsIn));
        if (second <= 367 && second > 300) return List.of(new SurvivalGamesMap.Crate(-96, 74, -1f));
        return second <= 271 && second > 217 ? List.of(new SurvivalGamesMap.Crate(38, -31, landsIn)) : List.of();
    }

    static List<SurvivalGamesMap.Spot> mates() {
        SurvivalGamesMap.Spot you = you();
        return List.of(new SurvivalGamesMap.Spot(you.z() * -0.35 + you.x() * 0.6, you.x() * 0.35 + you.z() * 0.6, 0f));
    }

    private static float at(float[][] table, float second) {
        for (int i = 1; i < table.length; i++) {
            if (second >= table[i][0]) {
                float t = (second - table[i][0]) / (table[i - 1][0] - table[i][0]);
                return table[i][1] + (table[i - 1][1] - table[i][1]) * Math.min(1f, t);
            }
        }
        return table[table.length - 1][1];
    }
}
