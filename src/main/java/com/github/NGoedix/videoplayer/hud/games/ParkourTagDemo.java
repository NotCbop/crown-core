package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.Teams;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** A pretend game of Parkour Tag at about four times the real speed: pick, countdown, chase, result, next round. */
final class ParkourTagDemo {

    enum Start { ROUND, RUN, END, BREAK }

    private static final float PICK = 5f, READY = 6.5f, LIVE = 22f, ROUND = 26f;
    private static final int[][] PAIRS = {{1, 8}, {2, 3}, {4, 5}, {6, 7}, {9, 10}};
    private static final String[] MET = {"yellowW", "greenL", "pinkD", "cyanW", "orangeL", "limeW", "aquaW", "purpleL"};
    private static final int ROUNDS = 9;

    private Start start = Start.ROUND;
    private Start next = Start.ROUND;

    /** How the demo begins that is started next. */
    void next(Start start) {
        next = start;
    }

    void fill(JsonObject g, JsonObject teams, JsonObject players, float t) {
        if (t < 0.05f) {
            start = next;
            next = Start.ROUND;
        }
        float at = t + switch (start) {
            case ROUND -> 0f;
            case RUN -> ROUND + READY;
            case END -> LIVE - 3f;
            case BREAK -> READY;
        };
        int round = (int) (at / ROUND);
        float s = at % ROUND;
        String stage = s < PICK ? "pick" : s < READY ? "ready" : s < LIVE ? "live" : "end";
        g.addProperty("st", stage);
        g.addProperty("of", ROUNDS);
        float clock = s < READY ? 0f : Math.min(60f, (s - READY) / (LIVE - READY) * 60f);
        if (stage.equals("live")) timer(60f - clock, 60);
        else timer(s < READY ? 25f - s : 35f - (s - LIVE), 35);
        for (int i = 0; i < PAIRS.length; i++) {
            // On the break round your team and the reds sit out.
            if (start == Start.BREAK && i == 0) continue;
            arena(teams, players, PAIRS[i][0] - 1, PAIRS[i][1] - 1, i, round, s, stage, clock);
        }
        road(teams, round);
    }

    private void arena(JsonObject teams, JsonObject players, int one, int two, int index, int round, float s, String stage, float clock) {
        Random random = new Random(index * 31L + round * 7L + 5);
        String a = id(one), b = id(two);
        float[] byA = tags(random, index, round, true), byB = tags(random, index, round, false);
        float doneA = side(players, b, byA, s, stage, clock, index, round, true);
        float doneB = side(players, a, byB, s, stage, clock, index, round, false);
        teams.getAsJsonObject(a).addProperty("o", b);
        teams.getAsJsonObject(b).addProperty("o", a);
        boolean over = stage.equals("end") || clock >= Math.min(doneA, doneB) && stage.equals("live");
        if (!over) return;
        boolean draw = doneA > 60f && doneB > 60f;
        teams.getAsJsonObject(a).addProperty("w", draw ? "D" : doneA < doneB ? "W" : "L");
        teams.getAsJsonObject(b).addProperty("w", draw ? "D" : doneB < doneA ? "W" : "L");
    }

    /** Seconds at which a team's three runners are caught; over 60 means never. */
    private static float[] tags(Random random, int index, int round, boolean first) {
        if (index == 0) {
            // Your own arena: first you win a close hunt, then you outlast one.
            if (round % 2 == 0) return first ? new float[]{17f, 38f, 99f} : new float[]{12f, 14.5f, 41f};
            return first ? new float[]{9f, 33f, 99f} : new float[]{21f, 46f, 99f};
        }
        float at = 6f + random.nextFloat() * 14f;
        float[] out = new float[3];
        for (int i = 0; i < 3; i++) {
            out[i] = at;
            at += 5f + random.nextFloat() * 19f;
        }
        return out;
    }

    /** @return when the last runner of this team is caught */
    private float side(JsonObject players, String team, float[] tags, float s, String stage, float clock, int index, int round, boolean preyFirst) {
        List<Demo.Member> members = new ArrayList<>();
        for (Demo.Member m : Demo.roster()) if (m.team.equals(team)) members.add(m);
        // You hunt in the first round and run in the second.
        int hunter = index == 0 && preyFirst ? (round % 2 == 0 ? 0 : 2) : (round + index) % 4;
        boolean picked = s > (preyFirst ? 2.8f : 1.6f + index * 0.4f);
        int n = 0;
        for (int i = 0; i < members.size(); i++) {
            Demo.Member m = members.get(i);
            JsonObject p = players.getAsJsonObject(m.id.toString());
            if (index == 0 && preyFirst) hunts(m, p, Math.max(0, 4 - (i * 2 + round) % 5 - (picked && i == hunter ? 1 : 0)), stage);
            m.status = "alive";
            if (!picked) continue;
            p.addProperty("r", i == hunter ? "h" : "r");
            if (i == hunter) continue;
            float tag = tags[n++ % tags.length];
            if (clock >= tag && !stage.equals("pick")) {
                p.addProperty("d", Math.round(tag * 1000f));
                m.status = "out";
            }
        }
        return Math.max(tags[0], Math.max(tags[1], tags[2]));
    }

    /** Told to their own team only, and next to their hearts, as on the server. */
    private static void hunts(Demo.Member m, JsonObject p, int left, String stage) {
        if (stage.equals("pick")) p.addProperty("hl", left);
        String word = !stage.equals("pick") ? "" : left == 1 ? "1 hunt left" : left + " hunts left";
        CrownState.accept("vitals", "{\"" + m.id + "\":[20,20,0,\"" + word + "\"]}");
    }

    private static void road(JsonObject teams, int round) {
        int k = 0;
        for (Teams.Look look : Teams.all()) {
            JsonArray past = new JsonArray();
            for (int i = 0; i < Math.min(ROUNDS - 1, 3 + round); i++) past.add(MET[(i + k) % MET.length]);
            teams.getAsJsonObject(look.id()).add("rd", past);
            k++;
        }
    }

    private static String id(int index) {
        int i = 0;
        for (Teams.Look look : Teams.all()) if (i++ == index) return look.id();
        return "red";
    }

    /** The demo's shared clock runs two minutes; this game needs its own. */
    private static void timer(float left, int total) {
        JsonObject o = new JsonObject();
        o.addProperty("left", Math.round(Math.max(0f, left) * 1000f));
        o.addProperty("total", total * 1000);
        o.addProperty("run", true);
        o.addProperty("label", total == 60 ? "Time left" : "Next round in");
        CrownState.accept("timer", o.toString());
    }
}
