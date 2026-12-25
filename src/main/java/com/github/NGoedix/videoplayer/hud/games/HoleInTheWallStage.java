package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Teams;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The picture in the Hole in the Wall panel: the platform seen from the front with every team's head on it, and the
 * walls coming over it at the pace of the real ones. A wall has one hole per team still standing, so it closes up as
 * teams fall. The lamps on the platform's front show how many of a team are left.
 *
 * <p>Depth {@code z} runs from 0 (far edge) to 1 (near edge); widths are measured at the near edge.
 */
final class HoleInTheWallStage {

    private static final float HORIZON = -6f, NEAR_Y = 56f, FAR = 0.52f;
    private static final float HALF = 77f;
    private static final float HEADS_Z = 0.54f;
    private static final float HEAD = 12f;
    private static final float WALL_H = 27f, HOLE_H = 18.5f, PILLAR = 2.6f;
    private static final int FACE_H = 8;
    /** The two purples of the game's checker, and the green of its icon. */
    private static final int TILE = 0x803AB1, TILE_DARK = 0x6924A3;
    private static final int GREEN = HoleInTheWallHud.GREEN;
    private static final int LAMP_OFF = 0x2A1048;

    private static final long FALL_MS = 620, RISE_MS = 520, LEAVE_MS = 480, DROP_MS = 520;
    private static final int MAX_WALLS = 4;

    /** One wall on its way over. */
    private static final class Wall {
        final long start;
        final float crossing;
        long leftAt = -1;
        float leftFrom;

        Wall(long start, float crossing) {
            this.start = start;
            this.crossing = crossing;
        }

        /** 0 at the far edge, 1 at the near one; waits just short of it until the real wall has gone. */
        float depth(long now) {
            if (leftAt >= 0) return Motion.lerp(leftFrom, 1.16f, Ink.clamp01((now - leftAt) / (float) LEAVE_MS));
            float p = (now - start) / crossing;
            return p < 0.8f ? p : 0.8f + 0.14f * (1f - (float) Math.exp(-(p - 0.8f) / 0.14f));
        }

        boolean gone(long now) {
            return leftAt >= 0 && now - leftAt >= LEAVE_MS;
        }
    }

    /** One team's place on the platform. */
    private static final class Slot {
        CrownState.Team team;
        int members, left;
        long changedAt;
        boolean standing;
    }

    private final List<Wall> walls = new ArrayList<>();
    private final List<Slot> slots = new ArrayList<>();
    private Object seenPlayers;
    private long waitingSince;
    private int entered = -1, cleared;
    private int shrinks = 2, shrunk;
    private long shrunkAt;
    private boolean flashing;
    private String mine = "";

    // ---- what the server says ----

    /** Empties the arena for a new round. */
    void reset(long now) {
        walls.clear();
        entered = -1;
        cleared = 0;
        shrunk = 0;
        waitingSince = now;
    }

    void walls(int in, int out, float crossingMs, long now) {
        if (entered >= 0) {
            for (int i = Math.max(entered, in - MAX_WALLS); i < in; i++) {
                walls.add(new Wall(now, crossingMs));
                waitingSince = now + Math.round(crossingMs * 0.4f);
            }
            for (int i = Math.max(cleared, out - MAX_WALLS); i < out; i++) leave(now);
        }
        entered = in;
        cleared = out;
        walls.removeIf(w -> w.gone(now));
        while (walls.size() > MAX_WALLS) walls.removeFirst();
    }

    private void leave(long now) {
        for (Wall w : walls) {
            if (w.leftAt >= 0) continue;
            w.leftFrom = w.depth(now);
            w.leftAt = now;
            return;
        }
    }

    /** The round is over: whatever is still inside goes. */
    void clearWalls(long now) {
        for (int i = 0; i < walls.size(); i++) leave(now);
    }

    void floor(int total, int done, boolean flash, long now) {
        shrinks = Math.max(0, total);
        if (done != shrunk) {
            shrunk = Math.min(done, shrinks);
            shrunkAt = now;
        }
        flashing = flash;
    }

    void teams(long now, String mine) {
        this.mine = mine;
        Object players = CrownState.players();
        if (players == seenPlayers) return;
        seenPlayers = players;
        List<CrownState.Team> teams = new ArrayList<>(CrownState.teams());
        teams.sort(Comparator.comparingInt(CrownState.Team::number));
        boolean fresh = slots.size() != teams.size();
        while (slots.size() > teams.size()) slots.removeLast();
        while (slots.size() < teams.size()) slots.add(new Slot());
        for (int i = 0; i < teams.size(); i++) {
            Slot s = slots.get(i);
            s.team = teams.get(i);
            List<CrownState.Player> members = s.team.players();
            s.members = members.size();
            s.left = 0;
            for (CrownState.Player p : members) if (p.status() == CrownState.Status.ALIVE) s.left++;
            boolean standing = s.left > 0;
            if (fresh) {
                s.changedAt = 0;
            } else if (standing != s.standing) {
                s.changedAt = now + (standing ? i * 35L : 0);
            }
            s.standing = standing;
        }
    }

    // ---- drawing ----

