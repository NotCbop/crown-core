package com.github.NGoedix.videoplayer.hud.games;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** A few small builds and a pretend team working on them, for the demo scenes. Written the way the plugin sends them. */
final class BuildMartSamples {

    /** Seconds after which the pretend teams start over. */
    private static final float LOOP = 26f;
    private static final float DONE = 2.4f;

    /** Which way the server plays it; SECRET is the last game of an event, whose scores are not sent. */
    enum Kind { BLUEPRINT, CLASSIC, SECRET }

    /** One pretend stretch of work on a plot. */
    private record Job(int plot, String build, float from, float to, float startAt, float endAt) {}

    private static final List<Job> JOBS = List.of(
            new Job(1, "cottage", 0.42f, 1f, 0f, 7f), new Job(1, "campsite", 0f, 0.7f, 11f, LOOP),
            new Job(2, "cherry_tree", 0.1f, 1f, 0f, 14f), new Job(2, "well", 0f, 0.5f, 18f, LOOP),
            new Job(3, "well", 0f, 1f, 3f, 12f), new Job(3, "lighthouse", 0f, 0.8f, 15.5f, LOOP),
            new Job(4, "crown", 0f, 1f, 6f, 20f));

    private static final Map<String, Sample> ALL = Map.of("cottage", cottage(), "cherry_tree", cherryTree(), "well", well(),
            "lighthouse", lighthouse(), "campsite", campsite(), "crown", crown());

    private BuildMartSamples() {}

    static void fill(JsonObject g, JsonObject teams, JsonObject players, Random random, float seconds, Kind kind) {
        boolean classic = kind == Kind.CLASSIC;
        float t = seconds % LOOP;
        g.addProperty("v", classic ? "n" : "bp");
        JsonObject layouts = new JsonObject();
        ALL.forEach((id, s) -> layouts.add(id, s.json(id.equals("crown"), classic)));
        g.add("b", layouts);

        int before = 3 + 5 * (int) (seconds / LOOP);
        for (String id : teams.keySet()) {
            JsonObject team = teams.getAsJsonObject(id);
            // The other teams are at another point of the same story.
            float at = id.equals("blue") ? t : (t + 1 + random.nextInt((int) LOOP - 1)) % LOOP;
            JsonObject lots = new JsonObject();
            int built = before;
            for (Job job : JOBS) {
                if (classic && job.plot == 4) continue;
                if (job.to >= 1f && at >= job.endAt) built++;
                if (at < job.startAt || at >= job.endAt + (job.to >= 1f ? DONE : 0f)) continue;
                lots.add(String.valueOf(job.plot), lot(job, at));
            }
            team.add("l", lots);
            if (kind != Kind.SECRET) team.addProperty("n", built);
        }
        int plot = 1;
        for (String id : players.keySet()) {
            // Two of every four stand at a plot, and walk on to the next one now and then.
            if (plot % 2 == 1) players.getAsJsonObject(id).addProperty("at", 1 + (plot / 2 + (int) (t / 6f)) % 3);
            plot++;
        }
    }

    private static JsonObject lot(Job job, float t) {
        JsonObject lot = new JsonObject();
        lot.addProperty("b", job.build);
        if (t >= job.endAt) {
            lot.addProperty("d", 1);
            return lot;
        }
        // A golden blueprint is built from memory: the server does not say how far it is.
        if (job.plot == 4) return lot;
        float p = job.from + (job.to - job.from) * (t - job.startAt) / (job.endAt - job.startAt);
        lot.addProperty("p", Math.min(99, (int) (p * 100)));
        return lot;
    }

    // ---- the builds ----

    private static Sample cottage() {
        Sample s = new Sample("Cottage", 4).floor("grass_block").fill(1, 0, 5, 5, 0, 5, "cobblestone");
        s.fill(1, 1, 1, 5, 3, 5, "white_terracotta").clear(2, 1, 2, 4, 3, 4);
        for (int x : new int[]{1, 5}) for (int z : new int[]{1, 5}) s.fill(x, 1, z, x, 3, z, "spruce_log");
        s.set(3, 1, 5, "spruce_door[facing=south,half=lower]").set(3, 2, 5, "spruce_door[facing=south,half=upper]");
        s.set(5, 2, 3, "light_blue_stained_glass");
        for (int i = 0; i < 3; i++) {
            s.fill(0, 3 + i, 6 - i, 6, 3 + i, 6 - i, "brick_stairs[facing=north]").fill(0, 3 + i, i, 6, 3 + i, i, "brick_stairs[facing=south]");
        }
        s.fill(1, 4, 2, 5, 4, 4, "white_terracotta").set(3, 5, 3, "white_terracotta").fill(0, 6, 3, 6, 6, 3, "brick_slab");
        return s.fill(0, 5, 3, 6, 5, 3, "bricks").set(2, 1, 6, "azalea").set(5, 1, 6, "azalea");
    }

