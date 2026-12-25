package com.github.NGoedix.videoplayer.replay.ui;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Actor;
import com.github.NGoedix.videoplayer.replay.play.Camera;
import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The camera path from above, on a map of the arena: its spots, the line between them, the players and the camera. */
final class PathPanel {

    static final int WIDTH = 164;
    private static final int MAP = 74, LEAST_MAP = 40, CHIP = 37, PER_ROW = 4, MOST_ROWS = 3;

    private final ReplayPlayer player;
    private final Story story;
    private final Spots spots;
    private final Motion.Glide open = new Motion.Glide(300f, 0f);
    private double mapX, mapZ, scale;
    private int centreX, centreY, mapHeight = MAP;
    boolean wanted;

    PathPanel(ReplayPlayer player, Story story, Spots spots) {
        this.player = player;
        this.story = story;
        this.spots = spots;
    }

    private int rows() {
        return Math.min(MOST_ROWS, (player.camera().path().size() + PER_ROW - 1) / PER_ROW);
    }

    int height() {
        return 14 + mapHeight + 6 + Math.max(1, rows()) * 15 + 24;
    }

    /**
     * @param right,bottom the corner it stands in
     * @param top          what it must stay below; the map gives way in a low window
     */
    void draw(GuiGraphics g, int right, int top, int bottom, float alpha) {
        float p = open.to(wanted ? 1f : 0f), a = alpha * Math.min(1f, p * 1.4f);
        if (a <= 0.02f) return;
        mapHeight = Math.clamp(bottom - top - (height() - mapHeight), LEAST_MAP, MAP);
        int h = height(), x = right - WIDTH, y = bottom - h;
        g.pose().pushMatrix();
        g.pose().translate(Motion.reduced() ? 0f : (1f - p) * 20f, 0f);
        Kit.panel(g, x, y, WIDTH, h, Ink.ROYAL, a);
        Kit.titlePlate(g, "Camera path", x + 8, y - 6, a, -1f);
        if (p > 0.9f) spots.add("path", x, y - 6, WIDTH, h + 6, null, null);
        spots.icon(g, "path_close", x + WIDTH - 22, y - 5, 18, "close", false, a, null, () -> wanted = false);
        map(g, x + 7, y + 14, WIDTH - 14, mapHeight, a);
        chips(g, x + 7, y + 14 + mapHeight + 5, a);
        buttons(g, x + 6, y + h - 21, a);
        g.pose().popMatrix();
    }

    private void frame(int x, int y, int w, int h) {
        double x0 = story.minX, x1 = story.maxX, z0 = story.minZ, z1 = story.maxZ;
        for (Camera.Keyframe k : player.camera().path()) {
            x0 = Math.min(x0, k.x());
            x1 = Math.max(x1, k.x());
            z0 = Math.min(z0, k.z());
            z1 = Math.max(z1, k.z());
        }
        mapX = (x0 + x1) / 2;
        mapZ = (z0 + z1) / 2;
        scale = Math.min((w - 14) / Math.max(8, x1 - x0), (h - 14) / Math.max(8, z1 - z0));
        centreX = x + w / 2;
        centreY = y + h / 2;
    }

    private float sx(double worldX) {
        return (float) (centreX + (worldX - mapX) * scale);
    }

    private float sy(double worldZ) {
        return (float) (centreY + (worldZ - mapZ) * scale);
    }

    private void map(GuiGraphics g, int x, int y, int w, int h, float a) {
        frame(x, y, w, h);
        Kit.well(g, x, y, w, h, Ink.ROYAL, a);
        Draw.clip(g, x + 1, y + 1, w - 2, h - 2);
        for (Story.Side side : story.sides) {
            for (Actor actor : side.players()) {
                Vec3 at = player.position(actor.index());
                if (at == null || !story.in(actor.index(), player.tick())) continue;
                Draw.rect(g, Math.round(sx(at.x)) - 1, Math.round(sy(at.z)) - 1, 3, 3, Ink.a(a, side.rgb()));
            }
        }
        List<Camera.Keyframe> path = player.camera().path();
        curve(g, path, a);
        camera(g, a);
        for (int i = 0; i < path.size(); i++) {
            int kx = Math.round(sx(path.get(i).x())), ky = Math.round(sy(path.get(i).z()));
            boolean lit = spots.over("spot" + i);
            look(g, kx, ky, path.get(i).yaw(), lit ? 16 : 10, Ink.a(a * 0.8f, Ink.GOLD_LIGHT));
            Kit.diamond(g, kx - 5, ky - 5, lit ? 13 : 11, a);
        }
        Draw.unclip(g);
        if (path.isEmpty()) {
            Type.paragraph(g, Type.body("Fly somewhere, add a spot, move on in time and add another."), x + 8, y + 8, w - 16,
                    Ink.a(a, Ink.quietOn(Ink.ROYAL)), Ink.shadowOn(Ink.ROYAL), 2);
        }
    }

