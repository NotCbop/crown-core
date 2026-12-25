package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/**
 * The arena from above, north up, on the game's own checkered ground: the border closing in, the ring it will stop at,
 * you and the airdrop. It moves closer after every shrink, so the last ten blocks fill the picture like the first 277.
 */
final class SurvivalGamesMap {

    static final int SIZE = 74;
    private static final int IN = 1;
    private static final int FIELD = SIZE - 2 * IN;
    private static final int MIDDLE = SIZE / 2;
    /** Every arena is built around this column. */
    private static final double CENTRE = 0.5;
    private static final int STORM = 0x260B2B;
    private static final int LINE = 0xBDFBFF;
    /** The border while it moves; the storm itself turns red then. */
    private static final int CLOSING = 0xFF6A5A;
    /** Grass, so that inside reads as safe at a glance. */
    private static final int GRASS = 0x3E8F4A;

    /** Somebody on the map; {@code yaw} as Minecraft counts it. */
    record Spot(double x, double z, float yaw) {
        float fromCentre(boolean square) {
            double dx = x - CENTRE, dz = z - CENTRE;
            return (float) (square ? Math.max(Math.abs(dx), Math.abs(dz)) : Math.sqrt(dx * dx + dz * dz));
        }

        float distance(double ox, double oz) {
            return (float) Math.hypot(ox - x, oz - z);
        }
    }

    /** @param landsIn seconds until it is down, or -1 when it already stands there */
    record Crate(double x, double z, float landsIn) {}

    private final Motion.Glide view = new Motion.Glide(1400f);
    private final Motion.Glide next = new Motion.Glide(900f);
    private final Motion.Glide nextShown = new Motion.Glide(500f, 0f);
    private final Motion.Glide red = new Motion.Glide(700f, 0f);
    private float perBlock;

    void render(GuiGraphics g, int x, int y, SurvivalGamesClock clock, boolean square, Spot me, boolean meOut, int teamRgb,
                List<Spot> mates, List<Crate> crates, int rgb, float alpha) {
        perBlock = (MIDDLE - 5) / view.to(clock.stageRadius());
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        int line = Ink.a(alpha, Ink.dark(rgb, 0.75f));
        Kit.cut(g, 1, 2, SIZE, SIZE, 5, Kit.DIAGONAL, Ink.a(alpha * 0.26f, 0x050914), Ink.a(alpha * 0.26f, 0x050914));
        Kit.cut(g, 0, 0, SIZE, SIZE, 5, Kit.DIAGONAL, line, line);
        Draw.clip(g, IN, IN, FIELD, FIELD);
        ground(g, GRASS, alpha);
        float radius = clock.radius() * perBlock;
        storm(g, radius, square, alpha);
        float target = clock.nextRadius();
        float ringAlpha = alpha * nextShown.to(target > 0f ? 1f : 0f);
        float ring = next.to(target > 0f ? target : clock.radius()) * perBlock;
        if (ringAlpha > 0.02f) {
            if (me != null && !meOut && me.fromCentre(square) > target) wayIn(g, me, ring, square, ringAlpha);
            outline(g, ring, square, true, Ink.a(ringAlpha, Ink.GOLD_LIGHT));
        }
        float hot = red.to(clock.shrinking() ? 1f : 0f);
        outline(g, radius, square, false, Ink.a(alpha, Ink.mix(LINE, CLOSING, hot)));
        for (Spot mate : mates) mate(g, mate, teamRgb, alpha);
        if (me != null) you(g, me, meOut, alpha);
        for (Crate crate : crates) crate(g, crate, me, alpha);
        Draw.unclip(g);
        corners(g, line);
        g.fill(IN, IN, SIZE - 6, IN + 1, Ink.a(alpha * 0.85f, Ink.light(Ink.dark(rgb, 0.46f), 0.34f)));
        Kit.corner(g, SIZE - 8, SIZE - 8, Kit.BR, alpha);
        g.pose().popMatrix();
    }

