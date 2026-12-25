package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * What this computer remembers for your own album: deeds the website does not record, and which stickers were already
 * stuck in. Kept per account in {@code config/crown-album.json}.
 */
final class AlbumStore {

    private static final class Book {
        int wipes, clutches, flawless;
        Set<String> stuck = new TreeSet<>();
    }

    private static final class Shelf {
        Map<String, Book> albums = new HashMap<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Shelf shelf;

    private AlbumStore() {}

    static void register() {
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onShot(String topic, JsonObject data) {
                if (topic.equals("moment") && !Demo.active()) count(text(data, "type"), text(data, "player"), text(data, "team"), text(data, "other"));
            }
        });
    }

    private static String text(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }

    /** A clutch belongs to its player, a wipe and a flawless round to the whole team. {@code other} finished {@code team} off. */
    private static void count(String type, String player, String team, String other) {
        UUID self = CrownState.selfId();
        boolean mine = self != null && player.equals(self.toString());
        String myTeam = CrownState.myTeam() == null ? "" : CrownState.myTeam().id();
        Book book = self == null ? null : book(self);
        if (book == null) return;
        switch (type) {
            case "team_wipe" -> {
                mine = !myTeam.isEmpty() && myTeam.equals(other) && !myTeam.equals(team);
                book.wipes += mine ? 1 : 0;
            }
            case "clutch" -> book.clutches += mine ? 1 : 0;
            case "flawless" -> {
                mine |= !myTeam.isEmpty() && myTeam.equals(team);
                book.flawless += mine ? 1 : 0;
            }
            default -> mine = false;
        }
        if (mine) save();
    }

    static Career.Deeds deeds(UUID account) {
        Book b = book(account);
        return new Career.Deeds(b.wipes, b.clutches, b.flawless);
    }

    static Set<String> stuck(UUID account) {
        return Set.copyOf(book(account).stuck);
    }

    static void stick(UUID account, Collection<String> ids) {
        if (book(account).stuck.addAll(ids)) save();
    }

    private static Book book(UUID account) {
        if (shelf == null) shelf = load();
        Book book = shelf.albums.computeIfAbsent(account.toString(), k -> new Book());
        if (book.stuck == null) book.stuck = new TreeSet<>();
        return book;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("crown-album.json");
    }

    private static Shelf load() {
        try {
            if (Files.exists(file())) {
                Shelf saved = GSON.fromJson(Files.readString(file()), Shelf.class);
                if (saved != null && saved.albums != null) {
                    saved.albums.values().removeIf(b -> b == null);
                    return saved;
                }
            }
        } catch (Exception e) {
            Reference.LOGGER.warn("Could not read crown-album.json, starting a new album: " + e);
            keepBroken();
        }
        return new Shelf();
    }

    private static void keepBroken() {
        try {
            Files.move(file(), file().resolveSibling("crown-album.broken.json"), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            Reference.LOGGER.warn("Could not set the unreadable album aside: " + e);
        }
    }

    private static void save() {
        try {
            Path next = file().resolveSibling("crown-album.json.tmp");
            Files.writeString(next, GSON.toJson(shelf));
            Files.move(next, file(), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            Reference.LOGGER.warn("Could not write crown-album.json: " + e);
        }
    }
}
