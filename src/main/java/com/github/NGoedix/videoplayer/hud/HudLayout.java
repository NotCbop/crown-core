package com.github.NGoedix.videoplayer.hud;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.scoreboard.BoardLayout;
import com.github.NGoedix.videoplayer.settings.ConfigFile;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

/** Where the player put each HUD piece, how big, and whether it is on. Saved in {@code config/crown-hud.json}. */
public final class HudLayout {

    public static final float MIN_SCALE = 0.5f;
    public static final float MAX_SCALE = 3f;

    /** {@code x,y} are anchors like {@link HudPiece#defaultX()}, so a piece keeps to its edge when sizes change. */
    public static final class Place {
        public float x, y, scale = 1f;
        public boolean on = true;

        Place(float x, float y) {
            this.x = x;
            this.y = y;
        }
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<String, Place> PLACES = new TreeMap<>();

    private HudLayout() {}

    public static Place of(HudPiece piece) {
        return PLACES.computeIfAbsent(piece.id, k -> firstPlace(piece));
    }

    /** Players could move the scoreboard before there was a HUD: whatever would land on it trades places with it. */
    private static Place firstPlace(HudPiece piece) {
        Place place = new Place(piece.defaultX(), piece.defaultY());
        if (place.x < 0.34f && BoardLayout.middleLeft() && piece.id.equals("team")) place.x = 1f;
        if (piece.game() != null && place.y > 0.66f && BoardLayout.bottomRight()) place.y = 0.4f;
        return place;
    }

    public static void reset(HudPiece piece) {
        PLACES.put(piece.id, new Place(piece.defaultX(), piece.defaultY()));
    }

    public static void setScale(Place place, float value) {
        place.scale = Math.round(Math.max(MIN_SCALE, Math.min(MAX_SCALE, value)) * 20f) / 20f;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("crown-hud.json");
    }

    public static void load() {
        try {
            if (!Files.exists(file())) return;
            JsonObject o = GSON.fromJson(Files.readString(file()), JsonObject.class);
            if (o == null) return;
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                JsonObject p = e.getValue().getAsJsonObject();
                Place place = new Place(share(p, "x", 0f), share(p, "y", 0.3f));
                setScale(place, p.has("scale") ? p.get("scale").getAsFloat() : 1f);
                place.on = !p.has("on") || p.get("on").getAsBoolean();
                PLACES.put(e.getKey(), place);
            }
        } catch (Exception e) {
            Reference.LOGGER.warn("Could not read all of crown-hud.json, the rest is where it was made to be: " + e);
            ConfigFile.keepBroken(file());
        }
    }

    private static float share(JsonObject o, String key, float fallback) {
        float v = o.has(key) ? o.get(key).getAsFloat() : fallback;
        return Float.isFinite(v) ? Math.max(0f, Math.min(1f, v)) : fallback;
    }

    public static void save() {
        JsonObject o = new JsonObject();
        PLACES.forEach((id, p) -> {
            JsonObject e = new JsonObject();
            e.addProperty("x", p.x);
            e.addProperty("y", p.y);
            e.addProperty("scale", p.scale);
            e.addProperty("on", p.on);
            o.add(id, e);
        });
        try {
            ConfigFile.write(file(), GSON.toJson(o));
        } catch (Exception e) {
            Reference.LOGGER.warn("Could not write crown-hud.json: " + e);
        }
    }
}
