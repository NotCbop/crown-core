package com.github.NGoedix.videoplayer.replay.format;

import com.github.NGoedix.videoplayer.Reference;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

/**
 * The replays on this computer. All disk work happens on one background thread, in order, so a rename and a delete can
 * never meet; every method returns at once and may be called from the client thread.
 */
public final class ReplayStore {

    /** @param size of the file in bytes */
    public record Entry(Path path, ReplayHeader header, long size) {}

    private record Known(long size, long modified, Entry entry) {}

    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss", Locale.ROOT);
    private static final ExecutorService DISK = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Crown replay files");
        t.setDaemon(true); // The recorder waits for its own save when the game closes.
        return t;
    });

    /** Headers already read, so opening the list again only looks at new files. Used on the disk thread only. */
    private static final Map<Path, Known> KNOWN = new HashMap<>();
    private static volatile List<Entry> latest = List.of();

    private ReplayStore() {}

    /** The thread all replay files are read and written on. */
    public static Executor disk() {
        return DISK;
    }

    public static Path folder() {
        return FabricLoader.getInstance().getGameDir().resolve("crown").resolve("replays");
    }

    /** Newest first. Files that cannot be read are left out. */
    public static CompletableFuture<List<Entry>> list() {
        return CompletableFuture.supplyAsync(ReplayStore::scan, DISK);
    }

    /** What the last {@link #list} found, for a screen's first frame. */
    public static List<Entry> cached() {
        return latest;
    }

    public static CompletableFuture<Replay> open(Entry entry) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return Replay.read(entry.path());
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }, DISK);
    }

    public static CompletableFuture<List<Entry>> delete(Entry entry) {
        return change(() -> Files.deleteIfExists(entry.path()));
    }

    public static CompletableFuture<List<Entry>> star(Entry entry, boolean starred) {
        return edit(entry, h -> h.starred = starred);
    }

    /** A blank title brings the game's own name back. */
    public static CompletableFuture<List<Entry>> rename(Entry entry, String title) {
        String clean = title.strip();
        return edit(entry, h -> h.title = clean.length() > 60 ? clean.substring(0, 60).strip() : clean);
    }

    /** Writes a new recording and drops the oldest ones without a star beyond {@code keep}. */
    public static CompletableFuture<Path> save(Replay replay, int keep) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                Path file = freshName(replay.header);
                replay.write(file);
                prune(keep, file);
                return file;
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }, DISK);
    }

    private interface Work {
        void run() throws IOException;
    }

    private interface Edit {
        void on(ReplayHeader header);
    }

    /** Reads the header again first: the entry in hand may be older than the file. */
    private static CompletableFuture<List<Entry>> edit(Entry entry, Edit edit) {
        return change(() -> {
            ReplayHeader h = Replay.readHeader(entry.path());
            edit.on(h);
            Replay.rewriteHeader(entry.path(), h);
        });
    }

    private static CompletableFuture<List<Entry>> change(Work work) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                work.run();
            } catch (IOException e) {
                throw new CompletionException(e);
            }
            return scan();
        }, DISK);
    }

    private static Path freshName(ReplayHeader h) throws IOException {
        Files.createDirectories(folder());
        String game = h.gameName.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        String name = NAME.format(Instant.ofEpochMilli(h.startedAt).atZone(ZoneId.systemDefault())) + (game.isEmpty() ? "" : "_" + game);
        Path file = folder().resolve(name + Replay.EXTENSION);
        for (int n = 2; Files.exists(file); n++) file = folder().resolve(name + "_" + n + Replay.EXTENSION);
        return file;
    }

    private static void prune(int keep, Path fresh) {
        int unstarred = 0;
        for (Entry e : scan()) {
            if (e.header().starred || ++unstarred <= Math.max(1, keep) || e.path().equals(fresh)) continue;
            try {
                Files.deleteIfExists(e.path());
            } catch (IOException x) {
                Reference.LOGGER.warn("Could not delete an old replay: " + x);
            }
        }
        // Only this thread writes, so whatever is still half saved was left by a crash.
        try (Stream<Path> files = Files.list(folder())) {
            for (Path f : files.filter(p -> p.getFileName().toString().matches("saving.*\\.tmp")).toList()) Files.deleteIfExists(f);
        } catch (IOException e) {
            Reference.LOGGER.warn("Could not clean up the replay folder: " + e);
        }
        scan();
    }

    private static List<Entry> scan() {
        List<Entry> out = new ArrayList<>();
        Map<Path, Known> seen = new HashMap<>();
        if (Files.isDirectory(folder())) {
            try (Stream<Path> files = Files.list(folder())) {
                for (Path f : (Iterable<Path>) files.filter(p -> p.getFileName().toString().endsWith(Replay.EXTENSION))::iterator) {
                    Known k = known(f);
                    if (k == null) continue;
                    seen.put(f, k);
                    if (k.entry != null) out.add(k.entry);
                }
            } catch (IOException | UncheckedIOException e) {
                Reference.LOGGER.warn("Could not list the replays: " + e);
            }
        }
        KNOWN.clear();
        KNOWN.putAll(seen);
        out.sort(Comparator.comparingLong((Entry e) -> e.header.startedAt).reversed());
        return latest = List.copyOf(out);
    }

    /** The entry is null for a broken file, which is remembered too so it is reported once. */
    private static Known known(Path f) {
        try {
            BasicFileAttributes a = Files.readAttributes(f, BasicFileAttributes.class);
            Known k = KNOWN.get(f);
            if (k != null && k.size == a.size() && k.modified == a.lastModifiedTime().toMillis()) return k;
            Entry entry = null;
            try {
                entry = new Entry(f, Replay.readHeader(f), a.size());
            } catch (IOException e) {
                Reference.LOGGER.warn("Skipped the replay " + f.getFileName() + ": " + e.getMessage());
            }
            return new Known(a.size(), a.lastModifiedTime().toMillis(), entry);
        } catch (IOException e) {
            return null;
        }
    }
}
