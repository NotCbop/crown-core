package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/**
 * The circuit seen from above, drawn from the corners of the server's own racing line. Places on it are counted in
 * corners: 0 is the finish line, 13.5 is halfway from corner 13 to 14, {@link #corners} is the finish line again.
 * The line is worked out once, in whole pixels, and kept as a handful of rectangles.
 */
final class AceRaceTrack {

    private static final int STEPS = 8;

    /** Corners in one lap. */
    final int corners;
    /** The corner each checkpoint stands on; the last one is the finish line. */
    final int[] checkpoints;
    final int width, height;

    private final float[] worldX, worldZ;
    private final float[] lineX, lineY;
    private final List<Run> runs = new ArrayList<>();
    private final int[] bed, road;

    /** A straight row or column of the line, from place {@code from} to {@code to}. */
    private record Run(int x0, int y0, int x1, int y1, float from, float to) {}

    /** @param path x,z pairs in blocks ending on the finish line */
    AceRaceTrack(int[] path, int[] checkpoints, int maxWidth, int maxHeight) {
        corners = path.length / 2;
        this.checkpoints = checkpoints;
        worldX = new float[corners + 1];
        worldZ = new float[corners + 1];
        for (int i = 0; i <= corners; i++) {
            int at = (i + corners - 1) % corners;
            worldX[i] = path[at * 2];
            worldZ[i] = path[at * 2 + 1];
        }
        int count = corners * STEPS + 1;
        lineX = new float[count];
        lineY = new float[count];
        for (int i = 0; i < count; i++) {
            int corner = Math.min(corners - 1, i / STEPS);
            float t = i / (float) STEPS - corner;
            lineX[i] = curve(worldX, corner, t);
            lineY[i] = curve(worldZ, corner, t);
        }
        float[] size = fit(maxWidth, maxHeight);
        width = Math.round(size[0]);
        height = Math.round(size[1]);
        trace();
        bed = cover(2);
        road = cover(1);
    }

    /** Lays the line into the box, turned on its side when it is taller than wide. */
    private float[] fit(int maxWidth, int maxHeight) {
        float[] x = range(lineX), y = range(lineY);
        float w = Math.max(1f, x[1] - x[0]), h = Math.max(1f, y[1] - y[0]);
        boolean turn = Math.min(maxWidth / h, maxHeight / w) > Math.min(maxWidth / w, maxHeight / h);
        float scale = turn ? Math.min(maxWidth / h, maxHeight / w) : Math.min(maxWidth / w, maxHeight / h);
        for (int i = 0; i < lineX.length; i++) {
            float px = (lineX[i] - x[0]) * scale, py = (lineY[i] - y[0]) * scale;
            lineX[i] = turn ? py : px;
            lineY[i] = turn ? w * scale - px : py;
        }
        return turn ? new float[]{h * scale, w * scale} : new float[]{w * scale, h * scale};
    }

    private static float[] range(float[] v) {
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (float f : v) {
            min = Math.min(min, f);
            max = Math.max(max, f);
        }
        return new float[]{min, max};
    }

    /**
     * Rounds the corners off. A cardinal spline whose handles are never longer than the shorter neighbour, so corners
     * that stand close together do not throw loops.
     */
    private float curve(float[] v, int corner, float t) {
        int before = (corner + corners - 1) % corners, after = (corner + 2) % corners;
        float here = length(corner, corner + 1);
        float in = (v[corner + 1] - v[before]) * 0.5f * Math.min(1f, 2f * here / (here + length(before, corner)));
        float out = (v[after] - v[corner]) * 0.5f * Math.min(1f, 2f * here / (here + length(corner + 1, after)));
        float limit = here * 0.9f;
        in = Math.max(-limit, Math.min(limit, in));
        out = Math.max(-limit, Math.min(limit, out));
        float t2 = t * t, t3 = t2 * t;
        return (2 * t3 - 3 * t2 + 1) * v[corner] + (t3 - 2 * t2 + t) * in + (3 * t2 - 2 * t3) * v[corner + 1] + (t3 - t2) * out;
    }

    private float length(int a, int b) {
        return Math.max(0.01f, (float) Math.hypot(worldX[a] - worldX[b], worldZ[a] - worldZ[b]));
    }

    /** Turns the curve into pixels and those into straight runs. */
    private void trace() {
        int x = Math.round(lineX[0]), y = Math.round(lineY[0]);
        int startX = x, startY = y;
        float from = 0f, last = 0f;
        for (int i = 1; i < lineX.length; i++) {
            int steps = Math.max(1, (int) Math.ceil(2 * Math.max(Math.abs(lineX[i] - lineX[i - 1]), Math.abs(lineY[i] - lineY[i - 1]))));
            for (int s = 1; s <= steps; s++) {
                float t = s / (float) steps, at = (i - 1 + t) / STEPS;
                int nx = Math.round(lineX[i - 1] + (lineX[i] - lineX[i - 1]) * t);
                int ny = Math.round(lineY[i - 1] + (lineY[i] - lineY[i - 1]) * t);
                if (nx == x && ny == y) continue;
                if (nx != startX && ny != startY) {
                    runs.add(new Run(startX, startY, x, y, from, last));
                    startX = nx;
                    startY = ny;
                    from = at;
                }
                x = nx;
                y = ny;
                last = at;
            }
        }
        runs.add(new Run(startX, startY, x, y, from, corners));
    }