    /** The same kind of curve the camera flies, close enough to read the path. */
    private void curve(GuiGraphics g, List<Camera.Keyframe> path, float a) {
        for (int i = 0; i + 1 < path.size(); i++) {
            Camera.Keyframe p0 = path.get(Math.max(0, i - 1)), p1 = path.get(i), p2 = path.get(i + 1), p3 = path.get(Math.min(path.size() - 1, i + 2));
            float lastX = sx(p1.x()), lastY = sy(p1.z());
            for (int s = 1; s <= 10; s++) {
                double t = s / 10.0;
                float nx = sx(spline(p0.x(), p1.x(), p2.x(), p3.x(), t)), ny = sy(spline(p0.z(), p1.z(), p2.z(), p3.z(), t));
                Draw.line(g, lastX, lastY, nx, ny, 1.4f, Ink.a(a, Ink.GOLD));
                lastX = nx;
                lastY = ny;
            }
        }
    }

    private static double spline(double a, double b, double c, double d, double t) {
        return 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t * t * t);
    }

    private void camera(GuiGraphics g, float a) {
        Vec3 at = player.camera().position();
        float cx = sx(at.x), cy = sy(at.z);
        double left = Math.toRadians(player.camera().yaw() - 28), right = Math.toRadians(player.camera().yaw() + 28);
        Draw.poly(g, Ink.a(a * 0.30f, Ink.WHITE), cx, cy, cx - (float) Math.sin(left) * 20, cy + (float) Math.cos(left) * 20,
                cx - (float) Math.sin(right) * 20, cy + (float) Math.cos(right) * 20);
        Kit.rhombus(g, Math.round(cx) - 2, Math.round(cy) - 2, 5, Ink.a(a, Ink.WHITE));
    }

    private static void look(GuiGraphics g, float x, float y, float yaw, float length, int argb) {
        double r = Math.toRadians(yaw);
        Draw.line(g, x, y, x - (float) Math.sin(r) * length, y + (float) Math.cos(r) * length, 1f, argb);
    }

    private void chips(GuiGraphics g, int x, int y, float a) {
        List<Camera.Keyframe> path = player.camera().path();
        if (path.isEmpty()) {
            Type.on(g, Type.body("No spots yet"), x + 1, y + 3, Ink.a(a, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.LEFT);
            return;
        }
        int most = MOST_ROWS * PER_ROW;
        for (int i = 0; i < Math.min(most, path.size()); i++) {
            int index = i, cx = x + i % PER_ROW * CHIP, cy = y + i / PER_ROW * 15;
            String id = "spot" + i;
            if (i == most - 1 && path.size() > most) {
                Type.on(g, Type.body("+" + (path.size() - most + 1)), cx + 6, cy + 3, Ink.a(a, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.LEFT);
                return;
            }
            Kit.strip(g, cx, cy, CHIP - 2, 13, Ink.mix(Ink.DEEP, Ink.BRIGHT, spots.hover(id) * 0.6f), a, 4);
            Type.on(g, Type.title(Words.time(path.get(i).tick() / 20)), cx + 4, cy + 3, Ink.a(a, Ink.CREAM), Ink.DEEP, Type.LEFT);
            spots.add(id, cx, cy, CHIP - 13, 13, "Go to this spot", () -> goTo(index));
            Icon.tinted(g, "trash", cx + CHIP - 13, cy + 2, Ink.a(a * (spots.over(id + "x") ? 1f : 0.7f), Ink.WHITE));
            spots.add(id + "x", cx + CHIP - 13, cy, 12, 13, "Remove it", () -> player.camera().removeKeyframe(index));
        }
    }

    private void goTo(int index) {
        List<Camera.Keyframe> path = player.camera().path();
        if (index >= path.size()) return;
        player.pause();
        player.seek(path.get(index).tick());
        player.camera().previewPath();
    }

    private void buttons(GuiGraphics g, int x, int y, float a) {
        Camera camera = player.camera();
        boolean some = camera.path().size() > 1;
        spots.word(g, "path_add", x, y, 54, "Add spot", a, "Keeps this view for this moment", camera::addKeyframe);
        spots.word(g, "path_play", x + 52, y, 54, "Play path", some ? a : a * 0.5f, some ? "From the first spot to the last" : "Needs two spots",
                some ? camera::playPath : null);
        spots.word(g, "path_clear", x + 104, y, 48, "Clear", camera.path().isEmpty() ? a * 0.5f : a, null, camera.path().isEmpty() ? null : camera::clearPath);
    }
}
