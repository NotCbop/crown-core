package com.github.NGoedix.videoplayer.cutscene;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A scene as the server describes it. Times are ticks, and tick 1 is the start (0 seconds).
 *
 * @param from  where it begins and {@code to} where it ends, both can be cut shorter than the scene is
 * @param total how far the timeline goes: a bit past the end, so things can be added there
 */
record CutsceneScene(String name, int length, int total, int from, int to, List<Cam> cams, List<Line> lines, List<Actor> actors) {

    /** @param mode cut, smooth, glide or linear; {@code look} is the character it turns with, or empty */
    record Cam(int tick, String mode, String look) {}

    /** {@code until} is when the subtitle goes away. */
    record Line(int tick, int until, String actor, String sound, String text) {}

    /** Stands at its first position until {@code offset}, then moves for {@code frames} ticks. */
    record Actor(String name, int offset, int frames) {}

    static CutsceneScene parse(JsonObject o) {
        List<Cam> cams = new ArrayList<>();
        for (JsonObject c : objects(o, "cams")) cams.add(new Cam(number(c, "t"), text(c, "mode"), text(c, "look")));
        List<Line> lines = new ArrayList<>();
        for (JsonObject l : objects(o, "lines")) {
            lines.add(new Line(number(l, "t"), number(l, "until"), text(l, "actor"), text(l, "sound"), text(l, "text")));
        }
        List<Actor> actors = new ArrayList<>();
        for (JsonObject a : objects(o, "actors")) {
            actors.add(new Actor(text(a, "name"), number(a, "offset"), number(a, "frames")));
        }
        return new CutsceneScene(text(o, "name"), number(o, "length"),
                Math.max(20, number(o, "total")), number(o, "from"), number(o, "to"), List.copyOf(cams), List.copyOf(lines), List.copyOf(actors));
    }

    private static List<JsonObject> objects(JsonObject o, String key) {
        List<JsonObject> all = new ArrayList<>();
        JsonElement e = o.get(key);
        if (e instanceof JsonArray array) for (JsonElement x : array) all.add(x.getAsJsonObject());
        return all;
    }

    static String text(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    static int number(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? 0 : (int) Math.round(e.getAsDouble());
    }

    /** The same rule as {@code cutSeconds()} in the script: tick 1 is second 0, tick 10 is half a second. */
    static String seconds(double tick) {
        long t = Math.round(tick);
        if (t <= 1) return "0";
        String s = String.format(Locale.ROOT, "%.2f", t / 20.0);
        return s.endsWith("0") ? s.replaceAll("\\.?0+$", "") : s;
    }
}