    /** Everything within {@code reach} pixels of the line as few rectangles: x, y, w, h each. */
    private int[] cover(int reach) {
        int w = width + 2 * reach + 1, h = height + 2 * reach + 1;
        boolean[][] on = new boolean[h][w];
        for (Run r : runs) {
            for (int y = Math.min(r.y0, r.y1); y <= Math.max(r.y0, r.y1) + 2 * reach; y++) {
                for (int x = Math.min(r.x0, r.x1); x <= Math.max(r.x0, r.x1) + 2 * reach; x++) {
                    if (y < h && x < w) on[y][x] = true;
                }
            }
        }
        List<Integer> out = new ArrayList<>();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!on[y][x]) continue;
                int right = x;
                while (right < w && on[y][right]) right++;
                int bottom = y + 1;
                while (bottom < h && filled(on[bottom], x, right)) bottom++;
                for (int cy = y; cy < bottom; cy++) for (int cx = x; cx < right; cx++) on[cy][cx] = false;
                out.addAll(List.of(x - reach, y - reach, right - x, bottom - y));
            }
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }

    private static boolean filled(boolean[] row, int from, int to) {
        for (int x = from; x < to; x++) if (!row[x]) return false;
        return true;
    }

    // ---- places ----

    float x(float place) {
        return along(lineX, place);
    }

    float y(float place) {
        return along(lineY, place);
    }

    private float along(float[] line, float place) {
        float at = Math.max(0f, Math.min(corners, place)) * STEPS;
        int i = Math.min(line.length - 2, (int) at);
        return line[i] + (line[i + 1] - line[i]) * (at - i);
    }

    /** Where between two corners somebody standing at a spot in the world is. */
    float locate(double x, double z, int from, int to) {
        double best = Double.MAX_VALUE;
        float place = from;
        for (int i = Math.max(0, from); i < Math.min(corners, to); i++) {
            double dx = worldX[i + 1] - worldX[i], dz = worldZ[i + 1] - worldZ[i];
            double length = dx * dx + dz * dz;
            double t = length < 1e-6 ? 1 : Math.max(0, Math.min(1, ((x - worldX[i]) * dx + (z - worldZ[i]) * dz) / length));
            double off = Math.pow(worldX[i] + dx * t - x, 2) + Math.pow(worldZ[i] + dz * t - z, 2);
            if (off < best) {
                best = off;
                place = (float) (i + t);
            }
        }
        return place;
    }

    /** The corner where the way to checkpoint {@code next} (1-based) begins. */
    int legStart(int next) {
        return next <= 1 ? 0 : checkpoints[Math.min(next, checkpoints.length) - 2];
    }

    int legEnd(int next) {
        return checkpoints[Math.max(1, Math.min(next, checkpoints.length)) - 1];
    }

    // ---- drawing, at 0,0 ----

    /**
     * @param done how far the lap is, in corners: that part of the road is gold
     * @param glow 1..0 while the gold of the lap just finished fades from the whole road
     */
    void draw(GuiGraphics g, float done, float glow, int surface, float alpha) {
        Draw.begin();
        fill(g, bed, Ink.a(alpha, Ink.dark(surface, 0.62f)));
        fill(g, road, Ink.a(alpha, Ink.mix(Ink.light(surface, 0.72f), Ink.GOLD_WARM, glow)));
        int gold = Ink.a(alpha, Ink.GOLD_WARM);
        for (Run r : runs) {
            if (r.from >= done) break;
            float part = r.to <= done || r.to <= r.from ? 1f : (done - r.from) / (r.to - r.from);
            int x1 = r.x0 + Math.round((r.x1 - r.x0) * part), y1 = r.y0 + Math.round((r.y1 - r.y0) * part);
            Draw.fill(g, Math.min(r.x0, x1) - 1, Math.min(r.y0, y1) - 1, Math.max(r.x0, x1) + 2, Math.max(r.y0, y1) + 2, gold);
        }
        for (int i = 0; i < checkpoints.length - 1; i++) {
            int x = Math.round(x(checkpoints[i])), y = Math.round(y(checkpoints[i]));
            if (checkpoints[i] <= done + 0.01f || glow > 0.5f) {
                Kit.diamond(g, x - 3, y - 3, 7, alpha);
            } else {
                Kit.rhombus(g, x - 3, y - 3, 7, Ink.a(alpha, Ink.dark(surface, 0.62f)));
                Kit.rhombus(g, x - 2, y - 2, 5, Ink.a(alpha, Ink.WHITE));
            }
        }
        Draw.end(g);
    }

    private static void fill(GuiGraphics g, int[] boxes, int argb) {
        for (int i = 0; i < boxes.length; i += 4) {
            Draw.fill(g, boxes[i], boxes[i + 1], boxes[i] + boxes[i + 2], boxes[i + 1] + boxes[i + 3], argb);
        }
    }
}