    // ---- ground ----

    /** Two checker sizes: while the map moves in, the fine one fades up inside the coarse one. */
    private void ground(GuiGraphics g, int rgb, float alpha) {
        Draw.begin();
        Draw.rect(g, IN, IN, FIELD, FIELD, Ink.a(alpha, Ink.dark(rgb, 0.10f)));
        float cell = 1f;
        while (cell * perBlock < 5f) cell *= 4f;
        float px = cell * perBlock;
        checker(g, px * 4f, Ink.a(alpha * 0.16f, Ink.light(rgb, 0.45f)));
        checker(g, px, Ink.a(alpha * 0.16f * Ink.clamp01((px - 5f) / 5f), Ink.light(rgb, 0.45f)));
        Draw.end(g);
    }

    private static void checker(GuiGraphics g, float px, int argb) {
        int n = (int) Math.ceil(MIDDLE / px);
        for (int row = -n; row < n; row++) {
            for (int col = -n; col < n; col++) {
                if (((row + col) & 1) == 0) Draw.rect(g, MIDDLE + col * px, MIDDLE + row * px, px, px, argb);
            }
        }
    }

    // ---- border, in whole pixel rows ----

    /** Half the width of the ring at a pixel row counted from the middle, or -1 outside it. */
    private static int half(float radius, int row, boolean square) {
        float dy = Math.abs(row + 0.5f);
        if (dy > radius) return -1;
        return Math.round(square ? radius : (float) Math.sqrt(radius * radius - dy * dy));
    }

    private static void storm(GuiGraphics g, float radius, boolean square, float alpha) {
        Draw.begin();
        int argb = Ink.a(alpha * 0.9f, STORM);
        for (int row = IN - MIDDLE; row < MIDDLE - IN; row++) {
            int w = Math.max(0, half(radius, row, square)), y = MIDDLE + row;
            if (w >= MIDDLE) continue;
            Draw.fill(g, IN, y, MIDDLE - w, y + 1, argb);
            Draw.fill(g, MIDDLE + w, y, SIZE - IN, y + 1, argb);
        }
        Draw.end(g);
    }

    private static void outline(GuiGraphics g, float radius, boolean square, boolean dashed, int argb) {
        Draw.begin();
        for (int row = IN - MIDDLE; row < MIDDLE - IN; row++) {
            int w = half(radius, row, square);
            if (w < 0) continue;
            int beyond = Math.max(0, half(radius, row < 0 ? row - 1 : row + 1, square));
            int from = Math.min(beyond, w - 1), y = MIDDLE + row;
            if (dashed) {
                for (int i = Math.max(0, from); i < w; i++) {
                    if (gap(radius, i, row)) continue;
                    Draw.fill(g, MIDDLE - i - 1, y, MIDDLE - i, y + 1, argb);
                    Draw.fill(g, MIDDLE + i, y, MIDDLE + i + 1, y + 1, argb);
                }
            } else {
                Draw.fill(g, MIDDLE - w, y, MIDDLE - Math.max(0, from), y + 1, argb);
                Draw.fill(g, MIDDLE + Math.max(0, from), y, MIDDLE + w, y + 1, argb);
            }
        }
        Draw.end(g);
    }

    /** Dashes of about four pixels, mirrored in both axes. */
    private static boolean gap(float radius, int i, int row) {
        double along = Math.atan2(Math.abs(row + 0.5), i + 0.5) / (Math.PI / 2);
        int parts = Math.max(1, Math.round(radius * 1.57f / 7f));
        double in = along * parts % 1.0;
        return in < 0.16 || in > 0.84;
    }

    // ---- what is on it ----

    private float px(double x) {
        return clampToField(MIDDLE + (float) (x - CENTRE) * perBlock);
    }

    private static float clampToField(float v) {
        return Math.max(IN + 4f, Math.min(SIZE - IN - 4f, v));
    }

