package com.github.NGoedix.videoplayer.records;

import com.github.NGoedix.videoplayer.Reference;
import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** {@code config/crown-core-records.json}: one shelf per account. Written through a second file, so a crash loses nothing. */
final class ShelfFile {

    private static final Gson GSON = new Gson();

    /** The JSON as it is on disk. */
    private static final class Root {
        int version = 1;
        Map<String, Account> accounts = new TreeMap<>();
    }

    private static final class Account {
        long seenAt;
        Map<String, Map<String, Saved>> games = new TreeMap<>();
    }

    private static final class Saved {
        String label;
        Kind kind;
        Mark best;
        Mark before;
        List<Mark> runs;
    }

    private final Path file;
    private Root root = new Root();
    /** The last write; the next one waits for it, so the newest always ends up on disk. */
    private CompletableFuture<Void> writing = CompletableFuture.completedFuture(null);

    ShelfFile() {
        this(FabricLoader.getInstance().getConfigDir().resolve("crown-core-records.json"));
    }

    ShelfFile(Path file) {
        this.file = file;
        if (!Files.exists(file)) return;
        try {
            Root read = GSON.fromJson(Files.readString(file), Root.class);
            if (read != null && read.accounts != null) root = read;
        } catch (IOException | RuntimeException e) {
            Reference.LOGGER.warn("Could not read crown-core-records.json, starting an empty one: " + e);
            keepBroken();
        }
    }

    /** Somebody's records are worth a second look: never write over a file that did not parse. */
    private void keepBroken() {
        try {
            Files.move(file, file.resolveSibling("crown-core-records.broken.json"), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Reference.LOGGER.warn("Could not set the unreadable records file aside: " + e);
        }
    }

    Shelf load(UUID account) {
        Shelf shelf = new Shelf();
        Account a = root.accounts.get(account.toString());
        if (a == null) return shelf;
        shelf.seenAt = a.seenAt;
        if (a.games == null) return shelf;
        a.games.forEach((game, tracks) -> {
            if (tracks != null) tracks.forEach((measure, s) -> restore(shelf, game, measure, s));
        });
        return shelf;
    }

    private static void restore(Shelf shelf, String game, String measure, Saved s) {
        if (s == null || s.kind == null || s.best == null) return;
        shelf.add(game, Track.restore(measure, s.label == null ? measure : s.label, s.kind, clean(s.best),
                s.before == null ? null : clean(s.before), runs(s)));
    }

    private static List<Mark> runs(Saved s) {
        List<Mark> out = new ArrayList<>();
        if (s.runs != null) for (Mark m : s.runs) if (m != null) out.add(clean(m));
        return out;
    }

    /** Files are edited by hand sometimes; a missing word must not become a null later. */
    private static Mark clean(Mark m) {
        return new Mark(m.value(), m.at(), or(m.event()), or(m.map()), or(m.run()));
    }

    private static String or(String s) {
        return s == null ? "" : s;
    }

    /** Puts the shelf into words now and on disk in the background: a best can fall in the middle of a fight. */
    void save(UUID account, Shelf shelf) {
        Account a = new Account();
        a.seenAt = shelf.seenAt;
        for (String game : shelf.played()) {
            Map<String, Saved> tracks = new TreeMap<>();
            for (Track t : shelf.tracks(game)) {
                Saved s = new Saved();
                s.label = t.label();
                s.kind = t.kind;
                s.best = t.best();
                s.before = t.before();
                s.runs = t.runs();
                tracks.put(t.measure, s);
            }
            a.games.put(game, tracks);
        }
        root.accounts.put(account.toString(), a);
        String json = GSON.toJson(root);
        writing = writing.thenRunAsync(() -> write(json), Util.ioPool());
    }

    /** Waits for what is still being written, before the game closes. */
    void finish() {
        writing.join();
    }

    private void write(String json) {
        try {
            Path next = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(next, json);
            Files.move(next, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Reference.LOGGER.warn("Could not write crown-core-records.json: " + e);
        }
    }
}
