package com.github.NGoedix.videoplayer.media;

import com.github.NGoedix.videoplayer.Reference;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * Pictures on disk, each under the SHA-256 of its contents in {@code crown/media-cache}. The server sends a file in
 * parts, in order, whether or not this client has it already; nothing is ever answered, so it cannot tell. Only the
 * file and download threads touch the disk and the network.
 */
final class MediaLibrary {

    static final int MAX_FILE = 8 * 1024 * 1024;
    private static final long MAX_CACHE = 96L * 1024 * 1024;
    private static final int MAX_ARRIVING = 4;
    /** Downloads waiting at once, and different addresses per visit: a server can't use its players to flood a website. */
    private static final int MAX_DOWNLOADS = 12, MAX_ADDRESSES = 150;

    /** A file whose parts are still coming in. */
    private static final class Arriving {
        final byte[] all;
        int filled;

        Arriving(int size) {
            all = new byte[size];
        }
    }

    /** One thread, so a picture shown right after its last part finds the file written. */
    private final ExecutorService files = thread("CrownCore-Media");
    private final ExecutorService downloads = thread("CrownCore-Media-Download");
    private final Map<String, Arriving> arriving = new LinkedHashMap<>();
    /** Addresses downloaded since joining, with the id they were stored under. */
    private final Map<String, String> downloaded = new ConcurrentHashMap<>();
    private final Set<String> addresses = new HashSet<>();
    private final AtomicInteger downloading = new AtomicInteger();

    static boolean isId(String id) {
        if (id.length() != 64) return false;
        for (int i = 0; i < 64; i++) if ("0123456789abcdef".indexOf(id.charAt(i)) < 0) return false;
        return true;
    }

    ExecutorService worker() {
        return files;
    }

    // ---- parts from the server ----

    /** {@code {id, size, at, data}}: {@code data} is the base64 of the bytes from {@code at} on. Client thread. */
    void part(JsonObject o) {
        String id = MediaRequest.text(o, "id");
        int size = (int) MediaRequest.number(o, "size", 0), at = (int) MediaRequest.number(o, "at", -1);
        if (!isId(id) || size < 1 || size > MAX_FILE) return;
        if (at == 0) {
            if (Files.exists(path(id))) return;
            if (arriving.size() >= MAX_ARRIVING) arriving.remove(arriving.keySet().iterator().next());
            arriving.put(id, new Arriving(size));
        }
        Arriving file = arriving.get(id);
        if (file == null) return;
        byte[] data;
        try {
            data = Base64.getDecoder().decode(MediaRequest.text(o, "data"));
        } catch (IllegalArgumentException e) {
            data = new byte[0];
        }
        if (data.length == 0 || at != file.filled || at + data.length > file.all.length) {
            arriving.remove(id);
            return;
        }
        System.arraycopy(data, 0, file.all, at, data.length);
        file.filled += data.length;
        if (file.filled < file.all.length) return;
        arriving.remove(id);
        files.execute(() -> {
            try {
                if (!hash(file.all).equals(id)) throw new IOException("it arrived damaged");
                PictureDecoder.format(file.all);
                store(id, file.all);
            } catch (IOException e) {
                Reference.LOGGER.warn("Could not keep a picture from the server: {}", e.toString());
            }
        });
    }

    /** Left the server. */
    void forget() {
        arriving.clear();
        downloaded.clear();
        addresses.clear();
    }

    // ---- reading ----

    /** The file behind a request, downloaded first when it is an address nobody asked for yet. */
    CompletableFuture<byte[]> bytes(String id, String url) {
        String known = id.isEmpty() ? downloaded.get(url) : id;
        if (known != null) return CompletableFuture.supplyAsync(() -> io(() -> read(known)), files);
        if (downloading.get() >= MAX_DOWNLOADS || addresses.size() >= MAX_ADDRESSES && !addresses.contains(url)) {
            return CompletableFuture.failedFuture(new IOException("too many downloads"));
        }
        addresses.add(url);
        downloading.incrementAndGet();
        return CompletableFuture.supplyAsync(() -> io(() -> download(url)), downloads)
                .whenComplete((data, error) -> downloading.decrementAndGet());
    }

    private byte[] download(String url) throws IOException {
        String before = downloaded.get(url);
        if (before != null) return read(before);
        try {
            byte[] data = MediaFetch.get(url, MAX_FILE);
            PictureDecoder.format(data);
            String id = hash(data);
            files.execute(() -> {
                try {
                    store(id, data);
                    downloaded.put(url, id);
                } catch (IOException e) {
                    Reference.LOGGER.warn("Could not keep a downloaded picture: {}", e.toString());
                }
            });
            return data;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("stopped");
        }
    }

    private static byte[] read(String id) throws IOException {
        Path file = path(id);
        if (!Files.exists(file)) throw new IOException("the server has not sent it");
        if (Files.size(file) > MAX_FILE) throw new IOException("the kept copy is too large");
        byte[] data = Files.readAllBytes(file);
        if (!hash(data).equals(id)) {
            Files.deleteIfExists(file);
            throw new IOException("the kept copy was damaged");
        }
        Files.setLastModifiedTime(file, FileTime.fromMillis(System.currentTimeMillis()));
        return data;
    }

    // ---- the cache ----

    private static Path folder() {
        return FabricLoader.getInstance().getGameDir().resolve("crown").resolve("media-cache");
    }

    private static Path path(String id) {
        return folder().resolve(id);
    }

    private static void store(String id, byte[] data) throws IOException {
        Path file = path(id);
        if (Files.exists(file)) return;
        Files.createDirectories(folder());
        makeRoom(data.length);
        Path half = folder().resolve(id + ".part");
        Files.write(half, data);
        Files.move(half, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Drops the pictures that were not shown for the longest time. */
    private static void makeRoom(int coming) throws IOException {
        List<Path> kept = new ArrayList<>();
        try (Stream<Path> all = Files.list(folder())) {
            all.filter(Files::isRegularFile).forEach(kept::add);
        }
        kept.sort(Comparator.comparingLong(p -> p.toFile().lastModified()));
        long total = coming;
        for (Path p : kept) total += p.toFile().length();
        for (Path p : kept) {
            if (total <= MAX_CACHE) return;
            total -= p.toFile().length();
            Files.deleteIfExists(p);
        }
    }

    static String hash(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- threads ----

    interface Reads<T> {
        T get() throws IOException;
    }

    /** Carries an IOException through a future. */
    static <T> T io(Reads<T> reads) {
        try {
            return reads.get();
        } catch (IOException e) {
            throw new CompletionException(e);
        }
    }

    private static ExecutorService thread(String name) {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, name);
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY - 1);
            return t;
        });
    }
}
