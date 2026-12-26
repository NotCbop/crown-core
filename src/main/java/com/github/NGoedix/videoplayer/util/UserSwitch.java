package com.github.NGoedix.videoplayer.util;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.client.CrownServer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * A part of the mod that players can switch off for themselves with a client command, {@code /<command> on|off}. It is on
 * until they do, and their choice is kept in {@code config/}.
 */
@Environment(EnvType.CLIENT)
public final class UserSwitch {

    private static final String KEY = "enabled";

    private final String command, name, whenOn, whenOff;
    private final Path file;
    private boolean on = true;

    /**
     * @param file    the file in {@code config/}
     * @param name    what the answers in chat start with
     * @param whenOn  the answer to "on"
     * @param whenOff the answer to "off", with the way back
     */
    public UserSwitch(String command, String file, String name, String whenOn, String whenOff) {
        this.command = command;
        this.name = name;
        this.whenOn = whenOn;
        this.whenOff = whenOff;
        this.file = FabricLoader.getInstance().getConfigDir().resolve(file);
    }

    public boolean on() {
        return on;
    }

    /** Reads the saved choice and adds the command. */
    public void register() {
        load();
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommandManager.literal(command)
                        .then(ClientCommandManager.literal("on").executes(ctx -> set(ctx.getSource(), true)))
                        .then(ClientCommandManager.literal("off").executes(ctx -> set(ctx.getSource(), false)))));
    }

    private int set(FabricClientCommandSource source, boolean value) {
        on = value;
        save();
        String answer = value ? whenOn : whenOff;
        if (value && !CrownServer.isPresent()) answer += " This only works on Crown Championship servers.";
        source.sendFeedback(Component.literal("[" + name + "] " + answer));
        return 1;
    }

    private void load() {
        if (!Files.exists(file)) return;
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            props.load(in);
            on = !"false".equalsIgnoreCase(props.getProperty(KEY, "true").trim());
        } catch (IOException | IllegalArgumentException e) {
            Reference.LOGGER.warn("Could not read " + file + ": " + e);
        }
    }

    private void save() {
        Properties props = new Properties();
        props.setProperty(KEY, Boolean.toString(on));
        try {
            StringWriter text = new StringWriter();
            props.store(text, "CrownCore");
            ConfigFile.write(file, text.toString());
        } catch (IOException e) {
            Reference.LOGGER.warn("Could not write " + file + ": " + e);
        }
    }
}