    private static Sample cherryTree() {
        Sample s = new Sample("Cherry tree", 2).floor("grass_block").set(5, 0, 5, "moss_block").set(1, 0, 2, "moss_block");
        s.fill(1, 4, 1, 5, 5, 5, "cherry_leaves").fill(2, 6, 2, 4, 6, 4, "cherry_leaves").fill(0, 4, 2, 6, 4, 4, "cherry_leaves");
        s.fill(2, 4, 0, 4, 4, 6, "cherry_leaves").clear(1, 5, 1, 1, 5, 1).clear(5, 5, 5, 5, 5, 5).clear(5, 5, 1, 5, 5, 1).clear(1, 5, 5, 1, 5, 5);
        s.fill(3, 1, 3, 3, 4, 3, "cherry_log").set(4, 3, 3, "cherry_log[axis=x]");
        return s.set(5, 1, 4, "pink_tulip").set(1, 1, 5, "azalea").set(4, 1, 5, "oak_fence");
    }

    private static Sample well() {
        Sample s = new Sample("Wishing well", 3).floor("grass_block").fill(2, 0, 2, 4, 0, 6, "gravel");
        s.fill(1, 1, 1, 5, 1, 5, "stone_bricks").clear(2, 1, 2, 4, 1, 4).fill(2, 1, 2, 4, 1, 4, "blue_stained_glass");
        for (int x : new int[]{1, 5}) for (int z : new int[]{1, 5}) s.fill(x, 2, z, x, 3, z, "oak_fence");
        s.fill(1, 4, 5, 5, 4, 5, "dark_oak_stairs[facing=north]").fill(1, 4, 1, 5, 4, 1, "dark_oak_stairs[facing=south]");
        return s.fill(1, 4, 2, 5, 4, 4, "dark_oak_planks").fill(2, 5, 3, 4, 5, 3, "dark_oak_slab").set(3, 3, 3, "lantern[hanging=true]");
    }

    private static Sample lighthouse() {
        Sample s = new Sample("Lighthouse", 5).floor("sand").fill(1, 0, 1, 5, 0, 5, "stone");
        for (int y = 1; y <= 4; y++) s.fill(2, y, 2, 4, y, 4, y % 2 == 1 ? "white_concrete" : "red_concrete");
        s.fill(1, 1, 1, 5, 1, 5, "stone_brick_slab").fill(2, 1, 2, 4, 1, 4, "white_concrete");
        s.set(3, 5, 3, "glowstone").set(2, 5, 2, "iron_bars").set(4, 5, 4, "iron_bars").set(2, 5, 4, "iron_bars").set(4, 5, 2, "iron_bars");
        return s.fill(2, 6, 2, 4, 6, 4, "red_nether_brick_slab");
    }

    private static Sample campsite() {
        Sample s = new Sample("Campsite", 3).floor("podzol").set(5, 1, 5, "campfire").set(3, 1, 5, "spruce_log[axis=x]").set(5, 1, 3, "stripped_spruce_log[axis=z]");
        for (int i = 0; i < 3; i++) {
            s.fill(i, 1 + i, 0, i, 1 + i, 4, "orange_wool").fill(4 - i, 1 + i, 0, 4 - i, 1 + i, 4, "orange_wool");
        }
        return s.set(6, 1, 0, "barrel").set(6, 2, 0, "lantern").set(6, 1, 1, "hay_block");
    }

    /** Golden: the server keeps what it looks like to itself. */
    private static Sample crown() {
        return new Sample("Crown", 7);
    }

    /** A 7x7x7 build under construction. */
    private static final class Sample {
        private final String name;
        private final int stars;
        private final String[] cells = new String[343];

        Sample(String name, int stars) {
            this.name = name;
            this.stars = stars;
        }

        Sample set(int x, int y, int z, String block) {
            cells[BuildMartModel.index(x, y, z)] = block;
            return this;
        }

        Sample fill(int x0, int y0, int z0, int x1, int y1, int z1, String block) {
            for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) set(x, y, z, block);
            return this;
        }

        Sample clear(int x0, int y0, int z0, int x1, int y1, int z1) {
            return fill(x0, y0, z0, x1, y1, z1, null);
        }

        Sample floor(String block) {
            return fill(0, 0, 0, 6, 0, 6, block);
        }

        JsonObject json(boolean golden, boolean classic) {
            List<String> palette = new ArrayList<>();
            StringBuilder text = new StringBuilder();
            for (int i = 0, run = 1; i < cells.length; i++, run++) {
                if (i + 1 < cells.length && java.util.Objects.equals(cells[i], cells[i + 1])) continue;
                if (cells[i] != null && !palette.contains(cells[i])) palette.add(cells[i]);
                if (run > 1) text.append(run);
                text.append(cells[i] == null ? '.' : BuildMartModel.LETTERS.charAt(palette.indexOf(cells[i])));
                run = 0;
            }
            JsonObject o = new JsonObject();
            o.addProperty("n", name);
            if (!classic) o.addProperty("s", stars);
            if (golden) {
                o.addProperty("au", 1);
                return o;
            }
            JsonArray p = new JsonArray();
            palette.forEach(p::add);
            o.add("p", p);
            o.addProperty("c", text.toString());
            return o;
        }
    }
}