    /** The shortest way into the next ring. */
    private void wayIn(GuiGraphics g, Spot me, float ring, boolean square, float alpha) {
        float x = px(me.x()), y = px(me.z()), dx = x - MIDDLE, dy = y - MIDDLE;
        float tx, ty;
        if (square) {
            tx = MIDDLE + Math.max(-ring, Math.min(ring, dx));
            ty = MIDDLE + Math.max(-ring, Math.min(ring, dy));
        } else {
            float len = Math.max(0.01f, (float) Math.hypot(dx, dy));
            tx = MIDDLE + dx / len * ring;
            ty = MIDDLE + dy / len * ring;
        }
        Draw.line(g, x, y, tx, ty, 1f, Ink.a(alpha, Ink.WHITE));
    }

    private void mate(GuiGraphics g, Spot spot, int rgb, float alpha) {
        g.pose().pushMatrix();
        g.pose().translate(px(spot.x()) - 3.5f, px(spot.z()) - 3.5f);
        Kit.rhombus(g, 0, 0, 7, Ink.a(alpha, Ink.CREAM));
        Kit.rhombus(g, 1, 1, 5, Ink.a(alpha, rgb));
        g.pose().popMatrix();
    }

    private void you(GuiGraphics g, Spot spot, boolean out, float alpha) {
        g.pose().pushMatrix();
        g.pose().translate(px(spot.x()), px(spot.z()));
        g.pose().rotate((float) Math.toRadians(spot.yaw() + 180f));
        arrow(g, 6.5f, Ink.a(alpha, Ink.GOLD_OUTLINE));
        arrow(g, 4.6f, Ink.a(alpha, out ? 0xB9A9C4 : Ink.GOLD));
        g.pose().popMatrix();
    }

    private static void arrow(GuiGraphics g, float r, int argb) {
        Draw.quad(g, argb, 0f, -r, -r * 0.8f, r * 0.8f, 0f, r * 0.42f, 0f, r * 0.42f);
        Draw.quad(g, argb, 0f, -r, 0f, r * 0.42f, r * 0.8f, r * 0.8f, r * 0.8f, r * 0.8f);
    }

    private void crate(GuiGraphics g, Crate crate, Spot me, float alpha) {
        boolean falling = crate.landsIn() >= 0f;
        float x = Math.round(px(crate.x())), y = Math.round(px(crate.z()));
        // Room for the label under it and for the drop above it.
        y = Math.max(14f, Math.min(SIZE - 13f, y));
        float up = falling ? crate.landsIn() / SurvivalGamesClock.FALL_SECONDS * 14f : 0f;
        if (falling) {
            Draw.rect(g, x - 0.5f, y - up, 1f, up + 1f, Ink.a(alpha * 0.8f, LINE));
            Draw.rect(g, x - 3f, y + 1f, 6f, 1f, Ink.a(alpha * 0.8f, LINE));
        }
        Icon.sized(g, "crate", x - 5f, Math.max(1f, y - 8f - up), 10f, alpha);
        String label = falling ? Type.clock((long) (crate.landsIn() * 1000f))
                : me == null ? "" : Math.round(me.distance(crate.x(), crate.z())) + "m";
        if (label.isEmpty()) return;
        var text = Type.title(label);
        float half = Type.width(text) / 2f;
        float tx = Math.max(IN + 3f + half, Math.min(SIZE - IN - 3f - half, x));
        Type.big(g, text, tx, y + 3f, 1, Ink.a(alpha, LINE), STORM, Type.CENTER);
    }

    /** The field is clipped to a square; its cut corners are painted over again. */
    private static void corners(GuiGraphics g, int line) {
        Draw.begin();
        for (int i = 0; i < 4; i++) {
            Draw.fill(g, SIZE - 1 - (4 - i), IN + i, SIZE - IN, IN + i + 1, line);
            Draw.fill(g, IN, SIZE - IN - 1 - i, 1 + (4 - i), SIZE - IN - i, line);
        }
        Draw.end(g);
    }
}