    void draw(GuiGraphics g, float centre, float alpha, long now) {
        g.pose().pushMatrix();
        g.pose().translate(centre, 0f);
        floor(g, alpha, now);
        waitingWall(g, alpha, now);
        for (int i = walls.size() - 1; i >= 0; i--) if (walls.get(i).depth(now) < HEADS_Z) wall(g, walls.get(i), alpha, now);
        for (int i = 0; i < slots.size(); i++) head(g, i, alpha, now);
        front(g, alpha, now);
        for (int i = walls.size() - 1; i >= 0; i--) if (walls.get(i).depth(now) >= HEADS_Z) wall(g, walls.get(i), alpha, now);
        lamps(g, alpha, now);
        g.pose().popMatrix();
    }

    private static float scale(float z) {
        return 1f / (1f + (1f - z) * FAR);
    }

    private static float ground(float z) {
        return HORIZON + (NEAR_Y - HORIZON) * scale(z);
    }

    private int columns() {
        return Math.max(1, slots.isEmpty() ? 10 : slots.size());
    }

    private float slotWidth() {
        return Math.min(26f, 2f * HALF / columns());
    }

    /** Left edge of a team's place, at near-edge scale. */
    private float slotLeft(int i) {
        return (i - columns() / 2f) * slotWidth();
    }

    private int rows() {
        return 2 * shrinks + 2;
    }

    private void floor(GuiGraphics g, float alpha, long now) {
        int rows = rows();
        float fall = shrunk == 0 ? 1f : Motion.progress(now, shrunkAt, 0, FALL_MS);
        boolean lit = flashing && (Motion.reduced() || now / 300 % 2 == 0);
        for (int r = 0; r < rows; r++) {
            int ring = Math.min(r, rows - 1 - r);
            if (ring < shrunk - 1 || (ring == shrunk - 1 && fall >= 1f)) continue;
            float drop = ring == shrunk - 1 ? Motion.in(fall) * 20f : 0f;
            float a = ring == shrunk - 1 ? alpha * (1f - fall) : alpha;
            boolean warn = lit && ring == shrunk;
            tiles(g, r, r / (float) rows, (r + 1f) / rows, drop, warn, a);
        }
    }

    private void tiles(GuiGraphics g, int row, float z0, float z1, float drop, boolean warn, float alpha) {
        Draw.begin();
        float y0 = ground(z0) + drop, y1 = ground(z1) + drop, s0 = scale(z0), s1 = scale(z1);
        float half = columns() * slotWidth() / 2f;
        int dark = warn ? Ink.mix(TILE_DARK, Ink.WARN, 0.55f) : TILE_DARK;
        int light = warn ? Ink.mix(TILE, Ink.WARN, 0.75f) : TILE;
        Draw.quad(g, Ink.a(alpha, dark), -half * s0, y0, half * s0, y0, half * s1, y1, -half * s1, y1);
        for (int c = row % 2; c < columns(); c += 2) {
            float l = slotLeft(c), r = l + slotWidth();
            Draw.quad(g, Ink.a(alpha, light), l * s0, y0, r * s0, y0, r * s1, y1, l * s1, y1);
        }
        Draw.end(g);
    }

    /** Where the platform ends towards you; it steps back when the floor shrinks. */
    private float frontZ(long now) {
        float fall = shrunk == 0 ? 0f : Motion.out(Motion.progress(now, shrunkAt, 0, FALL_MS));
        float gone = shrunk == 0 ? 0f : shrunk - 1 + fall;
        return 1f - gone / rows();
    }

    private void front(GuiGraphics g, float alpha, long now) {
        float z = frontZ(now), y = ground(z), s = scale(z);
        float half = columns() * slotWidth() / 2f * s;
        Draw.begin();
        Draw.rect(g, -half, y, half * 2f, FACE_H, Ink.a(alpha, 0x4E1A7E), Ink.a(alpha, 0x3A1362));
        Draw.rect(g, -half, y, half * 2f, 1f, Ink.a(alpha, 0xB985E0));
        Draw.end(g);
    }

