package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Everybody who is still alive, by team. While the field is full every team has its own column, and the fallen leave
 * an empty seat; the last ten step forward, close enough to be recognised. The crown sits on the top hunter.
 */
final class SurvivalGamesCrowd {

    /** Ten columns of faces, one pixel apart. */
    static final int WIDTH = 89;
    /** Four faces on top of each other and the team colour they stand on. */
    static final int HEIGHT = 38;
    private static final int SEAT = 9, SEATS = 4;
    private static final int CLOSE_UP = 10, FINAL = 3;

    private static final class Face {
        CrownState.Player player;
        boolean in;
        float x, y, size;
        final Motion.Glide gx = new Motion.Glide(620f), gy = new Motion.Glide(520f), gs = new Motion.Glide(620f);
        final Motion.Glide shown = new Motion.Glide(420f, 0f);
    }

    private static final class Ground {
        String team;
        boolean in, deserted;
        float x, y, w;
        final Motion.Glide gx = new Motion.Glide(620f), gy = new Motion.Glide(620f), gw = new Motion.Glide(620f);
        final Motion.Glide shown = new Motion.Glide(420f, 0f);
    }

    /** A team with everybody who plays in it, and those of them still standing. */
    private static final class Column {
        final String team;
        final List<CrownState.Player> standing = new ArrayList<>(SEATS);
        int size;

        Column(String team) {
            this.team = team;
        }
    }

    private final Map<UUID, Face> faces = new HashMap<>();
    private final Map<String, Ground> grounds = new HashMap<>();
    /** Top left corners of the empty seats. */
    private final List<int[]> empty = new ArrayList<>();
    private final Motion.Glide emptyShown = new Motion.Glide(420f, 0f);
    private Map<UUID, CrownState.Player> seen = Map.of();
    private UUID hunter;
    private int alive;

    int alive() {
        return alive;
    }

    /** Lines everybody up again when the player list has changed; {@code hunter} has the most kills, or is null. */
    void update(UUID hunter) {
        Map<UUID, CrownState.Player> players = CrownState.players();
        if (players == seen) return;
        seen = players;
        this.hunter = hunter;
        Map<Integer, Column> teams = new TreeMap<>();
        alive = 0;
        for (CrownState.Player p : players.values()) {
            int number = Teams.look(p.team()).number();
            if (number < 1 || number > 10) continue;
            Column column = teams.computeIfAbsent(number, k -> new Column(p.team()));
            column.size++;
            if (p.status() != CrownState.Status.ALIVE) continue;
            column.standing.add(p);
            alive++;
        }
        for (Face f : faces.values()) f.in = false;
        for (Ground ground : grounds.values()) ground.in = false;
        if (alive <= CLOSE_UP) closeUp(teams.values());
        else columns(teams.values());
        faces.values().removeIf(f -> !f.in && f.shown.get() < 0.02f);
        grounds.values().removeIf(ground -> !ground.in && ground.shown.get() < 0.02f);
    }

    /** Large faces, five to a row, each on the team's colour; the last three larger still. */
    private void closeUp(Collection<Column> teams) {
        boolean last = alive <= FINAL;
        int size = last ? 24 : 16, top = last ? 8 : alive <= 5 ? 12 : 0, i = 0;
        for (Column column : teams) {
            for (CrownState.Player p : column.standing) {
                int x = i % 5 * (size + 2), y = top + i / 5 * 20;
                place(p, x, y, size);
                stand(p.id().toString(), column.team, x, y + size, size);
                i++;
            }
        }
    }

