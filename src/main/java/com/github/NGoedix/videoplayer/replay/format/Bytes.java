package com.github.NGoedix.videoplayer.replay.format;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/** A growing byte buffer with the few encodings the replay file needs, and its reader. */
final class Bytes {

    private byte[] data;
    private int size;
    private int at;
    /** Numbers that may still be unpacked, shared by all sections of a file; see {@link #charge}. */
    private long[] room = {Long.MAX_VALUE};

    Bytes() {
        data = new byte[4096];
    }

    Bytes(byte[] content) {
        data = content;
        size = content.length;
    }

    Bytes(byte[] content, long[] room) {
        this(content);
        this.room = room;
    }

    /** Before anything is allocated that a few bytes of the file can ask for: a tiny file must not fill the memory. */
    void charge(long numbers) throws IOException {
        if ((room[0] -= numbers) < 0) throw new IOException("Replay too large for this game's memory");
    }

    byte[] array() {
        return data;
    }

    int size() {
        return size;
    }

    private void room(int extra) {
        if (size + extra > data.length) data = Arrays.copyOf(data, Math.max(size + extra, data.length + (data.length >> 1)));
    }

    void u8(int v) {
        if (size == data.length) room(1);
        data[size++] = (byte) v;
    }

    int u8() throws IOException {
        if (at >= size) throw new IOException("Replay section ends too early");
        return data[at++] & 0xFF;
    }

    void varint(int v) {
        while ((v & ~0x7F) != 0) {
            u8(v & 0x7F | 0x80);
            v >>>= 7;
        }
        u8(v);
    }

    int varint() throws IOException {
        int out = 0;
        for (int shift = 0; shift < 35; shift += 7) {
            int b = u8();
            out |= (b & 0x7F) << shift;
            if ((b & 0x80) == 0) return out;
        }
        throw new IOException("Broken number in replay");
    }

    void signed(int v) {
        varint(v << 1 ^ v >> 31);
    }

    int signed() throws IOException {
        int v = varint();
        return v >>> 1 ^ -(v & 1);
    }

    /** A length that is about to be allocated: every element takes at least {@code 1/perByte} byte in the file. */
    int count(int perByte) throws IOException {
        int n = varint();
        if (n < 0 || n > (long) (size - at) * perByte) throw new IOException("Broken length in replay");
        return n;
    }

    void text(String s) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        varint(b.length);
        raw(b, b.length);
    }

    String text() throws IOException {
        int n = count(1);
        String s = new String(data, at, n, StandardCharsets.UTF_8);
        at += n;
        return s;
    }

    void raw(byte[] b, int n) {
        room(n);
        System.arraycopy(b, 0, data, size, n);
        size += n;
    }

    void raw(byte[] into) throws IOException {
        if (into.length > size - at) throw new IOException("Replay section ends too early");
        System.arraycopy(data, at, into, 0, into.length);
        at += into.length;
    }

    /** Differences between neighbours, with runs of "the same again" as one count: what replay columns mostly are. */
    void column(int[] v, int n) {
        int last = 0;
        for (int i = 0; i < n; ) {
            int d = v[i] - last;
            if (d != 0) {
                signed(d);
                last = v[i++];
                continue;
            }
            int run = i;
            while (run < n && v[run] == last) run++;
            u8(0);
            varint(run - i);
            i = run;
        }
    }

    int[] column(int n) throws IOException {
        charge(n);
        int[] v = new int[n];
        int last = 0;
        for (int i = 0; i < n; ) {
            int d = signed();
            if (d != 0) {
                v[i++] = last += d;
                continue;
            }
            int run = varint();
            if (run <= 0 || run > n - i) throw new IOException("Broken run in replay");
            Arrays.fill(v, i, i += run, last);
        }
        return v;
    }
}
