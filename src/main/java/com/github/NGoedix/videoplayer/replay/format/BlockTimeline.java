package com.github.NGoedix.videoplayer.replay.format;

import it.unimi.dsi.fastutil.longs.Long2IntLinkedOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.util.Arrays;

/**
 * Every block change, in order, with what was there before, so the world can be run forwards and backwards.
 * "The world at tick T" is the {@link Snapshot} plus every change with a tick up to and including T; the snapshot by
 * itself is tick -1.
 */
public final class BlockTimeline {

    @FunctionalInterface
    public interface Sink {
        void set(int x, int y, int z, BlockState state);
    }

    private final BlockPalette palette;
    private int size;
    private int[] ticks = new int[256];
    private long[] at = new long[256];
    private int[] was = new int[256];
    private int[] now = new int[256];

    public BlockTimeline(BlockPalette palette) {
        this.palette = palette;
    }

    public int size() {
        return size;
    }

    /** In order of tick. */
    public void add(int tick, int x, int y, int z, int oldId, int newId) {
        if (oldId == newId) return;
        if (size == ticks.length) {
            int room = size * 2;
            ticks = Arrays.copyOf(ticks, room);
            at = Arrays.copyOf(at, room);
            was = Arrays.copyOf(was, room);
            now = Arrays.copyOf(now, room);
        }
        ticks[size] = tick;
        at[size] = BlockPos.asLong(x, y, z);
        was[size] = oldId;
        now[size++] = newId;
    }

    /** Forgets changes in places the snapshot does not have: they would float in nothing. */
    public void trim(Snapshot seen) {
        int kept = 0;
        for (int i = 0; i < size; i++) {
            if (!seen.has(BlockPos.getX(at[i]) >> 4, BlockPos.getY(at[i]) >> 4, BlockPos.getZ(at[i]) >> 4)) continue;
            ticks[kept] = ticks[i];
            at[kept] = at[i];
            was[kept] = was[i];
            now[kept++] = now[i];
        }
        size = kept;
    }

    /**
     * Takes the world from one tick to another, in either direction. Each block is set at most once, to what it is at
     * {@code toTick}, so a jump of ten minutes costs no more than the blocks that really differ.
     *
     * @param fromTick the tick the world shows now, -1 for the bare snapshot
     */
    public void applyTo(int fromTick, int toTick, Sink sink) {
        if (fromTick == toTick) return;
        boolean forward = toTick > fromTick;
        int a = after(Math.min(fromTick, toTick)), b = after(Math.max(fromTick, toTick));
        if (a == b) return;
        if (b - a == 1) {
            set(at[a], forward ? now[a] : was[a], sink);
            return;
        }
        Long2IntLinkedOpenHashMap last = new Long2IntLinkedOpenHashMap();
        if (forward) for (int i = a; i < b; i++) last.put(at[i], now[i]);
        else for (int i = b - 1; i >= a; i--) last.put(at[i], was[i]);
        last.long2IntEntrySet().fastForEach(e -> set(e.getLongKey(), e.getIntValue(), sink));
    }

    private void set(long pos, int id, Sink sink) {
        sink.set(BlockPos.getX(pos), BlockPos.getY(pos), BlockPos.getZ(pos), palette.state(id));
    }

    /** How many changes happened up to and including {@code tick}. */
    private int after(int tick) {
        int lo = 0, hi = size;
        while (lo < hi) {
            int mid = lo + hi >>> 1;
            if (ticks[mid] <= tick) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }

    void write(Bytes out) {
        out.varint(size);
        out.column(ticks, size);
        int[] c = new int[size];
        for (int i = 0; i < size; i++) c[i] = BlockPos.getX(at[i]);
        out.column(c, size);
        for (int i = 0; i < size; i++) c[i] = BlockPos.getY(at[i]);
        out.column(c, size);
        for (int i = 0; i < size; i++) c[i] = BlockPos.getZ(at[i]);
        out.column(c, size);
        out.column(was, size);
        out.column(now, size);
    }

    static BlockTimeline read(Bytes in, BlockPalette palette) throws IOException {
        BlockTimeline t = new BlockTimeline(palette);
        int n = in.varint();
        if (n < 0 || n > 50_000_000) throw new IOException("Broken length in replay");
        t.size = n;
        t.ticks = in.column(n);
        int[] x = in.column(n), y = in.column(n), z = in.column(n);
        t.was = in.column(n);
        t.now = in.column(n);
        t.at = new long[n];
        for (int i = 0; i < n; i++) {
            t.at[i] = BlockPos.asLong(x[i], y[i], z[i]);
            palette.check(t.was[i]);
            palette.check(t.now[i]);
            if (i > 0 && t.ticks[i] < t.ticks[i - 1]) throw new IOException("Broken ticks in replay");
        }
        return t;
    }
}
