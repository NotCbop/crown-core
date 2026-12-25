package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** A whole pretend round in 26 seconds: the clock runs fast between the moments worth seeing. */
final class SkyBattleDemo {

    static final float OVERTIME = 15f, BREAK = 17.5f, NEXT = 22f, LOOP = 26f;
    private static final float[] MY_KILLS = {2.5f, 5.5f, 8f, 10f};
    private static final float MY_END = 12.5f;
    private static final Map<UUID, Vec3> PLACES = new HashMap<>();

    private float pending, offset, last = Float.MAX_VALUE;

    /** Where a pretend player stands; they are not in the world. */
    static Vec3 place(UUID id) {
        return PLACES.get(id);
    }

    void startAt(float second) {
        pending = second;
        last = Float.MAX_VALUE;
        Demo.start("skb");
    }

    void fill(JsonObject g, JsonObject players, Random random, float t) {
        if (t < last) {
            offset = pending;
            pending = 0f;
        }
        last = t;
        float at = (t + offset) % LOOP;
        int round = 1 + (int) ((t + offset) / LOOP) % 2;
        boolean waiting = at >= NEXT, over = at >= BREAK && !waiting;

        g.addProperty("s", waiting ? "wait" : over ? "break" : "live");
        g.addProperty("n", waiting ? round + 1 : round);
        for (Object[] e : new Object[][]{{"x", 0.5}, {"z", 0.5}, {"r", 90}, {"u1", 150}, {"u2", 106}, {"d1", 72}, {"d2", 91}}) {
            g.addProperty((String) e[0], (Number) e[1]);
        }
        g.add("w", winners(waiting || over ? round : round - 1));
        clock(at);
        g.add("o", fight(waiting ? 0f : at, round == 1 ? "pink" : "orange", random));

        JsonObject me = players.getAsJsonObject(String.valueOf(CrownState.selfId()));
        if (me == null || waiting) return;
        int kills = 0;
        for (float k : MY_KILLS) if (at > k) kills++;
        me.addProperty("k", kills);
        if (at >= MY_END) me.addProperty("pl", 7);
    }

    private static JsonArray winners(int rounds) {
        JsonArray w = new JsonArray();
        for (int i = 0; i < rounds; i++) w.add(i == 0 ? "pink" : "orange");
        return w;
    }

    private static void clock(float at) {
        float left = seconds(at);
        JsonObject o = new JsonObject();
        if (left >= 0) {
            o.addProperty("left", Math.round(left * 1000));
            o.addProperty("total", 240_000);
            o.addProperty("run", false);
        }
        CrownState.accept("timer", o.toString());
    }

    private static float seconds(float at) {
        if (at < 4f) return 214f - at;
        if (at < 9f) return 210f - (at - 4f) * 12f;
        if (at < OVERTIME) return 150f - (at - 9f) * 25f;
        if (at < BREAK) return -1f;
        return at < NEXT ? 30f - (at - BREAK) : 20f - (at - NEXT);
    }

    /** Everybody's end is drawn from the same seed, so the same teams fall in the same order every time. */
    private static JsonArray fight(float at, String best, Random random) {
        float closing = Math.max(0f, SkyBattleArena.walls(at < BREAK ? Math.max(0f, seconds(at)) : 240f));
        List<Demo.Member> order = new ArrayList<>(Demo.roster());
        Collections.shuffle(order, random);
        order.sort((a, b) -> Boolean.compare(a.team.equals(best), b.team.equals(best)));
        Map<String, Integer> alive = new HashMap<>();
        for (Demo.Member m : order) alive.merge(m.team, 1, Integer::sum);
        JsonArray wiped = new JsonArray();
        int i = 0;
        for (Demo.Member m : order) {
            boolean me = m.id.equals(CrownState.selfId());
            float end = me ? MY_END : 1.2f + i * 0.42f;
            boolean out = at > end && !(m.team.equals(best) && i > order.size() - 3);
            m.status = out ? "out" : "alive";
            if (out && alive.merge(m.team, -1, Integer::sum) == 0) wiped.add(m.team);
            double angle = i * 0.9 + at * 0.05, far = (me ? 0.78 + 0.3 * Math.sin(at * 0.9) : 0.2 + (i % 7) * 0.1) * closing * 90;
            PLACES.put(m.id, new Vec3(Math.cos(angle) * far, 98 + (i % 5 - 2) * 9 * closing + 4 * Math.sin(at + i), Math.sin(angle) * far));
            i++;
        }
        if (at >= BREAK) wiped.add(best);
        return wiped;
    }
}
