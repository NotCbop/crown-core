package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;

import java.util.Arrays;
import java.util.Random;

/**
 * One island of Rocket Spleef Rush seen from the side: a slab of blocks in the game's two checker tones that loses its
 * blocks in craters, the way rockets take it apart. Each island number always breaks in the same pattern.
 */
final class RocketSpleefIsland {

    static final int WIDTH = 45;

    private static final int CELL = 5;
    private static final int COLS = 9;
    private static final int[] ROWS = {9, 9, 7, 5, 3};
    private static final int CELLS = 33;
    private static final int STEPS = 20;
    private static final long FALL_MS = 650;
    /** An outline turns solid this long after it was announced (70 ticks on the server). */
    private static final long OUTLINE_MS = 3500;
    /** The second tone of the game's checker strip; the first one is its colour. */
    private static final int SECOND = 0xF95989;
    /** What an island left behind fades to: still readable on the purple, but clearly over. */
    private static final int ASH = 0x7A4A78;

    final int id;
    /** World box: x1, y1, z1, x2, y2, z2. */
    int[] box = new int[6];

    /** Cells in the order in which they survive: the last ones go first. */
    private final int[] order;
    /** When a cell went, by row * COLS + column; 0 while it stands, -1 where the slab has none. */
    private final long[] goneAt = new long[ROWS.length * COLS];
    private final Motion.Glide dying = new Motion.Glide(900f, 0f);
    private int standing = CELLS;
    private boolean outline;
    private long since;

    RocketSpleefIsland(int id, boolean outline, int left, long now) {
        this.id = id;
        this.outline = outline;
        this.since = outline ? now : now - OUTLINE_MS;
        Arrays.fill(goneAt, -1);
        order = breakOrder(new Random(id * 7919L));
        for (int cell : order) goneAt[cell] = 0;
        setLeft(left, now - 60_000);
    }

    /** Craters open one after the other from the top, and the ragged rest goes at random. */
    private static int[] breakOrder(Random random) {
        float[] rank = new float[ROWS.length * COLS];
        Arrays.fill(rank, -1f);
        int[] cells = new int[CELLS];
        int n = 0;
        for (int row = 0; row < ROWS.length; row++) {
            for (int col = edge(row); col < COLS - edge(row); col++) {
                int cell = row * COLS + col;
                cells[n++] = cell;
                rank[cell] = random.nextFloat() * 4f;
            }
        }
        for (int crater = 0; crater < 4; crater++) {
            int at = random.nextInt(COLS);
            for (int cell : cells) {
                float dx = cell % COLS - at, dy = cell / COLS;
                float far = (float) Math.sqrt(dx * dx + dy * dy);
                if (far < 1.9f && rank[cell] < 5f) rank[cell] = 30f - crater * 5f - far;
            }
        }
        return Arrays.stream(cells).boxed().sorted((a, b) -> Float.compare(rank[a], rank[b])).mapToInt(Integer::intValue).toArray();
    }

    private static int edge(int row) {
        return (COLS - ROWS[row]) / 2;
    }

    boolean outline() {
        return outline;
    }

    void solidify(long now) {
        if (!outline) return;
        outline = false;
        since = Math.max(since, now - OUTLINE_MS);
    }

    /** @param left how much still stands, in twentieths */
    void setLeft(int left, long now) {
        int target = Math.max(0, Math.min(CELLS, (int) Math.ceil(CELLS * left / (float) STEPS)));
        for (int i = standing - 1, wait = 0; i >= target; i--, wait += 24) goneAt[order[i]] = Math.max(1, now + wait);
        standing = Math.min(standing, target);
    }

    boolean gone(long now) {
        return standing == 0 && now - goneAt[order[0]] > FALL_MS;
    }

    /** @param old a newer island is up, so this one is about to crumble: it loses its colour */
    void draw(GuiGraphics g, float x, float y, float alpha, boolean old, long now) {
        float dead = dying.to(old ? 1f : 0f);
        float built = built(now);
        g.pose().pushMatrix();
        g.pose().translate(x - WIDTH / 2f, y);
        Draw.begin();
        for (int cell : order) {
            int col = cell % COLS, row = cell / COLS;
            long gone = goneAt[cell];
            if (gone != 0 && now >= gone) {
                fall(g, col, row, (now - gone) / (float) FALL_MS, alpha, dead);
            } else if (built < 1f && (col + 1 + row % 2 * 0.5f) / (COLS + 1f) > built) {
                Draw.fill(g, col * CELL, row * CELL, (col + 1) * CELL, (row + 1) * CELL, Ink.a(alpha * 0.34f, Ink.light(tone(col, row, 0f), 0.55f)));
            } else {
                block(g, col, row, alpha, dead, now);
            }
        }
        Draw.end(g);
        g.pose().popMatrix();
    }

    /** How deep the ground lies below the island's top for somebody 8 px wide standing {@code offset} px off its middle. */
    int depth(float offset, long now) {
        int from = (int) Math.floor((offset - 3f + WIDTH / 2f) / CELL), to = (int) Math.floor((offset + 3f + WIDTH / 2f) / CELL);
        for (int row = 0; row < ROWS.length; row++) {
            for (int col = Math.max(0, from); col <= Math.min(COLS - 1, to); col++) if (stands(col, row, now)) return row * CELL;
        }
        return 0;
    }

    /** How far the outline has filled in; it waits just short of the end until the server says it is solid. */
    private float built(long now) {
        float p = Ink.clamp01((now - since) / (float) OUTLINE_MS);
        return outline ? p * 0.88f : p;
    }

    private void block(GuiGraphics g, int col, int row, float alpha, float dead, long now) {
        int x = col * CELL, y = row * CELL, rgb = tone(col, row, dead);
        Draw.fill(g, x, y, x + CELL, y + CELL, Ink.a(alpha, rgb));
        if (!stands(col, row - 1, now)) Draw.fill(g, x, y, x + CELL, y + 1, Ink.a(alpha, Ink.light(rgb, 0.45f * (1f - 0.6f * dead))));
        if (!stands(col, row + 1, now)) Draw.fill(g, x, y + CELL - 1, x + CELL, y + CELL, Ink.a(alpha, Ink.dark(rgb, 0.4f)));
    }

    private void fall(GuiGraphics g, int col, int row, float t, float alpha, float dead) {
        if (t >= 1f) return;
        float drop = Motion.reduced() ? 0f : 26f * t * t;
        g.pose().pushMatrix();
        g.pose().translate(0f, drop);
        Draw.fill(g, col * CELL, row * CELL, (col + 1) * CELL, (row + 1) * CELL, Ink.a(alpha * (1f - t), tone(col, row, dead)));
        g.pose().popMatrix();
    }

    private boolean stands(int col, int row, long now) {
        if (row < 0 || row >= ROWS.length) return false;
        long gone = goneAt[row * COLS + col];
        return gone == 0 || gone > now;
    }

    private static int tone(int col, int row, float dead) {
        // The strip's tones are close together; on single blocks they need a little more between them.
        int rgb = (col + row & 1) == 0 ? Games.of("rsr").rgb() : Ink.dark(SECOND, 0.1f);
        return Ink.mix(Ink.dark(rgb, row * 0.12f), ASH, 0.68f * dead);
    }
}