    /** One column per team, or two when few teams play. */
    private void columns(Collection<Column> teams) {
        int slot = Math.min(2 * SEAT + 4, (WIDTH + 1) / Math.max(1, teams.size()));
        int across = slot >= 2 * SEAT ? 2 : 1, floor = HEIGHT - 2, x = 0;
        empty.clear();
        for (Column column : teams) {
            // The hunter stands on top, where the crown has room.
            column.standing.sort((a, b) -> Boolean.compare(a.id().equals(hunter), b.id().equals(hunter)));
            int rows = (column.size + across - 1) / across;
            // A team larger than the season's four moves closer together instead of out of the picture.
            float step = rows <= SEATS ? SEAT : (floor - 8f) / (rows - 1);
            for (int i = 0; i < column.size; i++) {
                float sx = x + i % across * SEAT, sy = floor - 8 - i / across * step;
                if (i < column.standing.size()) place(column.standing.get(i), sx, sy, 8f);
                else empty.add(new int[]{(int) sx, Math.round(sy)});
            }
            stand(column.team, column.team, x, floor, Math.min(across, column.size) * SEAT - 1);
            grounds.get(column.team).deserted = column.standing.isEmpty();
            x += slot;
        }
    }

    private void place(CrownState.Player p, float x, float y, float size) {
        Face f = faces.computeIfAbsent(p.id(), k -> new Face());
        f.player = p;
        f.in = true;
        f.x = x;
        f.y = y;
        f.size = size;
    }

    private void stand(String key, String team, float x, float y, float w) {
        Ground ground = grounds.computeIfAbsent(key, k -> new Ground());
        ground.team = team;
        ground.in = true;
        ground.x = x;
        ground.y = y;
        ground.w = w;
    }

    void render(GuiGraphics g, int x, int y, String ownTeam, int surface, float alpha) {
        float seats = alpha * emptyShown.to(alive > CLOSE_UP ? 1f : 0f);
        int seat = Ink.a(seats, Ink.dark(surface, 0.34f));
        if (seats > 0.02f) {
            Draw.begin();
            for (int[] at : empty) Draw.fill(g, x + at[0], y + at[1], x + at[0] + 8, y + at[1] + 8, seat);
            Draw.end(g);
        }
        Draw.begin();
        for (Ground ground : grounds.values()) ground(g, ground, x, y, ownTeam, alpha);
        Draw.end(g);
        for (Face f : faces.values()) face(g, f, x, y, alpha);
        Face best = hunter == null ? null : faces.get(hunter);
        if (best != null) crown(g, best, x, y, alpha);
    }

    /** The team's colour under its faces, with a gold arrow pointing at your own. */
    private static void ground(GuiGraphics g, Ground ground, int x, int y, String ownTeam, float alpha) {
        float a = alpha * ground.shown.to(!ground.in ? 0f : ground.deserted ? 0.3f : 1f);
        float gx = x + ground.gx.to(ground.x), gy = y + ground.gy.to(ground.y), w = ground.gw.to(ground.w);
        if (a < 0.02f) return;
        int rgb = Teams.look(ground.team).rgb();
        Draw.rect(g, gx, gy, w, 2, Ink.a(a, Ink.light(rgb, 0.25f)), Ink.a(a, rgb));
        if (!ground.team.equals(ownTeam)) return;
        int gold = Ink.a(a, Ink.GOLD);
        for (int r = 0; r < 3; r++) Draw.rect(g, gx + w / 2f - 1 - r, gy + 3 + r, 2 + 2 * r, 1, gold);
    }

    private static void face(GuiGraphics g, Face f, int x, int y, float alpha) {
        float shown = f.shown.to(f.in ? 1f : 0f);
        float fx = f.gx.to(f.x), fy = f.gy.to(f.y), scale = f.gs.to(f.size) / 8f;
        if (shown < 0.02f) return;
        float drop = Motion.reduced() ? 0f : (1f - shown) * 5f;
        g.pose().pushMatrix();
        g.pose().translate(x + fx, y + fy + drop);
        g.pose().scale(scale, scale);
        Heads.draw(g, f.player.id(), f.player.name(), 0, 0, 8, alpha * shown);
        g.pose().popMatrix();
    }

    private static void crown(GuiGraphics g, Face f, int x, int y, float alpha) {
        float size = f.gs.get(), cell = 8f + size / 4f;
        Icon.sized(g, "crown", x + f.gx.get() + (size - cell) / 2f, y + f.gy.get() - cell * 0.6f, cell, alpha * f.shown.get());
    }
}
