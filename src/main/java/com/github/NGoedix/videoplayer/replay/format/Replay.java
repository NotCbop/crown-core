package com.github.NGoedix.videoplayer.replay.format;

import com.google.gson.Gson;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * A recorded game. The file ({@link #EXTENSION}) is {@code CROWNRPL}, a version, the {@link ReplayHeader} as gzipped JSON
 * with its length in front, then one deflated stream of named sections with their lengths. A section this version does not
 * know is skipped, so the format can grow without breaking older mods.
 * Reading and writing touch the disk and take their time: never on the client thread.
 */
public final class Replay {

    public static final String EXTENSION = ".crownreplay";
    public static final int VERSION = 1;

    private static final byte[] MAGIC = "CROWNRPL".getBytes(StandardCharsets.US_ASCII);
    private static final int MAX_HEADER = 16 << 20, MAX_BODY = 1 << 30;
    /** Tracks, blocks and entities together may take 40% of the game's memory, the packed sections another quarter. */
    private static final long MAX_NUMBERS = Runtime.getRuntime().maxMemory() / 10, MAX_BYTES = Math.min(MAX_BODY, Runtime.getRuntime().maxMemory() / 4);
    private static final Gson GSON = new Gson();
    private static final String PALETTE = "PALT", SNAPSHOT = "SNAP", BLOCKS = "BLKS", TRACKS = "TRKS", ENTITIES = "ENTS", END = "DONE";

    public final ReplayHeader header;
    /** One per {@link ReplayHeader#actors}, in the same order. */
    public final List<Track> tracks;
    public final BlockPalette palette;
    public final BlockTimeline blocks;
    public final Snapshot snapshot;
    public final List<EntityTrack> entities;

    public Replay(ReplayHeader header, List<Track> tracks, BlockPalette palette, BlockTimeline blocks, Snapshot snapshot, List<EntityTrack> entities) {
        this.header = header;
        this.tracks = tracks;
        this.palette = palette;
        this.blocks = blocks;
        this.snapshot = snapshot;
        this.entities = entities;
    }

    // ---- reading ----

    public static ReplayHeader readHeader(Path file) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            return header(in);
        }
    }

    public static Replay read(Path file) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file), 1 << 16))) {
            ReplayHeader h = header(in);
            Map<String, byte[]> sections = sections(in);
            long[] room = {MAX_NUMBERS};
            BlockPalette palette = BlockPalette.read(section(sections, PALETTE, room));
            Snapshot snapshot = Snapshot.read(section(sections, SNAPSHOT, room), palette);
            BlockTimeline blocks = BlockTimeline.read(section(sections, BLOCKS, room), palette);
            Bytes b = section(sections, TRACKS, room);
            int n = b.count(1);
            if (n != h.actors.size()) throw new IOException("Players and their tracks do not match");
            List<Track> tracks = new ArrayList<>(n);
            for (int i = 0; i < n; i++) tracks.add(Track.read(b, h));
            b = section(sections, ENTITIES, room);
            n = b.count(1);
            List<EntityTrack> entities = new ArrayList<>(n);
            for (int i = 0; i < n; i++) entities.add(EntityTrack.read(b, h, palette));
            return new Replay(h, tracks, palette, blocks, snapshot, entities);
        } catch (RuntimeException e) {
            throw new IOException("Broken replay file", e);
        }
    }

    private static ReplayHeader header(DataInputStream in) throws IOException {
        byte[] magic = in.readNBytes(MAGIC.length);
        if (!Arrays.equals(magic, MAGIC)) throw new IOException("Not a CrownCore replay");
        int version = in.readInt();
        if (version < 1 || version > VERSION) throw new IOException("Made by a newer CrownCore");
        int length = in.readInt();
        if (length < 0 || length > MAX_HEADER) throw new IOException("Broken replay header");
        byte[] packed = in.readNBytes(length);
        try (GZIPInputStream json = new GZIPInputStream(new ByteArrayInputStream(packed))) {
            byte[] text = json.readNBytes(MAX_HEADER);
            ReplayHeader h = GSON.fromJson(new String(text, StandardCharsets.UTF_8), ReplayHeader.class);
            if (h == null) throw new IOException("Broken replay header");
            h.fill();
            return h;
        } catch (RuntimeException e) {
            throw new IOException("Broken replay header", e);
        }
    }

    private static Map<String, byte[]> sections(InputStream raw) throws IOException {
        Map<String, byte[]> out = new HashMap<>();
        DataInputStream in = new DataInputStream(new BufferedInputStream(new InflaterInputStream(raw), 1 << 16));
        long total = 0;
        while (true) {
            String name = new String(in.readNBytes(4), StandardCharsets.US_ASCII);
            int length = in.readInt();
            if (name.equals(END)) return out;
            total += length;
            if (length < 0 || total > MAX_BYTES) throw new IOException("Broken replay section");
            byte[] data = in.readNBytes(length);
            if (data.length != length) throw new IOException("The replay file is cut off");
            out.put(name, data);
        }
    }

    private static Bytes section(Map<String, byte[]> sections, String name, long[] room) throws IOException {
        byte[] data = sections.remove(name);
        if (data == null) throw new IOException("The replay has no " + name + " section");
        return new Bytes(data, room);
    }

    // ---- writing ----

    /** Replaces {@code file} in one step, so a crash leaves the old one or none, never half of one. */
    public void write(Path file) throws IOException {
        Bytes entity = new Bytes();
        entity.varint(entities.size());
        for (EntityTrack e : entities) e.write(entity, palette);
        Bytes track = new Bytes();
        track.varint(tracks.size());
        for (Track t : tracks) t.write(track);
        Bytes block = new Bytes();
        blocks.write(block);
        Bytes snap = new Bytes();
        snapshot.write(snap);
        // Last, because writing the entities may still add to it.
        Bytes states = new Bytes();
        palette.write(states);

        replace(file, out -> {
            header(out, header);
            Deflater deflater = new Deflater(6);
            try {
                DeflaterOutputStream packed = new DeflaterOutputStream(out, deflater, 1 << 16);
                DataOutputStream body = new DataOutputStream(packed);
                section(body, PALETTE, states);
                section(body, SNAPSHOT, snap);
                section(body, BLOCKS, block);
                section(body, TRACKS, track);
                section(body, ENTITIES, entity);
                section(body, END, new Bytes());
                body.flush();
                packed.finish();
            } finally {
                deflater.end();
            }
        });
    }

    /** Changes only what a list shows (star, title) and copies the recording over untouched. */
    public static void rewriteHeader(Path file, ReplayHeader header) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file), 1 << 16))) {
            header(in);
            replace(file, out -> {
                header(out, header);
                in.transferTo(out);
            }, in);
        }
    }

    private static void section(DataOutputStream out, String name, Bytes data) throws IOException {
        out.write(name.getBytes(StandardCharsets.US_ASCII));
        out.writeInt(data.size());
        out.write(data.array(), 0, data.size());
    }

    private static void header(DataOutputStream out, ReplayHeader header) throws IOException {
        ByteArrayOutputStream packed = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(packed)) {
            gz.write(GSON.toJson(header).getBytes(StandardCharsets.UTF_8));
        }
        out.write(MAGIC);
        out.writeInt(VERSION);
        out.writeInt(packed.size());
        packed.writeTo(out);
    }

    private interface Content {
        void to(DataOutputStream out) throws IOException;
    }

    /** @param before closed before the swap: Windows does not replace a file that is still open */
    private static void replace(Path file, Content content, Closeable... before) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path temp = Files.createTempFile(file.toAbsolutePath().getParent(), "saving", ".tmp");
        try {
            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temp), 1 << 16))) {
                content.to(out);
            }
            for (Closeable c : before) c.close();
            try {
                Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
