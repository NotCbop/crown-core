package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.util.ConfigFile;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/** Which stickers were already stuck into your own album, per account, in {@code config/crown-album.json}. */
final class AlbumStore {

    private static final class Book {
        Set<String> stuck = new TreeSet<>();
    }

    private static final class Shelf {
        Map<String, Book> albums = new HashMap<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Shelf shelf;

    private AlbumStore() {}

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
            ConfigFile.keepBroken(file());
        }
        return new Shelf();
    }

    private static void save() {
        try {
            ConfigFile.write(file(), GSON.toJson(shelf));
        } catch (Exception e) {
            Reference.LOGGER.warn("Could not write crown-album.json: " + e);
        }
    }
}
