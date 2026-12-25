package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;

import java.util.HashSet;
import java.util.Set;

/**
 * Meltdown's floor plan: 31 blocks of ice on the game's own orange floor. A melting room fills up with lava like a
 * thermometer, then its doors close in from the sides and only a burnt square is left. All three maps share the plan.
 */
final class MeltdownArena {

    static final int SIZE = 80;
    static final int ICE = 0x46C8F5, ICE_LIGHT = 0x9CF6FF, ICE_SHADE = 0x4F94F5, ICE_EDGE = 0x04204D;
    static final int LAVA = 0xFF5A0A;

    static final int CORE = 31;
    /** A room melts for 59 seconds; from the 49th its doors drop, in the 70th they are down, a second later it kills. */
    static final float MELT = 59f, DOORS = 49f, CLOSED = 70f, SHUT = 71f;

    private static final int GRID = 7, PITCH = 10, INSET = 5;
    /** The rooms are 60 blocks apart and the first one begins here, in both directions. */
    private static final double ORIGIN = 41, STEP = 60;

    /** Grid column and row of rooms 1-31 ({@code mdDefineRooms} in games/meltdown/rooms.sk). */
    private static final int[] COL = {3, 6, 6, 3, 0, 0, 5, 5, 1, 1, 4, 5, 5, 4, 2, 1, 1, 2, 3, 5, 3, 1, 4, 4, 2, 2, 3, 4, 3, 2, 3};
    private static final int[] ROW = {0, 2, 4, 6, 4, 2, 1, 5, 5, 1, 1, 2, 4, 5, 5, 4, 2, 1, 1, 3, 5, 3, 2, 4, 4, 2, 2, 3, 4, 3, 3};
    private static final int[][] ROOM_AT = new int[GRID][GRID];

    static {
        for (int i = 0; i < COL.length; i++) ROOM_AT[ROW[i]][COL[i]] = i + 1;
    }

    private static final int NETHERITE = 0x2C2531, BURNT = 0x32120E;

    private final float[] elapsed = new float[CORE + 1];
    private final Motion.Glide[] lava = new Motion.Glide[CORE + 1];
    private final Motion.Glide[] shut = new Motion.Glide[CORE + 1];
    private final Motion.Glide vaults = new Motion.Glide(500f, 0f);
    private GameData seen;
    private final float[] began = new float[CORE + 1];
    private Set<Integer> gone = Set.of();
    private int open;

    MeltdownArena() {
        for (int i = 1; i <= CORE; i++) {
            lava[i] = new Motion.Glide(700f, 0f);
            shut[i] = new Motion.Glide(900f, 0f);
        }
    }

    // ---- what is going on ----

    /** Brings the rooms up to date; {@code clock} is the round clock in seconds. */
    void read(GameData data, float clock, boolean live) {
        if (data != seen) {
            seen = data;
            take(data.all());
        }
        for (int room = 1; room <= CORE; room++) {
            if (gone.contains(room)) elapsed[room] = SHUT;
            else if (began[room] < 0f) elapsed[room] = 0f;
            // Between rounds the clock counts something else: leave the picture as it was.
            else if (live) elapsed[room] = Math.max(0.01f, Math.min(SHUT, began[room] - clock));
            else if (elapsed[room] == 0f) elapsed[room] = MELT;
        }
    }

    private void take(GameData.Bag g) {
        GameData.Bag melting = g.bag("r");
        for (int room = 1; room <= CORE; room++) began[room] = melting.f(Integer.toString(room), -1f);
        gone = numbers(g, "x");
        open = g.i("o", 0);
    }

    private static Set<Integer> numbers(GameData.Bag bag, String key) {
        Set<Integer> out = new HashSet<>();
        for (String s : bag.strings(key)) out.add((int) Double.parseDouble(s));
        return out;
    }

    /** Seconds this room has been melting, 0 while it is cold. */
    float elapsed(int room) {
        return room == 0 ? 0f : elapsed[room];
    }

    /** The room at these block coordinates, or 0 in a corridor and outside. */
    static int roomAt(double x, double z) {
        int col = (int) Math.floor((x - ORIGIN) / STEP), row = (int) Math.floor((z - ORIGIN) / STEP);
        return col < 0 || row < 0 || col >= GRID || row >= GRID ? 0 : ROOM_AT[row][col];
    }

    // ---- the picture ----

    void draw(GuiGraphics g, int x, int y, float alpha, int here) {
        floor(g, x, y, alpha);
        Draw.begin();
        for (int room = 1; room <= CORE; room++) room(g, room, x + INSET + COL[room - 1] * PITCH, y + INSET + ROW[room - 1] * PITCH, alpha);
        Draw.end(g);
        float opened = vaults.to(open);
        for (int room = 1; room <= CORE; room++) {
            int cx = x + INSET + COL[room - 1] * PITCH, cy = y + INSET + ROW[room - 1] * PITCH;
            boolean vault = room == CORE || room >= 23 && room <= 26;
            float gold = Ink.clamp01(room == CORE ? opened - 1f : opened) * (1f - shut[room].get());
            if (vault && room != here && gold > 0.02f) Icon.sized(g, "coin", cx + 0.5f, cy + 0.5f, 8f, alpha * gold);
        }
        if (here > 0) outline(g, x + INSET + COL[here - 1] * PITCH, y + INSET + ROW[here - 1] * PITCH, alpha);
    }

