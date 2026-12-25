package com.github.NGoedix.videoplayer.kit;

import com.github.NGoedix.videoplayer.Reference;
import com.google.common.collect.ImmutableMultimap;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.mojang.authlib.yggdrasil.ProfileResult;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.PlayerSkin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.TimeUnit;

/**
 * Skins of people who are not on the server. One past event asks for forty of them, and Mojang answers only so many
 * questions a minute, so they wait in line (the newest first: that is what is on screen) and the answers stay on disk.
 */
final class SkinShelf {

    private static final Path FILE = FabricLoader.getInstance().getGameDir().resolve("crown/cache/skins.json");
    private static final long FRESH_MS = TimeUnit.DAYS.toMillis(7);
    /** Questions that may go out at once, and the pace after that. */
    private static final int BURST = 60, PACE_MS = 400;
    /** Without an answer the whole line rests this long. */
    private static final int REST_MS = 20_000, TRIES = 3, WORKERS = 3;

    /** The texture property as Mojang gave it, "" for somebody without a skin of their own. */
    private record Answer(long at, String value) {}

    private static final Map<UUID, PlayerSkin> READY = new ConcurrentHashMap<>();
    private static final Set<UUID> ASKED = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, Integer> FAILED = new ConcurrentHashMap<>();
    private static final Map<UUID, Answer> KNOWN = new ConcurrentHashMap<>();
    private static final LinkedBlockingDeque<UUID> LINE = new LinkedBlockingDeque<>();
    private static boolean started;
    private static boolean unsaved;
    /** When the next question would be due at the steady pace. */
    private static long due;

    private SkinShelf() {}

    /** The skin, or null until it is there. Render thread, every frame. */
    static PlayerSkin find(UUID id) {
        PlayerSkin skin = READY.get(id);
        // Real accounts only (version 4 uuids); offline and demo players keep a default skin.
        if (skin == null && id.version() == 4 && ASKED.add(id)) {
            LINE.addFirst(id);
            if (!started) start();
        }
        return skin;
    }

    private static void start() {
        started = true;
        run(() -> {
            load();
            for (int i = 1; i < WORKERS; i++) run(SkinShelf::work);
            work();
        });
    }

    private static void run(Runnable job) {
        Thread thread = new Thread(job, "Crown skins");
        thread.setDaemon(true);
        thread.start();
    }

    private static void work() {
        try {
            while (true) {
                UUID id = LINE.take();
                Answer answer = KNOWN.get(id);
                if (answer != null) show(id, answer);
                if (answer == null || System.currentTimeMillis() - answer.at > FRESH_MS) ask(id);
                if (LINE.isEmpty()) save();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void ask(UUID id) throws InterruptedException {
        long wait = turn();
        if (wait > 0) Thread.sleep(wait);
        ProfileResult result = null;
        try {
            result = Minecraft.getInstance().services().sessionService().fetchProfile(id, true);
        } catch (RuntimeException e) {
            Reference.LOGGER.debug("No answer about a skin", e);
        }
        if (result == null) {
            // Too many questions, no network, or nobody by that id: the call does not say which.
            rest();
            if (FAILED.merge(id, 1, Integer::sum) < TRIES) LINE.addLast(id);
            return;
        }
        String value = result.profile().properties().get("textures").stream().findFirst().map(Property::value).orElse("");
        Answer answer = new Answer(System.currentTimeMillis(), value);
        KNOWN.put(id, answer);
        synchronized (SkinShelf.class) {
            unsaved = true;
        }
        show(id, answer);
    }

    /** Takes a place in the line of questions; how long to wait for it. */
    private static synchronized long turn() {
        long now = System.nanoTime() / 1_000_000;
        due = Math.max(due, now - (long) BURST * PACE_MS) + PACE_MS;
        return due - now;
    }

    private static synchronized void rest() {
        due = Math.max(due, System.nanoTime() / 1_000_000 + REST_MS);
    }

    private static void show(UUID id, Answer answer) {
        if (answer.value.isEmpty()) return;
        PropertyMap properties = new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", answer.value)));
        Minecraft.getInstance().getSkinManager().get(new GameProfile(id, "", properties))
                .thenAccept(skin -> skin.ifPresent(s -> READY.put(id, s)));
    }

    private static void load() {
        if (!Files.exists(FILE)) return;
        try {
            JsonObject all = JsonParser.parseString(Files.readString(FILE)).getAsJsonObject();
            for (String key : all.keySet()) {
                JsonArray a = all.getAsJsonArray(key);
                KNOWN.put(UUID.fromString(key), new Answer(a.get(0).getAsLong(), a.get(1).getAsString()));
            }
        } catch (IOException | RuntimeException e) {
            Reference.LOGGER.warn("The saved skins could not be read and are fetched again: " + e.getMessage());
        }
    }

    private static synchronized void save() {
        if (!unsaved) return;
        unsaved = false;
        JsonObject all = new JsonObject();
        KNOWN.forEach((id, answer) -> {
            JsonArray a = new JsonArray();
            a.add(answer.at);
            a.add(answer.value);
            all.add(id.toString(), a);
        });
        try {
            Files.createDirectories(FILE.getParent());
            Path part = FILE.resolveSibling("skins.json.part");
            Files.writeString(part, all.toString());
            Files.move(part, FILE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Reference.LOGGER.warn("The skins could not be saved: " + e.getMessage());
        }
    }
}
