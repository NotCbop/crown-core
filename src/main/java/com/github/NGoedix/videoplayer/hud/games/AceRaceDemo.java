package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.state.CrownState;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.UUID;

/** A made-up race on the real corners of Clouds II: everybody at their own pace, you on your second lap. */
final class AceRaceDemo {

    private static final int[] PATH = {96, 1, 177, 8, 202, 27, 253, 34, 276, -7, 269, -36, 267, -238, 294, -252, 322, -220, 319, -181,
            315, -154, 294, -149, 205, -152, 192, -152, 165, -152, 75, -165, -65, -168, -185, -178, -216, -175, -228, -155, -228, -152,
            -241, -33, -216, 0, -213, 8, -214, 26, -202, 31, -180, 34, -147, 5, -111, 25, -101, 17, -93, -5, -73, 4, -50, 22, -37, 19,
            -34, 2, 2, 1};
    private static final int[] CHECKPOINTS = {1, 3, 6, 12, 15, 17, 21, 24, 27, 30, 36};
    /** Milliseconds from checkpoint to checkpoint on the lap to beat; the wings of checkpoint 3 and 6 make the long legs short. */
    private static final int[] LEGS = {3900, 3650, 3400, 5300, 3750, 3900, 4300, 4100, 3250, 3300, 4050};
    private static final int LAPS = 3;
    private static final float MIDDLE = 67.5f;
    private static final float REST = 12f;

    private static float startAt = MIDDLE;
    private static float begin = MIDDLE;
    private static float lastT;

    private AceRaceDemo() {}

    /** The next demo begins this many seconds into the race; below zero is before the start. */
    static void beginAt(float seconds) {
        startAt = seconds;
    }

    /** Just before you cross the line for the last time. */
    static float nearTheEnd() {
        return raceTime(0, LAPS) / 1000f - 5f;
    }

    static AceRaceSplits.Best best() {
        long[] at = new long[LEGS.length];
        long sum = 0;
        for (int i = 0; i < LEGS.length; i++) at[i] = sum += LEGS[i];
        return new AceRaceSplits.Best(sum, at);
    }

    static void fill(JsonObject g, JsonObject players, float t) {
        if (t < lastT || t < 0.01f) {
            begin = startAt;
            startAt = MIDDLE;
        }
        lastT = t;
        float length = raceTime(0, LAPS) / 1000f + REST;
        float seconds = begin + t;
        if (seconds > length) seconds %= length;
        long ms = Math.max(0, Math.round(seconds * 20) * 50L);

        g.addProperty("map", "clouds2");
        g.addProperty("name", "Clouds II");
        g.addProperty("laps", LAPS);
        g.addProperty("ms", ms);
        g.addProperty("on", seconds > 0);
        g.add("path", array(PATH));
        g.add("cps", array(CHECKPOINTS));

        UUID me = CrownState.selfId();
        int n = 1;
        for (String id : players.keySet()) {
            boolean mine = id.equals(me.toString());
            runner(players.getAsJsonObject(id), mine ? 0 : n++, ms, seconds > 0);
        }
    }

    private static void runner(JsonObject o, int pace, long ms, boolean racing) {
        long lapStart = 0;
        JsonArray times = new JsonArray();
        for (int lap = 1; lap <= LAPS; lap++) {
            long passed = lapStart;
            for (int leg = 0; leg < LEGS.length; leg++) {
                long until = passed + leg(pace, lap, leg);
                if (ms < until) {
                    o.addProperty("l", lap);
                    o.addProperty("c", leg + 1);
                    o.addProperty("s", lapStart);
                    o.addProperty("k", passed);
                    float part = (ms - passed) / (float) (until - passed);
                    int from = leg == 0 ? 0 : CHECKPOINTS[leg - 1];
                    if (racing) o.addProperty("a", Math.round((from + (CHECKPOINTS[leg] - from) * part) * 100));
                    if (!times.isEmpty()) o.add("t", times);
                    return;
                }
                passed = until;
            }
            times.add(passed - lapStart);
            lapStart = passed;
        }
        o.addProperty("l", LAPS);
        o.addProperty("f", lapStart);
        o.add("t", times);
    }

    /** Your own legs swing around the best ones, the others are a bit slower the further down the list they are. */
    private static long leg(int pace, int lap, int leg) {
        double swing = Math.sin(pace * 1.7 + lap * 1.3 + leg * 0.8) * 0.04;
        double slower = pace == 0 ? 0.004 * lap - 0.008 : ((pace * 17) % 40 - 12) * 0.009;
        return Math.round(LEGS[leg] * (1 + swing + slower) / 50) * 50;
    }

    private static long raceTime(int pace, int laps) {
        long sum = 0;
        for (int lap = 1; lap <= laps; lap++) for (int leg = 0; leg < LEGS.length; leg++) sum += leg(pace, lap, leg);
        return sum;
    }

    private static JsonArray array(int[] values) {
        JsonArray a = new JsonArray();
        for (int v : values) a.add(v);
        return a;
    }
}
