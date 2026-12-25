package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeSet;
import java.util.UUID;

/** Forty pretend runs over a pretend course, about half a minute long and then from the start again. */
final class ParkourWarriorDemo {

    private static final String[] THEMES = {"Farm", "Candy", "Mesa", "Industrial", "Downtown"};
    private static final String[] BONUS = {"Invasion", "The Bamboo Swingset", "The Market", "Cloud Temple", "Jungle Junction",
            "The Graveyard", "The Bubbles", "Town Hops", "The Library", "Alpine Lift", "The Loud Clouds", "Plebs Silo",
            "Sand Hops", "Cherry Totem", "Stairway to Hell"};
    private static final int[] BONUS_TIER = {1, 1, 2, 1, 2, 3, 1, 2, 3, 1, 3, 3, 1, 3, 3};
    private static final String[] ENDING = {"Tundra", "The Beehive", "The Narrow Swings", "Dangling Chains", "The Oak Sanctum", "The Final Tower"};
    private static final int[] WORTH = {5, 10, 15};
    private static final float LOOP = 36f;

    /** One stretch of a run, from {@code at} seconds on. */
    private record Step(float at, String level, int main, int bonus, int tries, int took, int ending) {}

    private static final Map<UUID, List<Step>> RUNS = new HashMap<>();
    private static float skip, nextSkip;
    private static boolean overtime, nextOvertime;

    private ParkourWarriorDemo() {}

    /** Begins {@code seconds} into the run. */
    static void start(float seconds, boolean inOvertime) {
        nextSkip = seconds;
        nextOvertime = inOvertime;
        Demo.start("pkw");
    }

    static void fill(JsonObject g, JsonObject teams, JsonObject players, float t) {
        if (t < 0.1f) {
            skip = nextSkip;
            overtime = nextOvertime;
            nextSkip = 0f;
            nextOvertime = false;
            RUNS.clear();
        }
        // the overtime scene is about one decision, so it runs in slow motion
        float now = overtime ? skip + t * 0.25f : (t + skip) % LOOP;
        TreeSet<String> reached = new TreeSet<>();
        int finished = 0;
        for (String key : players.keySet()) {
            UUID id = UUID.fromString(key);
            boolean me = id.equals(CrownState.selfId());
            Random random = new Random(id.getLeastSignificantBits());
            List<Step> run = RUNS.computeIfAbsent(id, k -> me ? mine() : route(random));
            Step step = run.getFirst();
            for (Step s : run) {
                if (s.at() > now) break;
                step = s;
                reached.add(s.level());
            }
            JsonObject p = players.getAsJsonObject(key);
            p.addProperty("l", step.level());
            p.addProperty("m", step.main());
            p.addProperty("b", step.bonus());
            if (step.tries() > 1) p.addProperty("a", step.tries());
            if (step.took() > 0) p.addProperty("s", step.took());
            if (step.level().startsWith("b") && !step.level().endsWith("p")) p.addProperty("v", WORTH[step.level().charAt(3) - '1']);
            if (step.ending() > 0) {
                p.addProperty("f", step.ending());
                p.addProperty("o", me ? 3 : 4 + finished++);
                p.addProperty("c", 6);
            }
            if (me) {
                p.addProperty("pb", 22);
                if (overtime && t > 6f) {
                    p.addProperty("x", 1);
                    p.addProperty("c", 9);
                }
            }
        }
        JsonArray themes = new JsonArray();
        for (String theme : THEMES) themes.add(theme);
        g.add("th", themes);
        for (String team : teams.keySet()) teams.getAsJsonObject(team).add("lv", names(reached));
        if (overtime) g.addProperty("ot", 1);
    }

    private static JsonObject names(TreeSet<String> reached) {
        JsonObject out = new JsonObject();
        for (String level : reached) {
            if (level.length() != 4 || level.endsWith("p") || level.startsWith("m")) continue;
            int path = level.charAt(1) - '1', step = level.charAt(3) - '1';
            JsonArray entry = new JsonArray();
            entry.add(level.startsWith("b") ? BONUS[path * 3 + step] : ENDING[path * (path + 1) / 2 + step]);
            entry.add(level.startsWith("b") ? BONUS_TIER[path * 3 + step] : path + 1);
            out.add(level, entry);
        }
        return out;
    }

    /** Yours: a whole bonus path with a few falls, one given up halfway, and the hard ending. */
    private static List<Step> mine() {
        Route r = new Route(1.0f);
        r.main(1);
        r.bonus(2, 3, 2);
        r.main(2);
        r.bonus(3, 1, 0);
        r.main(3);
        r.main(4);
        r.main(5);
        r.ending(3);
        return r.steps;
    }

    private static List<Step> route(Random random) {
        Route r = new Route(0.9f + random.nextFloat() * 0.9f);
        r.time = random.nextFloat() * 1.5f;
        for (int path = 1; path <= 5; path++) {
            if (random.nextInt(100) < 45) r.bonus(path, 1 + random.nextInt(3), 0);
            r.main(path);
        }
        r.ending(1 + random.nextInt(3));
        return r.steps;
    }

    private static final class Route {
        final List<Step> steps = new ArrayList<>();
        final float pace;
        float time = 1.2f;
        int main, bonus;

        Route(float pace) {
            this.pace = pace;
            steps.add(new Step(0f, "", 0, 0, 1, 0, 0));
        }

        private void add(String level, int tries, int took, int ending, float seconds) {
            steps.add(new Step(time, level, main, bonus, tries, took, ending));
            time += seconds * pace;
        }

        void main(int path) {
            for (int i = 1; i <= 3; i++) {
                add("m" + path + "-" + i, 1, i == 1 ? 0 : 14200 + 1300 * i * path, 0, 0.8f);
                main |= 1 << (path - 1) * 3 + i - 1;
            }
            add("m" + path + "-f", 1, 17800, 0, 0.9f);
        }

        /** {@code falls} happen on the second level; stopping before the third is done means taking the scroll back. */
        void bonus(int path, int levels, int falls) {
            for (int i = 1; i <= levels; i++) {
                add("b" + path + "-" + i, 1, i == 1 ? 0 : 23400 + 4100 * i, 0, 1f);
                if (i == 2) for (int f = 1; f <= falls; f++) add("b" + path + "-" + i, f + 1, 0, 0, 1.8f);
                if (i < levels || levels == 3) bonus |= 1 << (path - 1) * 3 + i - 1;
            }
            add(levels == 3 ? "b" + path + "-p" : "i" + path, 1, levels == 3 ? 64200 : 0, 0, 0.8f);
        }

        void ending(int kind) {
            for (int i = 1; i <= kind; i++) add("e" + kind + "-" + i, 1, i == 1 ? 0 : 31500, 0, 1f);
            add("e" + kind + "-p", 1, 42700, kind, 60f);
        }
    }
}
