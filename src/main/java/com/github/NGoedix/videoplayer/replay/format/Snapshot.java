package com.github.NGoedix.videoplayer.replay.format;

import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The arena as it was first seen, in pieces of 16x16x16 blocks, so a replay needs no server. Only block states: light and
 * biomes are the viewer's business, and what signs, banners and heads carry is not kept.
 */
public final class Snapshot {

    /** One piece. {@code x,y,z} count sections, not blocks. */
    public final class Section {
        public final int x, y, z;
        /** One palette id per block, ordered y, z, x; null when the whole piece is {@code fill}. */
        private final char[] cells;
        private final int fill;

        private Section(int x, int y, int z, char[] cells, int fill) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.cells = cells;
            this.fill = fill;
        }

        /** The same block everywhere. */
        public boolean uniform() {
            return cells == null;
        }

        public boolean onlyAir() {
            return cells == null && palette.state(fill).isAir();
        }

        /** With coordinates inside the piece, 0-15. */
        public BlockState get(int x, int y, int z) {
            return palette.state(cells == null ? fill : cells[index(x, y, z)]);
        }
    }

    private final BlockPalette palette;
    private final Map<Long, Section> sections = new HashMap<>();

    public Snapshot(BlockPalette palette) {
        this.palette = palette;
    }

    public static int index(int x, int y, int z) {
        return (y & 15) << 8 | (z & 15) << 4 | x & 15;
    }

    /** @param cells palette ids by {@link #index}, kept as is; null for a piece filled with {@code fill} */
    public void put(int x, int y, int z, char[] cells, int fill) {
        sections.put(SectionPos.asLong(x, y, z), new Section(x, y, z, cells, fill));
    }

    public int size() {
        return sections.size();
    }

    /** False for a place the recording client never saw. */
    public boolean has(int sectionX, int sectionY, int sectionZ) {
        return sections.containsKey(SectionPos.asLong(sectionX, sectionY, sectionZ));
    }

    /** By block position; air where nothing was seen. */
    public BlockState get(int x, int y, int z) {
        Section s = sections.get(SectionPos.asLong(x >> 4, y >> 4, z >> 4));
        return s == null ? Blocks.AIR.defaultBlockState() : s.get(x, y, z);
    }

    public void forEachSection(Consumer<Section> action) {
        sections.values().forEach(action);
    }

    void write(Bytes out) {
        List<Section> all = new ArrayList<>(sections.values());
        all.sort(Comparator.<Section>comparingInt(s -> s.x).thenComparingInt(s -> s.z).thenComparingInt(s -> s.y));
        out.varint(all.size());
        int[] local = new int[palette.size()];
        for (Section s : all) {
            out.signed(s.x);
            out.signed(s.y);
            out.signed(s.z);
            if (s.cells == null) {
                out.varint(1);
                out.varint(s.fill);
                continue;
            }
            // A palette of its own keeps nearly every section at one byte per block, which deflate then shrinks well.
            Arrays.fill(local, -1);
            int[] used = new int[16];
            int n = 0;
            for (char c : s.cells) {
                if (local[c] >= 0) continue;
                if (n == used.length) used = Arrays.copyOf(used, n * 2);
                used[n] = c;
                local[c] = n++;
            }
            out.varint(n);
            for (int i = 0; i < n; i++) out.varint(used[i]);
            if (n == 1) continue;
            byte[] low = new byte[4096];
            for (int i = 0; i < 4096; i++) low[i] = (byte) local[s.cells[i]];
            out.raw(low, 4096);
            if (n <= 256) continue;
            for (int i = 0; i < 4096; i++) low[i] = (byte) (local[s.cells[i]] >> 8);
            out.raw(low, 4096);
        }
    }

    static Snapshot read(Bytes in, BlockPalette palette) throws IOException {
        Snapshot snap = new Snapshot(palette);
        int count = in.count(1);
        byte[] low = new byte[4096], high = new byte[4096];
        for (int k = 0; k < count; k++) {
            int x = in.signed(), y = in.signed(), z = in.signed();
            int n = in.varint();
            if (n < 1 || n > 4096) throw new IOException("Broken section in replay");
            in.charge(n == 1 ? 32 : 2048);
            char[] used = new char[n];
            for (int i = 0; i < n; i++) used[i] = (char) palette.check(in.varint());
            if (n == 1) {
                snap.put(x, y, z, null, used[0]);
                continue;
            }
            in.raw(low);
            if (n > 256) in.raw(high);
            char[] cells = new char[4096];
            for (int i = 0; i < 4096; i++) {
                int id = low[i] & 0xFF | (n > 256 ? (high[i] & 0xFF) << 8 : 0);
                if (id >= n) throw new IOException("Broken section in replay");
                cells[i] = used[id];
            }
            snap.put(x, y, z, cells, 0);
        }
        return snap;
    }
}
