package com.github.NGoedix.videoplayer.scoreboard;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.settings.ConfigFile;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Persists the player's own scoreboard choices across restarts, in {@code config/crown-board.properties}: the
 * {@code /crownboard on|off} preference and where and how big they made the box ({@link BoardLayout}).
 */
@Environment(EnvType.CLIENT)
public final class BoardToggle {

    private static final String KEY = "broadcastBoard";
    private static final String SCALE = "scale";
    private static final String ANCHOR_X = "anchorX";
    private static final String ANCHOR_Y = "anchorY";

    private static Path file;

    private BoardToggle() {}

    public static void load() {
        file = FabricLoader.getInstance().getConfigDir().resolve("crown-board.properties");
        if (!Files.exists(file)) return;

        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            props.load(in);
            BroadcastBoard.userEnabled = !"false".equalsIgnoreCase(props.getProperty(KEY, "true"));
            BoardLayout.setScale(number(props, SCALE, 1f));
            BoardLayout.anchorX = BoardLayout.clamp(number(props, ANCHOR_X, 1f), 0f, 1f);
            BoardLayout.anchorY = BoardLayout.clamp(number(props, ANCHOR_Y, 0.5f), 0f, 1f);
        } catch (IOException e) {
            Reference.LOGGER.warn("Could not read " + file + ": " + e);
        }
    }

    private static float number(Properties props, String key, float fallback) {
        String value = props.getProperty(key);
        if (value == null) return fallback;
        try {
            float f = Float.parseFloat(value.trim());
            return Float.isFinite(f) ? f : fallback;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    static void save() {
        if (file == null) return;

        Properties props = new Properties();
        props.setProperty(KEY, Boolean.toString(BroadcastBoard.userEnabled));
        props.setProperty(SCALE, Float.toString(BoardLayout.scale));
        props.setProperty(ANCHOR_X, Float.toString(BoardLayout.anchorX));
        props.setProperty(ANCHOR_Y, Float.toString(BoardLayout.anchorY));
        try {
            StringWriter text = new StringWriter();
            props.store(text, "CrownCore");
            ConfigFile.write(file, text.toString());
        } catch (IOException e) {
            Reference.LOGGER.warn("Could not write " + file + ": " + e);
        }
    }
}
