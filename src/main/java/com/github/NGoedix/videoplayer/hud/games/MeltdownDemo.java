package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;

/** Forty seconds of a pretend Meltdown round, over and over: a melting room, a freeze, a thaw, the win. */
final class MeltdownDemo {

    /** What a scene shows; {@code scene} is the end of its id. */
    enum Show {
        ROUND(null, ""),
        BREAK("break", "between rounds"),
        WAIT("wait", "before the first round");

        final String scene, title;

        Show(String scene, String title) {
            this.scene = scene;
            this.title = title;
        }
    }

    private static final float LOOP = 40f;
    /** Room by room, with the second each one is entered. */
    private static final float[][] PATH = {{11, 0}, {27, 13}, {28, 20}, {31, 32}};
    private static final float[][] MATE = {{24, 0}, {29, 6}};

    private MeltdownDemo() {}

    static void fill(Show show, JsonObject g, JsonObject teams, JsonObject players, float t) {
        float s = t % LOOP, clock = CrownState.timer().left() / 1000f;
        switch (show) {
            case ROUND -> round(g, teams, players, s, clock);
            case BREAK -> {
                round(g, teams, players, 38f, clock);
                phase("break", 2);
            }
            case WAIT -> {
                for (Demo.Member m : Demo.roster()) m.status = "alive";
                phase("countdown", 1);
            }
        }
    }

    private static void round(JsonObject g, JsonObject teams, JsonObject players, float s, float clock) {
        JsonObject melting = new JsonObject();
        JsonArray shut = new JsonArray();
        melt(melting, shut, 1, 10, s + 90, clock);
        melt(melting, shut, 11, 18, s + 42, clock);
        melt(melting, shut, 19, 22, s + 20, clock);
        melt(melting, shut, 23, 26, s - 7, clock);
        melt(melting, shut, 27, 30, s - 25, clock);
        g.add("r", melting);
        g.add("x", shut);
        g.addProperty("o", s < 30 ? 1 : 2);
        if (s > 36) g.addProperty("w", "blue");

        List<Demo.Member> blue = Demo.roster().stream().filter(m -> m.team.equals("blue")).toList();
        JsonObject vitals = new JsonObject();
        for (int i = 0; i < blue.size(); i++) {
            Demo.Member m = blue.get(i);
            JsonObject p = players.getAsJsonObject(m.id.toString());
            float froze = i == 0 ? 21 : i == 1 ? 8 : 100, heater = i == 0 ? 25 : 12;
            m.status = i == 2 && s > 16 || i == 3 ? "out" : "alive";
            String extra = "";
            if (s > froze && s < heater + (i == 0 ? 5 : 10)) {
                p.addProperty("z", 1);
                int heat = (int) (Math.max(0f, s - heater) * (i == 0 ? 20 : 10)) / 5 * 5;
                extra = (s > heater ? "warming" : "frozen") + (heat > 0 ? " " + heat + "%" : "");
            }
            double[] at = i == 0 ? walk(PATH, s) : i == 1 ? walk(MATE, s) : MeltdownArena.middle(28);
            JsonArray a = new JsonArray();
            a.add(at[0]);
            a.add(at[1]);
            p.add("at", a);
            p.addProperty("pl", i == 3 ? 17 : i == 2 ? 6 : 1);
            if (i == 0) p.addProperty("f", 5 + (int) (s / 9));
            JsonArray v = new JsonArray();
            v.add(20);
            v.add(20);
            v.add(0);
            v.add(extra);
            vitals.add(m.id.toString(), v);
        }
        CrownState.accept("vitals", vitals.toString());
        teams.getAsJsonObject("blue").addProperty("c", 3 + (int) (s / 5));
    }

    private static void melt(JsonObject melting, JsonArray shut, int from, int to, float elapsed, float clock) {
        for (int room = from; room <= to; room++) {
            if (elapsed >= MeltdownArena.SHUT) shut.add(room);
            else if (elapsed > 0) melting.addProperty(Integer.toString(room), clock + elapsed);
        }
    }

    /** Four seconds from one room to the next, then a stay. */
    private static double[] walk(float[][] path, float s) {
        double[] at = MeltdownArena.middle((int) path[0][0]);
        for (int i = 1; i < path.length; i++) {
            float k = Math.max(0f, Math.min(1f, (s - path[i][1] + 4f) / 4f));
            double[] to = MeltdownArena.middle((int) path[i][0]);
            at = new double[]{at[0] + (to[0] - at[0]) * k, at[1] + (to[1] - at[1]) * k};
        }
        return at;
    }

    /** The demo event always says "live"; these scenes are about the other parts of a game. */
    private static void phase(String phase, int round) {
        CrownState.accept("event", """
                {"id":"demo","name":"Crown Championship 9","phase":"%s","game":"md","num":5,"of":8,"mult":2,
                "map":"Remix","round":%d,"rounds":3,"played":["ar","bb","hitw","tgttos"]}""".formatted(phase, round));
    }

    /** Pretend players are not in the world, so their place comes with the demo data. */
    static double[] position(GameData.Bag bag) {
        List<String> at = bag.strings("at");
        return at.size() == 2 ? new double[]{Double.parseDouble(at.get(0)), Double.parseDouble(at.get(1))} : null;
    }
}