    private void lamps(GuiGraphics g, float alpha, long now) {
        float z = frontZ(now), s = scale(z);
        float y = Math.round(ground(z)) + 3f;
        Draw.begin();
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            int n = Math.min(5, slot.members);
            float x = Math.round((slotLeft(i) + slotWidth() / 2f) * s - (n * 3 - 1) / 2f);
            for (int m = 0; m < n; m++) {
                boolean on = m < slot.left;
                int rgb = on ? Ink.light(slot.team.rgb(), 0.18f) : LAMP_OFF;
                Draw.rect(g, x + m * 3, y, 2f, 3f, Ink.a(alpha, rgb));
            }
        }
        Draw.end(g);
    }

    private void head(GuiGraphics g, int i, float alpha, long now) {
        Slot slot = slots.get(i);
        float p = slot.changedAt == 0 ? 1f : Motion.progress(now, slot.changedAt, 0, slot.standing ? DROP_MS : FALL_MS);
        if (!slot.standing && p >= 1f) return;
        float s = scale(HEADS_Z);
        float x = (slotLeft(i) + slotWidth() / 2f) * s - HEAD / 2f;
        float y = ground(HEADS_Z) - HEAD + 1f;
        float a = alpha;
        if (slot.standing) {
            y -= Motion.slide(p, 9f);
            a *= p;
        } else {
            y += Motion.reduced() ? 0f : Motion.in(p) * 24f;
            a *= 1f - Motion.in(p);
        }
        // Falling heads vanish behind the platform's edge instead of showing up below it.
        if (!slot.standing) Draw.clip(g, Math.round(x) - 2, 0, Math.round(HEAD) + 4, Math.round(ground(frontZ(now))));
        Draw.quad(g, Ink.a(a * 0.35f, 0x14052A), x + 1f, y + HEAD - 2f, x + HEAD - 1f, y + HEAD - 2f, x + HEAD + 1f, y + HEAD + 1f, x - 1f, y + HEAD + 1f);
        Teams.emblem(g, slot.team, x, y, HEAD, !slot.standing, a);
        if (!slot.standing) Draw.unclip(g);
        else if (slot.team.id().equals(mine)) pointer(g, Math.round(x + HEAD / 2f), Math.round(y) - 5, a);
    }

    /** Your own team is the one the gold arrow points at. */
    private static void pointer(GuiGraphics g, int x, int y, float alpha) {
        int line = Ink.a(alpha, Ink.GOLD_OUTLINE), gold = Ink.a(alpha, Ink.GOLD);
        Draw.begin();
        for (int r = 0; r < 4; r++) Draw.fill(g, x - 4 + r, y + r, x + 4 - r, y + r + 1, line);
        for (int r = 0; r < 2; r++) Draw.fill(g, x - 2 + r, y + r + 1, x + 2 - r, y + r + 2, gold);
        Draw.end(g);
    }

    // ---- walls ----

    /** The next wall stands at the far edge; it grows out of the floor when the one before is well on its way. */
    private void waitingWall(GuiGraphics g, float alpha, long now) {
        float up = Motion.out(Motion.progress(now, waitingSince, 0, RISE_MS));
        if (up > 0.02f) wall(g, 0f, up, alpha);
    }

    private void wall(GuiGraphics g, Wall w, float alpha, long now) {
        if (Motion.reduced()) return;
        float z = w.depth(now);
        wall(g, z, 1f, alpha * (1f - Ink.clamp01((z - 0.96f) / 0.08f)));
    }

    private void wall(GuiGraphics g, float z, float up, float alpha) {
        Draw.begin();
        float s = scale(z), y = ground(z);
        float dim = 0.30f * Ink.clamp01(1f - z * 2f);
        int face = Ink.dark(GREEN, dim), low = Ink.dark(GREEN, dim + 0.22f);
        int top = Ink.dark(0x8CEB93, dim), inner = Ink.dark(0x0B5A20, dim);
        float half = (columns() * slotWidth() / 2f + 2f) * s;
        float roof = y - WALL_H * s * up, lintel = roof + (WALL_H - HOLE_H) * s * up;
        int f = Ink.a(alpha, face), l = Ink.a(alpha, low);

        Draw.quad(g, Ink.a(alpha * 0.30f, 0x14052A), -half, y, half, y, half + 2f, y + 3f * s, -half - 2f, y + 3f * s);
        Draw.quad(g, Ink.a(alpha, top), -half + 1.5f * s, roof - 2.5f * s, half - 1.5f * s, roof - 2.5f * s, half, roof, -half, roof);
        Draw.rect(g, -half, roof, half * 2f, lintel - roof, f);
        Draw.rect(g, -half, roof, 2f * s, y - roof, f, l);
        Draw.rect(g, half - 2f * s, roof, 2f * s, y - roof, f, l);
        for (int i = 0; i < columns(); i++) {
            float x0 = slotLeft(i) * s, x1 = (slotLeft(i) + slotWidth()) * s, pillar = PILLAR / 2f * s;
            boolean open = i >= slots.size() || slots.get(i).standing;
            if (!open) {
                Draw.rect(g, x0, lintel, x1 - x0, y - lintel, f, l);
                continue;
            }
            Draw.rect(g, x0, lintel, pillar, y - lintel, f, l);
            Draw.rect(g, x1 - pillar, lintel, pillar, y - lintel, f, l);
            Draw.rect(g, x0 + pillar, lintel, x1 - x0 - 2f * pillar, 1.4f * s, Ink.a(alpha, inner));
        }
        speckle(g, half, roof, lintel, s, Ink.a(alpha, Ink.dark(0x4AD957, dim)));
        Draw.end(g);
    }

    /** The lighter blocks of the game's icon, scattered along the top. */
    private static void speckle(GuiGraphics g, float half, float roof, float lintel, float s, int argb) {
        float h = (lintel - roof) / 2f;
        if (h < 0.5f) return;
        Draw.begin();
        for (int i = 0; i < 7; i++) {
            float at = -half + half * 2f * (0.04f + i * 0.135f + (i * 37 % 11) * 0.004f);
            Draw.rect(g, at, roof + (i % 2) * h, (6 + i * 5 % 7) * s, h, argb);
        }
        Draw.end(g);
    }
}
