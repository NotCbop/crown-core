package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.state.Teams;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Map;
import java.util.Random;

/** A whole match in half a minute, for the demo scenes: build, a breakdown, a gate, a gold rush and the golden carts. */
final class RailroadRushDemo {

    static final float RUSH_AT = 11f, RUN_AT = 20f, RESULT_AT = 29f;
    private static final float LENGTH = 35f;
    private static final int[] LEVELS = {3, 2, 4, 3, 1, 5, 2, 2, 4, 3};
    private static final int[] RUNS = {291, 205, 402, 318, 121, 497, 214, 341, 377, 260};

    private float next, base, last = Float.MAX_VALUE;

    /** The next demo begins this many seconds into the match. */
    void startAt(float seconds) {
        next = seconds;
    }

    void fill(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        if (t < last) {
            base = next;
            next = 0f;
        }
        last = t;
        float at = (base + t) % LENGTH;
        int stage = at < RUSH_AT ? 2 : at < 17f ? 3 : at < RUN_AT ? 2 : at < RESULT_AT ? 4 : 5;
        g.addProperty("s", stage);
        g.addProperty("n", at < RUSH_AT ? 1 : at < RUN_AT ? 2 : 3);
        int i = 0;
        for (Teams.Look look : Teams.all()) {
            team(teams.getAsJsonObject(look.id()), i++, look.id().equals("blue"), stage, at);
        }
        if (stage == 3) {
            for (Map.Entry<String, JsonElement> e : players.entrySet()) {
                float pace = 3f + random.nextFloat() * 4f;
                int mined = (int) (Math.max(0f, at - RUSH_AT - 0.8f) * pace);
                if (mined > 0) e.getValue().getAsJsonObject().addProperty("m", mined);
            }
        }
    }

    private static void team(JsonObject t, int i, boolean own, int stage, float at) {
        int gates = own ? (at < 8.5f ? 2 : 3) : LEVELS[i] - (at < 2f + i * 0.7f && at < RUSH_AT ? 1 : 0);
        if (gates > 0) t.addProperty("l", gates);
        if (stage == 2 && own) ownCarts(t, at);
        if (stage < 4) return;
        float gone = stage == 5 ? 60f : at - RUN_AT;
        int metres = Math.min(RUNS[i], (int) (gone * (54f + i % 4 * 3f)));
        t.addProperty("d", metres);
        if (metres == RUNS[i]) t.addProperty("f", 1);
        if (stage == 5) {
            int place = 1;
            for (int run : RUNS) if (run > RUNS[i]) place++;
            t.addProperty("r", place);
        }
    }

    /** One cart that breaks down, then one that makes it to the gate at 228 m. */
    private static void ownCarts(JsonObject t, float at) {
        JsonObject c = new JsonObject();
        if (at < 3f) c.addProperty("1", 130 + (int) (at * 22f));
        if (at >= 3f && at < 8.5f) t.addProperty("x", 196);
        if (at >= 4.5f && at < 8.5f) c.addProperty("2", 130 + (int) ((at - 4.5f) * 24.5f));
        if (at > 17.8f) c.addProperty("3", 230 + (int) ((at - 17.8f) * 24f));
        if (!c.isEmpty()) t.add("c", c);
    }
}
