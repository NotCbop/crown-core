package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.state.Teams;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.Random;

/** A made-up race of ten teams, played about twenty times too fast; the still scenes run at the real pace. */
final class GridRunnersDemo {

    /** Seconds into the race of the still scenes. */
    static final float IN_ROOM = 262f, AT_DOOR = 280.4f, AFTER = 640f;

    private static final String[] ROOMS = {"Paint", "Frozen Cows", "Hey! Watch Out! Piston", "Beach Bridge", "Ravager's Temple",
            "Canal", "Pride Dig", "Light Drop"};
    private static final String[] TASKS = {"Hit the targets!", "Search the room!", "Find the key!", "Find the key!", "Defeat the mobs!",
            "Find the key!", "Search the room!", "Light the lamps!"};
    private static final int[] DOORS = {1, 2, 4, 1, 2, 4, 1, 2, 1};
    private static final float FAST = 21f, COUNTDOWN = 45f, GAME = 585f, LOOP = 700f, GATHER = 7f, SPRINT = 14f;

    private float still = -1f, next = -1f, lastT = -1f;

    /** The next demo starts here instead of running through the whole race. */
    void startAt(float raceSeconds) {
        next = raceSeconds;
    }

    void fill(JsonObject g, JsonObject teams, Random random, float t) {
        if (next >= 0f || t < lastT) {
            still = next;
            next = -1f;
        }
        lastT = t;
        float clock = still < 0f ? t * FAST % LOOP - COUNTDOWN : still == 0f ? -1f : still + t;
        boolean over = clock >= GAME;
        clock = Math.min(clock, GAME);

        g.addProperty("c", Math.max(0, Math.round(clock * 1000)));
        if (over) g.addProperty("e", true);
        int cleared = 0;
        for (Teams.Look look : Teams.all()) {
            JsonObject lane = teams.getAsJsonObject(look.id());
            run(lane, random, clock, look.number());
            if (lane.has("n")) cleared = Math.max(cleared, lane.get("n").getAsInt());
        }
        g.add("r", known(ROOMS, cleared));
        g.add("h", known(TASKS, cleared));
        JsonArray doors = new JsonArray();
        for (int i = 0; i < DOORS.length; i++) doors.add(i <= cleared ? DOORS[i] : 0);
        g.add("d", doors);
    }

    /** What the server tells: only rooms that somebody has cleared. */
    private static JsonArray known(String[] values, int cleared) {
        JsonArray a = new JsonArray();
        for (int i = 0; i < values.length; i++) a.add(i < cleared ? values[i] : "");
        return a;
    }

    /** Plays one team's race from the start up to {@code clock}. */
    private static void run(JsonObject o, Random random, float clock, int number) {
        float at = GATHER, skill = number == 8 ? 0.94f : 0.82f + random.nextFloat() * 0.42f, last = 0f;
        float[] takes = new float[ROOMS.length];
        for (int i = 0; i < takes.length; i++) takes[i] = (34f + random.nextFloat() * 34f) * skill;
        if (clock < 0f) {
            o.addProperty("s", "w");
            return;
        }
        JsonArray splits = new JsonArray();
        String state = "p";
        int room = 0;
        float start = 0f, progress = 0f, gathering = clock / GATHER;
        for (int i = 0; i < takes.length && clock >= at; i++) {
            room = i + 1;
            start = at;
            if (clock < at + takes[i]) {
                state = "r";
                progress = (clock - at) / takes[i];
                break;
            }
            state = "p";
            splits.add(Math.round(takes[i] * 1000));
            last = at + takes[i];
            gathering = (clock - last) / GATHER;
            at = last + GATHER;
        }
        if (splits.size() == takes.length && clock >= at) {
            room = takes.length + 1;
            state = clock >= at + SPRINT + number * 0.3f ? "d" : "f";
            if (state.equals("d")) {
                last = at + SPRINT + number * 0.3f;
                o.addProperty("tt", Math.round(last * 1000));
            }
        }
        o.addProperty("s", state);
        o.addProperty("r", room);
        o.addProperty("n", splits.size());
        o.addProperty("l", Math.round(last * 1000));
        if (!splits.isEmpty()) o.add("sp", splits);
        if (state.equals("r")) {
            o.addProperty("b", Math.round(start * 1000));
            // solved in steps, like lamps or targets
            o.addProperty("p", (int) (progress * 9f) * 11);
        }
        if (state.equals("p")) {
            o.addProperty("m", 4);
            o.addProperty("w", Math.min(4, (int) (gathering * 4.4f)));
        }
    }
}
