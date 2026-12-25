package com.github.NGoedix.videoplayer.replay.record;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.replay.format.BlockPalette;
import com.github.NGoedix.videoplayer.replay.format.BlockTimeline;
import com.github.NGoedix.videoplayer.replay.format.Snapshot;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The arena's side of a recording: every section as it was first seen, and every block change since. The client thread
 * only copies sections (a few microseconds each, within {@link #BUDGET_NS} per tick) and notes changes; turning them
 * into palette numbers happens on a thread of its own, strictly in the order things happened.
 */
final class ArenaRecorder {

    private static final long BUDGET_NS = 700_000;
    private static final int CELL_BYTES = 4096 * 2 + 64;

    /** What a section looks like now, to tell what a chunk sent again really changed. */
    private static final class Live {
        char[] cells;
        int fill;
        /** False while {@link #cells} is still the snapshot's own array. */
        boolean owned;
    }

    private final int radius;
    private final long maxBytes;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Crown replay recorder");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    // ---- client thread ----
    private final LongOpenHashSet wanted = new LongOpenHashSet();
    private final ArrayDeque<Long> queue = new ArrayDeque<>();
    private ClientLevel level;
    private LevelChunk copying;
    private int nextSection;
    private List<BlockPos> changedAt = new ArrayList<>();
    private List<BlockState> changedFrom = new ArrayList<>(), changedTo = new ArrayList<>();

    // ---- worker thread ----
    private final BlockPalette palette = new BlockPalette();
    private final BlockTimeline blocks = new BlockTimeline(palette);
    private final Snapshot snapshot = new Snapshot(palette);
    private final Long2ObjectOpenHashMap<Live> live = new Long2ObjectOpenHashMap<>();
    /** Changes in sections whose copy has not arrived yet (cell, old id), to be undone in it. */
    private final Long2ObjectOpenHashMap<IntArrayList> early = new Long2ObjectOpenHashMap<>();
    private long bytes;
    private boolean full;

    ArenaRecorder(int radius, long maxBytes) {
        this.radius = radius;
        this.maxBytes = maxBytes;
    }

    void block(BlockPos pos, BlockState was, BlockState now) {
        changedAt.add(pos.immutable());
        changedFrom.add(was);
        changedTo.add(now);
    }

    /** A chunk arrived. One that was recorded before is compared again: the server may have reset the arena with it. */
    void chunk(ChunkPos pos) {
        if (!wanted.contains(pos.toLong())) return;
        if (copying != null && copying.getPos().equals(pos)) copying = null;
        queue.remove(pos.toLong());
        queue.addFirst(pos.toLong());
    }

    /**
     * Once per client tick, after the tick's packets.
     *
     * @param real false while a replay is laid over the level: what it shows is not copied, the queue waits
     */
    void tick(ClientLevel now, int tick, int centerX, int centerZ, boolean real) {
        if (now != level) {
            level = now;
            copying = null;
        }
        flush(tick);
        if (!real) return;
        if (tick % 10 == 0) want(centerX, centerZ);
        long until = System.nanoTime() + BUDGET_NS;
        while (System.nanoTime() < until && copyNext(tick)) ;
    }

    private void flush(int tick) {
        if (changedAt.isEmpty()) return;
        List<BlockPos> at = changedAt;
        List<BlockState> from = changedFrom, to = changedTo;
        changedAt = new ArrayList<>();
        changedFrom = new ArrayList<>();
        changedTo = new ArrayList<>();
        work(() -> {
            for (int i = 0; i < at.size(); i++) changed(tick, at.get(i), palette.id(from.get(i)), palette.id(to.get(i)));
        });
    }

    /** Queues loaded chunks around the player that were not seen yet, nearest first. */
    private void want(int cx, int cz) {
        for (int r = 0; r <= radius; r++) {
            for (int dx = -r; dx <= r; dx++) {
                int step = Math.abs(dx) == r ? 1 : 2 * r;
                for (int dz = -r; dz <= r; dz += step) {
                    long key = ChunkPos.asLong(cx + dx, cz + dz);
                    if (!wanted.contains(key) && level.getChunkSource().getChunk(cx + dx, cz + dz, false) != null) {
                        wanted.add(key);
                        queue.addLast(key);
                    }
                }
            }
        }
    }

    private boolean copyNext(int tick) {
        if (copying == null) {
            Long key = queue.pollFirst();
            if (key == null) return false;
            copying = level.getChunkSource().getChunk(ChunkPos.getX(key), ChunkPos.getZ(key), false);
            nextSection = 0;
            if (copying == null) {
                wanted.remove(key.longValue());
                return true;
            }
        }
        LevelChunkSection[] sections = copying.getSections();
        if (nextSection >= sections.length) {
            copying = null;
            return true;
        }
        LevelChunkSection s = sections[nextSection];
        int x = copying.getPos().x, y = copying.getSectionYFromSectionIndex(nextSection++), z = copying.getPos().z;
        PalettedContainer<BlockState> states = s.hasOnlyAir() ? null : s.getStates().copy();
        work(() -> section(tick, x, y, z, states));
        return true;
    }

    /** The rest of the queue at once, then the finished arena; nothing may be added afterwards. */
    CompletableFuture<Result> finish(int tick) {
        flush(tick);
        CompletableFuture<Result> done = new CompletableFuture<>();
        worker.execute(() -> {
            try {
                live.clear();
                early.clear();
                blocks.trim(snapshot);
                done.complete(new Result(palette, blocks, snapshot));
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        worker.shutdown();
        return done;
    }

    void discard() {
        worker.shutdownNow();
    }

    record Result(BlockPalette palette, BlockTimeline blocks, Snapshot snapshot) {}

    private void work(Runnable job) {
        worker.execute(() -> {
            try {
                job.run();
            } catch (RuntimeException e) {
                Reference.LOGGER.error("The replay recorder lost a piece of the arena", e);
            }
        });
    }

    // ---- worker thread ----

    private void changed(int tick, BlockPos pos, int was, int now) {
        long key = SectionPos.asLong(pos);
        int cell = Snapshot.index(pos.getX(), pos.getY(), pos.getZ());
        Live s = live.get(key);
        if (s == null) {
            if (full) return;
            IntArrayList undo = early.computeIfAbsent(key, k -> new IntArrayList());
            undo.add(cell);
            undo.add(was);
        } else {
            was = s.cells == null ? s.fill : s.cells[cell];
            if (was != now) own(s)[cell] = (char) now;
        }
        blocks.add(tick, pos.getX(), pos.getY(), pos.getZ(), was, now);
    }

    private char[] own(Live s) {
        if (!s.owned) {
            char[] cells = s.cells == null ? new char[4096] : s.cells.clone();
            if (s.cells == null) Arrays.fill(cells, (char) s.fill);
            s.cells = cells;
            s.owned = true;
            bytes += CELL_BYTES;
        }
        return s.cells;
    }

    private void section(int tick, int x, int y, int z, PalettedContainer<BlockState> states) {
        long key = SectionPos.asLong(x, y, z);
        Live known = live.get(key);
        if (known == null && full) return;
        int fill = 0;
        char[] cells = null;
        if (states != null) {
            if (states.bitsPerEntry() == 0) fill = palette.id(states.get(0, 0, 0));
            else cells = decode(states);
        }
        if (known != null) {
            compare(tick, x, y, z, known, cells, fill);
            return;
        }

        Live s = new Live();
        s.cells = cells;
        s.fill = fill;
        live.put(key, s);
        IntArrayList undo = early.remove(key);
        char[] first = cells;
        if (undo != null) {
            first = own(s).clone();
            for (int i = undo.size() - 2; i >= 0; i -= 2) first[undo.getInt(i)] = (char) undo.getInt(i + 1);
        }
        if (first != null) bytes += CELL_BYTES;
        snapshot.put(x, y, z, first, fill);
        if (bytes > maxBytes) {
            full = true;
            early.clear();
            Reference.LOGGER.warn("The replay holds as much of the arena as it may; the rest is left out");
        }
    }

    /** States by {@link Snapshot#index}; neighbours are mostly equal, so the palette is rarely asked. */
    private char[] decode(PalettedContainer<BlockState> states) {
        char[] cells = new char[4096];
        BlockState last = null;
        char id = 0;
        for (int i = 0; i < 4096; i++) {
            BlockState s = states.get(i & 15, i >> 8, i >> 4 & 15);
            if (s != last) id = (char) palette.id(last = s);
            cells[i] = id;
        }
        return cells;
    }

    private void compare(int tick, int x, int y, int z, Live known, char[] cells, int fill) {
        if (cells == null && known.cells == null && known.fill == fill) return;
        for (int i = 0; i < 4096; i++) {
            int now = cells == null ? fill : cells[i];
            int was = known.cells == null ? known.fill : known.cells[i];
            if (now == was) continue;
            blocks.add(tick, (x << 4) + (i & 15), (y << 4) + (i >> 8), (z << 4) + (i >> 4 & 15), was, now);
            own(known)[i] = (char) now;
        }
    }
}
