package com.github.NGoedix.videoplayer.replay.ui;

import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything on the replay controls that can be clicked, told anew while drawing each frame. A click goes to what was
 * last on screen there, the topmost one first.
 */
final class Spots {

    private record Spot(String id, int x, int y, int w, int h, String tip, Runnable run, Runnable twice) {
        boolean at(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final List<Spot> spots = new ArrayList<>();
    private final Map<String, Motion.Glide> hover = new HashMap<>();
    private final Map<String, Long> pressed = new HashMap<>();
    private int mouseX, mouseY;
    private boolean live;
    private String over = "";

    /** @param live false while something else has the mouse: nothing lights up then */
    void begin(int mouseX, int mouseY, boolean live) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        this.live = live;
        over = "";
        Spot top = live ? find(mouseX, mouseY) : null;
        if (top != null) over = top.id;
        spots.clear();
    }

    private Spot find(double x, double y) {
        for (int i = spots.size() - 1; i >= 0; i--) if (spots.get(i).at(x, y)) return spots.get(i);
        return null;
    }

    void add(String id, int x, int y, int w, int h, String tip, Runnable run) {
        add(id, x, y, w, h, tip, run, null);
    }

    void add(String id, int x, int y, int w, int h, String tip, Runnable run, Runnable twice) {
        spots.add(new Spot(id, x, y, w, h, tip, run, twice));
    }

    boolean over(String id) {
        return live && over.equals(id);
    }

    /** 0..1, eased. */
    float hover(String id) {
        return hover.computeIfAbsent(id, k -> new Motion.Glide(160f, 0f)).to(over(id) ? 1f : 0f);
    }

    boolean down(String id) {
        return Motion.now() - pressed.getOrDefault(id, -1000L) < 110;
    }

    boolean click(double x, double y, boolean doubleClick) {
        Spot s = find(x, y);
        if (s == null) return false;
        if (s.run == null) return true;
        pressed.put(s.id, Motion.now());
        Sfx.ui("ui_click");
        if (doubleClick && s.twice != null) s.twice.run();
        else s.run.run();
        return true;
    }

    /** One short line above what the mouse is on. */
    void tip(GuiGraphics g, int screenWidth) {
        if (!live) return;
        for (int i = spots.size() - 1; i >= 0; i--) {
            Spot s = spots.get(i);
            if (!s.id.equals(over)) continue;
            if (s.tip != null) Pieces.tag(g, s.tip, s.x + s.w / 2, s.y - 5, screenWidth, hover(s.id));
            return;
        }
    }

    // ---- the leaning keys of the deck ----

    static final int KEY_H = 16, LEAN = 4;

    /** A key with a picture from the pack; {@code on} keys are gold. */
    void icon(GuiGraphics g, String id, int x, int y, int w, String icon, boolean on, float alpha, String tip, Runnable run) {
        slab(g, id, x, y, w, on, alpha, tip, run);
        Icon.draw(g, icon, x + (w - 9) / 2f, y + 3.5f + (down(id) ? 1 : 0), alpha);
    }

    void word(GuiGraphics g, String id, int x, int y, int w, String word, float alpha, String tip, Runnable run) {
        slab(g, id, x, y, w, false, alpha, tip, run);
        Type.on(g, Type.title(word), x + w / 2f, y + 4 + (down(id) ? 1 : 0), Ink.a(alpha, Ink.CREAM), Ink.ROYAL, Type.CENTER);
    }

    private void slab(GuiGraphics g, String id, int x, int y, int w, boolean on, float alpha, String tip, Runnable run) {
        int rgb = on ? Ink.GOLD : Ink.mix(Ink.ROYAL, Ink.BRIGHT, hover(id));
        Pieces.slab(g, x, y + (down(id) ? 1 : 0), w, KEY_H, LEAN, rgb, on ? Ink.GOLD_OUTLINE : Ink.dark(Ink.ROYAL, 0.72f), alpha);
        add(id, x + LEAN / 2, y, w - LEAN, KEY_H, tip, run);
    }
}
