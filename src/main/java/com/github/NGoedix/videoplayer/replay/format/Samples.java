package com.github.NGoedix.videoplayer.replay.format;

import java.io.IOException;
import java.util.Arrays;

/**
 * Rows of whole numbers by tick, with a row only where something changed: somebody standing still for a minute costs one
 * row, not 1200. A row holds until the next one.
 */
final class Samples {

    /** No replay is anywhere near this long (28 hours); a file that claims so is broken. */
    static final int MAX_ROWS = 2_000_000;

    private final int columns;
    private int size;
    private int[] ticks;
    private int[][] cols;
    /** Where the last lookup ended: playback asks for the same or the next tick nearly every time. */
    private int hint;

    Samples(int columns) {
        this.columns = columns;
        ticks = new int[4];
        cols = new int[columns][4];
    }

    int size() {
        return size;
    }

    int tick(int row) {
        return ticks[row];
    }

    int get(int row, int column) {
        return cols[column][row];
    }

    /** Ticks must not go backwards. The same tick again replaces its row. */
    void add(int tick, int... row) {
        if (size > 0) {
            boolean same = true;
            for (int c = 0; c < columns && same; c++) same = cols[c][size - 1] == row[c];
            if (same) return;
            if (ticks[size - 1] == tick) size--;
        }
        if (size == ticks.length) {
            int room = size * 2;
            ticks = Arrays.copyOf(ticks, room);
            for (int c = 0; c < columns; c++) cols[c] = Arrays.copyOf(cols[c], room);
        }
        ticks[size] = tick;
        for (int c = 0; c < columns; c++) cols[c][size] = row[c];
        size++;
    }

    /** The row in force at {@code tick}, -1 before the first. */
    int row(int tick) {
        int h = hint;
        if (h < size && ticks[h] <= tick) {
            if (h + 1 == size || ticks[h + 1] > tick) return h;
            if (h + 2 == size || ticks[h + 2] > tick) return hint = h + 1;
        }
        int i = Arrays.binarySearch(ticks, 0, size, tick);
        if (i < 0) i = -i - 2;
        if (i >= 0) hint = i;
        return i;
    }

    /** The row to blend {@code row} (in force at {@code tick}) with on the way to the next tick; itself when nothing changes. */
    int next(int row, int tick) {
        return row + 1 < size && ticks[row + 1] == tick + 1 ? row + 1 : row;
    }

    void write(Bytes out) {
        out.varint(size);
        out.column(ticks, size);
        for (int[] c : cols) out.column(c, size);
    }

    static Samples read(Bytes in, int columns) throws IOException {
        int n = in.varint();
        if (n < 0 || n > MAX_ROWS) throw new IOException("Broken length in replay");
        Samples s = new Samples(columns);
        s.size = n;
        s.ticks = in.column(n);
        for (int c = 0; c < columns; c++) s.cols[c] = in.column(n);
        for (int i = 1; i < n; i++) if (s.ticks[i] <= s.ticks[i - 1]) throw new IOException("Broken ticks in replay");
        return s;
    }
}
