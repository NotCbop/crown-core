package com.github.NGoedix.videoplayer.state;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * What the server says about the game being played, as loose keys: some about the whole game, some per team, some per
 * player. Each game's plugin collector and HUD agree on their own keys. Missing keys read as the fallback, never throw.
 */
public final class GameData {

    public static final GameData EMPTY = new GameData("", new JsonObject());

    private final String id;
    private final JsonObject root;
    private final long receivedAt = net.minecraft.util.Util.getMillis();

    public GameData(String id, JsonObject root) {
        this.id = id;
        this.root = root;
    }

    /** The game id ("skb"), or "" when no game is on. */
    public String id() {
        return id;
    }

    public long receivedAt() {
        return receivedAt;
    }

    /** Keys about the whole game. */
    public Bag all() {
        return bag("g");
    }

    /** Keys about one team ("red"). */
    public Bag team(String team) {
        return bag("t", team);
    }

    /** Keys about one player. */
    public Bag player(UUID player) {
        return bag("p", player == null ? "" : player.toString());
    }

    public Bag me() {
        return player(CrownState.selfId());
    }

    private Bag bag(String... path) {
        JsonObject o = root;
        for (String key : path) {
            JsonElement e = o == null ? null : o.get(key);
            o = e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
        }
        return new Bag(o == null ? new JsonObject() : o);
    }

    /** Forgiving reads from one JSON object. */
    public record Bag(JsonObject json) {
        /** Longer than any sentence the plugin sends. */
        private static final int MAX_TEXT = 400, MAX_ITEMS = 2000;

        /** One line without colour codes: a name must not be able to restyle or break the layout around it. */
        private static String text(String s) {
            if (s.length() > MAX_TEXT) s = s.substring(0, MAX_TEXT);
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c < ' ' || c == '\u00A7' || c == '\u007F') return s.replaceAll("\u00A7.?", "").replaceAll("\\p{Cntrl}", " ");
            }
            return s;
        }

        public boolean has(String key) {
            return json.has(key) && !json.get(key).isJsonNull();
        }

        public int i(String key, int fallback) {
            return Math.clamp(l(key, fallback), Integer.MIN_VALUE, Integer.MAX_VALUE);
        }

        public long l(String key, long fallback) {
            return Math.round(d(key, fallback));
        }

        public double d(String key, double fallback) {
            JsonElement e = json.get(key);
            try {
                double v = e != null && e.isJsonPrimitive() ? e.getAsDouble() : fallback;
                return Double.isFinite(v) ? v : fallback;
            } catch (NumberFormatException x) {
                return fallback;
            }
        }

        public float f(String key, float fallback) {
            return (float) d(key, fallback);
        }

        public boolean b(String key, boolean fallback) {
            JsonElement e = json.get(key);
            if (e == null || !e.isJsonPrimitive()) return fallback;
            return e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() != 0 : e.getAsBoolean();
        }

        public String s(String key, String fallback) {
            JsonElement e = json.get(key);
            return e != null && e.isJsonPrimitive() ? text(e.getAsString()) : fallback;
        }

        public List<String> strings(String key) {
            List<String> out = new ArrayList<>();
            if (json.get(key) instanceof JsonArray a) for (JsonElement e : a) if (e.isJsonPrimitive() && out.size() < MAX_ITEMS) out.add(text(e.getAsString()));
            return out;
        }

        public List<Bag> bags(String key) {
            List<Bag> out = new ArrayList<>();
            if (json.get(key) instanceof JsonArray a) for (JsonElement e : a) if (e.isJsonObject() && out.size() < MAX_ITEMS) out.add(new Bag(e.getAsJsonObject()));
            return out;
        }

        public Bag bag(String key) {
            return new Bag(json.get(key) instanceof JsonObject o ? o : new JsonObject());
        }
    }
}
