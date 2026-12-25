package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.Reference;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** Your fastest lap on every map with the time at each checkpoint, kept in {@code config/crown-core-splits.json}. */
final class AceRaceSplits {

    /**
     * @param lap the lap in milliseconds
     * @param at  time since the start of that lap at each checkpoint, -1 where it is not known
     */
    record Best(long lap, long[] at) {}

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("crown-core-splits.json");
    private static final Gson GSON = new Gson();
    private static Map<String, Best> saved;

    private AceRaceSplits() {}

    /** Null when you have no lap there yet. */
    static Best of(String map) {
        return all().get(map);
    }

    static void save(String map, Best best) {
        all().put(map, best);
        String json = GSON.toJson(saved);
        Util.ioPool().execute(() -> {
            try {
                Files.writeString(FILE, json);
            } catch (IOException e) {
                Reference.LOGGER.warn("Could not save the lap splits: " + e);
            }
        });
    }

    private static Map<String, Best> all() {
        if (saved != null) return saved;
        saved = new HashMap<>();
        try {
            if (Files.exists(FILE)) {
                Map<String, Best> read = GSON.fromJson(Files.readString(FILE), new TypeToken<Map<String, Best>>() {}.getType());
                if (read != null) read.forEach((map, best) -> {
                    if (best != null && best.at() != null && best.lap() > 0) saved.put(map, best);
                });
            }
        } catch (IOException | RuntimeException e) {
            Reference.LOGGER.warn("Could not read the lap splits: " + e);
        }
        return saved;
    }
}
