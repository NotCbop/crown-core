package com.github.NGoedix.videoplayer.scoreboard;

import com.github.NGoedix.videoplayer.Reference;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Persists the player's own scoreboard preference ({@code /crownboard on|off}) across restarts, in
 * {@code config/crown-board.properties}.
 */
@Environment(EnvType.CLIENT)
public final class BoardToggle {

    private static final String KEY = "broadcastBoard";

    private static Path file;

    private BoardToggle() {}

    public static void load() {
        file = FabricLoader.getInstance().getConfigDir().resolve("crown-board.properties");
        if (!Files.exists(file)) return;

        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            props.load(in);
            BroadcastBoard.userEnabled = !"false".equalsIgnoreCase(props.getProperty(KEY, "true"));
        } catch (IOException e) {
            Reference.LOGGER.warn("Could not read " + file + ": " + e);
        }
    }

    static void save() {
        if (file == null) return;

        Properties props = new Properties();
        props.setProperty(KEY, Boolean.toString(BroadcastBoard.userEnabled));
        try (OutputStream out = Files.newOutputStream(file)) {
            props.store(out, "CrownCore");
        } catch (IOException e) {
            Reference.LOGGER.warn("Could not write " + file + ": " + e);
        }
    }
}