    private static void floor(GuiGraphics g, int x, int y, float alpha) {
        int cut = 5, shade = Ink.a(alpha * 0.26f, 0x050914), line = Ink.a(alpha, 0x4D0E08);
        Kit.cut(g, x + 1, y + 2, SIZE - 1, SIZE - 1, cut, Kit.ALL, shade, shade);
        Kit.cut(g, x, y, SIZE - 1, SIZE - 1, cut, Kit.ALL, line, line);
        Games.Game game = Games.of("md");
        int in = SIZE - 3;
        for (int r = 0; r < cut - 1; r++) {
            int w = in - 2 * (cut - 1 - r);
            game.drawChecker(g, x + 1 + cut - 1 - r, y + 1 + r, w, 1, 0f, alpha);
            game.drawChecker(g, x + 1 + cut - 1 - r, y + in - r, w, 1, 0f, alpha);
        }
        game.drawChecker(g, x + 1, y + cut, in, in - 2 * (cut - 1), 0f, alpha);
        // A shade darker than the lava in the rooms, or the two run into each other.
        int dim = Ink.a(alpha * 0.34f, 0x7A0D0A);
        Kit.cut(g, x + 1, y + 1, in, in, cut - 1, Kit.ALL, dim, dim);
        g.fill(x + cut, y + 1, x + 1 + in - cut + 1, y + 2, Ink.a(alpha * 0.7f, 0xFFB56B));
    }

    private void room(GuiGraphics g, int room, int x, int y, float alpha) {
        float time = elapsed[room];
        float level = lava[room].to(Ink.clamp01(time / MELT)) * 9f;
        float burnt = shut[room].to(time >= SHUT || room == CORE && time >= MELT ? 1f : 0f);
        Draw.begin();
        Draw.fill(g, x - 1, y - 1, x + PITCH, y + PITCH, Ink.a(alpha, ICE_EDGE));

        Draw.rect(g, x, y, 9, 9, Ink.a(alpha, ICE), Ink.a(alpha, ICE_SHADE));
        Draw.fill(g, x, y, x + 9, y + 1, Ink.a(alpha, ICE_LIGHT));
        Draw.fill(g, x, y + 1, x + 1, y + 9, Ink.a(alpha, ICE_LIGHT));
        Draw.fill(g, x + 2, y + 2, x + 4, y + 3, Ink.a(alpha, Ink.WHITE));
        Draw.fill(g, x + 2, y + 3, x + 3, y + 4, Ink.a(alpha, Ink.WHITE));

        if (level > 0.05f) {
            Draw.rect(g, x, y + 9 - level, 9, level, Ink.a(alpha, 0xFF9A1F), Ink.a(alpha, 0xD62A08));
            Draw.rect(g, x, y + 9 - level, 9, Math.min(1f, level), Ink.a(alpha, Ink.GOLD_LIGHT));
        }
        if (room != CORE && time > DOORS) {
            float d = Ink.clamp01((time - DOORS) / (CLOSED - DOORS)) * 4.5f;
            int door = Ink.a(alpha, NETHERITE);
            Draw.rect(g, x, y, 9, d, door);
            Draw.rect(g, x, y + 9 - d, 9, d, door);
            Draw.rect(g, x, y + d, d, 9 - 2 * d, door);
            Draw.rect(g, x + 9 - d, y + d, d, 9 - 2 * d, door);
        }
        if (burnt > 0.02f) {
            float a = alpha * burnt;
            Draw.rect(g, x, y, 9, 9, Ink.a(a, Ink.dark(BURNT, 0.25f)), Ink.a(a, BURNT));
            Draw.fill(g, x, y + 8, x + 9, y + 9, Ink.a(a, 0x7A2110));
        }
        Draw.end(g);
    }

    /** White line around the room you stand in. */
    private static void outline(GuiGraphics g, int x, int y, float alpha) {
        Draw.begin();
        int c = Ink.a(alpha, Ink.WHITE);
        Draw.fill(g, x - 1, y - 1, x + 10, y, c);
        Draw.fill(g, x - 1, y + 9, x + 10, y + 10, c);
        Draw.fill(g, x - 1, y, x, y + 9, c);
        Draw.fill(g, x + 9, y, x + 10, y + 9, c);
        Draw.end(g);
    }

    /** Somebody on the plan: gold for the player this HUD is about, the team's colour for the others, pale when frozen. */
    static void marker(GuiGraphics g, int x, int y, double blockX, double blockZ, boolean self, boolean frozen, int rgb, float alpha) {
        double px = (blockX - ORIGIN) / STEP * PITCH, pz = (blockZ - ORIGIN) / STEP * PITCH;
        if (px < -1 || pz < -1 || px > GRID * PITCH || pz > GRID * PITCH) return;
        g.pose().pushMatrix();
        g.pose().translate(x + INSET + (float) px - 3.5f, y + INSET + (float) pz - 3.5f);
        if (self) {
            Kit.diamond(g, 0, 0, 7, alpha);
        } else {
            Kit.rhombus(g, 0, 0, 7, Ink.a(alpha, frozen ? ICE_EDGE : Ink.WHITE));
            Kit.rhombus(g, 1, 1, 5, Ink.a(alpha, frozen ? 0xD8FDFF : Ink.dark(rgb, 0.12f)));
        }
        g.pose().popMatrix();
    }

    /** Block coordinates of a room's middle. */
    static double[] middle(int room) {
        return new double[]{ORIGIN + (COL[room - 1] + 0.5) * STEP, ORIGIN + (ROW[room - 1] + 0.5) * STEP};
    }
}
