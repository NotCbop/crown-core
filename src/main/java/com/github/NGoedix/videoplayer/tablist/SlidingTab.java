package com.github.NGoedix.videoplayer.tablist;

import com.github.NGoedix.videoplayer.client.CrownServer;
import com.github.NGoedix.videoplayer.util.UserSwitch;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/**
 * Minecraft's own player list on Crown servers: its content and size are left alone, but its box is rounded like the
 * scoreboard's and it slides in from the top edge of the screen and back out again. {@code /crowntab off} leaves the list
 * entirely to Minecraft.
 */
public final class SlidingTab {

    private static final UserSwitch SWITCH = new UserSwitch("crowntab", "crown-tab.properties", "Player list",
            "Crown player list on.", "Crown player list off. Use /crowntab on to switch back.");

    private static final float IN_MS = 300f, OUT_MS = 200f;
    /** The scoreboard's panel. */
    private static final int BOX = 0x7F0B0D12;
    /** How far above the screen the list waits, and how close to the edges it may come. */
    private static final int CLEAR = 8, EDGE = 3;

    /** 0 = above the screen, 1 = in its place. */
    private static float shown;
    private static long lastFrame;
    /** The box as it was last drawn, before it is moved. */
    private static int top, bottom;

    private SlidingTab() {}

    public static void register() {
        SWITCH.register();
    }

    /** Whether the list is drawn the Crown way. */
    public static boolean active() {
        return SWITCH.on() && CrownServer.isPresent();
    }

    /** Asked once a frame: whether the list is drawn, which is as long as the key is held and until it has slid out. */
    public static boolean visible(boolean held) {
        if (!active()) {
            shown = 0f;
            return held;
        }
        long now = Util.getMillis(), passed = now - lastFrame;
        lastFrame = now;
        // Nothing was drawn for a while (F1, another world loading): it is not still on its way out.
        if (!held && passed > 1000) shown = 0f;
        shown = Mth.clamp(shown + passed / (held ? IN_MS : -OUT_MS), 0f, 1f);
        return held || shown > 0f;
    }

    /** Draws the list where the slide has got to. */
    public static void slide(GuiGraphics g, Runnable list) {
        if (!active()) {
            list.run();
            return;
        }
        float away = 1f - shown;
        // All ten teams are just too tall for some screens: up a little, so that the lower corners show as well.
        int up = Mth.clamp(bottom + EDGE - g.guiHeight(), 0, Math.max(0, top - EDGE));
        g.pose().pushMatrix();
        g.pose().translate(0f, -up - away * away * away * (bottom == 0 ? g.guiHeight() : bottom + CLEAR));
        list.run();
        g.pose().popMatrix();
    }

    /**
     * One of the up to three boxes Minecraft puts right under each other (header, players, footer), as a part of one
     * rounded box. A part leaves its last row to the next one: without players theirs is a single row, too little for
     * the lower corners.
     */
    public static void box(GuiGraphics g, int x0, int y0, int x1, int y1, boolean first, boolean last) {
        if (first) top = y0;
        bottom = y1;
        int row = first ? y0 : y0 - 1, end = last ? y1 : y1 - 1;
        while (row < end) {
            int in = Math.max(corner(row - top), last ? corner(y1 - 1 - row) : 0);
            int to = in > 0 ? row + 1 : last ? y1 - 2 : end;
            g.fill(x0 + in, row, x1 - in, to, BOX);
            row = to;
        }
    }

    /** How far a row this many pixels from the edge is set in. */
    private static int corner(int fromEdge) {
        return Math.max(0, 2 - fromEdge);
    }
}
