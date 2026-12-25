package com.github.NGoedix.videoplayer.pause;

import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;

import java.util.Set;

/**
 * The event on Minecraft's pause menu: its name on a gold plate at the top and its games in order left of the buttons.
 * One panel belongs to one opened menu, so it comes in once and not again after a look at the options.
 */
public final class EventPanel {

    /** Minecraft's column of buttons. */
    private static final int BUTTONS = 204;
    private static final int TOP = 42, FOOT = 14, MAX_W = 224, MAX_H = 330;
    /** Narrower than the first it is drawn smaller if it can be; narrower than the second it is left out. */
    private static final int GOOD_W = 138, LEAST_W = 96;
    /** Essential's player and the button under it, which stand where the games go. Its wardrobe is in its right column too. */
    private static final Set<String> IN_THE_WAY = Set.of("<essential_player>", "<essential_wardrobe_2>");

    private long openedAt;
    private Route route;
    /** GUI pixels to one of the panel's own. */
    private float scale;
    private int left;
    private String fitted = "";

    /** Behind the buttons, over the blurred world. */
    public void draw(Screen menu, GuiGraphics g) {
        if (!CrownState.known()) return;
        long now = Motion.now();
        if (openedAt == 0) openedAt = now;
        clear(menu);
        fit(menu);
        g.pose().pushMatrix();
        g.pose().scale(scale, scale);
        int plate = Math.max(6, left), room = Math.round(menu.width / scale) - plate - 6;
        Kit.hangingPlate(g, Type.fit(CrownState.event().name(), Type.TITLE, (room - 30) / 2), plate, openedAt, now);
        if (route != null) route.draw(g, openedAt, now);
        g.pose().popMatrix();
    }

    /**
     * Essential keeps these widgets so that other mods can move its pieces. Moved out of the window rather than hidden: its
     * sale flag follows the button but is not hidden with it.
     */
    private static void clear(Screen menu) {
        for (GuiEventListener child : menu.children()) {
            if (child instanceof AbstractWidget w && IN_THE_WAY.contains(w.getMessage().getString())) w.setX(-500);
        }
    }

    /** Every real pixel counts here, so the panel may be drawn smaller than the GUI, but only by whole pixels. */
    private void fit(Screen menu) {
        int gui = Minecraft.getInstance().getWindow().getGuiScale();
        int[] gap = gap(menu);
        String now = gap[0] + " " + gap[1] + " " + menu.width + " " + menu.height + " " + gui;
        if (now.equals(fitted)) return;
        fitted = now;
        int room = (gap[1] - gap[0]) * gui, pixel = pixel(room, gui, GOOD_W);
        if (pixel == 0) pixel = pixel(room, gui, LEAST_W);
        route = null;
        scale = 1f;
        left = 6;
        if (pixel == 0) return;
        scale = pixel / (float) gui;
        room /= pixel;
        int w = Math.min(MAX_W, room - 2 * edge(room));
        left = Math.round(gap[0] / scale) + room - w - Math.clamp((room - w) / 3, edge(room), 48);
        int free = menu.height * gui / pixel - TOP - FOOT, h = Math.min(free, MAX_H);
        route = new Route(left, TOP + (free - h) / 2, w, h);
    }

    /** The largest pixel at which the panel gets this wide, 0 when none does. */
    private static int pixel(int room, int gui, int wide) {
        for (int p = gui; p >= Math.min(gui, 2); p--) if (room / p - 2 * edge(room / p) >= wide) return p;
        return 0;
    }

    private static int edge(int room) {
        return room < 125 ? 4 : room < 160 ? 6 : 13;
    }

    /** The widest stretch left of the buttons that no other mod's widget stands in, from and to. */
    private static int[] gap(Screen menu) {
        int end = (menu.width - BUTTONS) / 2, from = 0;
        int[] best = {0, 0};
        while (from < end) {
            int to = end, next = end;
            for (GuiEventListener child : menu.children()) {
                if (!(child instanceof AbstractWidget w) || !w.visible || w.getBottom() <= TOP || w.getX() >= end || w.getRight() <= from) continue;
                if (w.getX() < to) {
                    to = Math.max(from, w.getX());
                    next = w.getRight();
                }
            }
            if (to - from > best[1] - best[0]) best = new int[]{from, to};
            from = Math.max(from + 1, next);
        }
        return best;
    }
}
