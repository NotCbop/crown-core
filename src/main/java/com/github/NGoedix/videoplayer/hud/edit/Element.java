package com.github.NGoedix.videoplayer.hud.edit;

import net.minecraft.client.gui.GuiGraphics;

/** Something the editor can move: a HUD piece, the kill feed or the scoreboard. Coordinates are GUI pixels. */
abstract class Element {

    final String key;
    final String title;
    /** Where it was at the last {@link #measure}. */
    float x, y, w, h;

    Element(String key, String title) {
        this.key = key;
        this.title = title;
    }

    /** Only part of this game's HUD, or null for always. */
    String game() {
        return null;
    }

    boolean movable() {
        return true;
    }

    boolean sizable() {
        return true;
    }

    /** Whether {@link #draw} honours its alpha; the others get a veil when they are switched off. */
    boolean fades() {
        return true;
    }

    /** Updates the box; false while there is nothing to show. */
    abstract boolean measure(int guiW, int guiH);

    abstract void draw(GuiGraphics g, float alpha, long now);

    abstract void moveTo(float left, float top, int guiW, int guiH);

    /** Its own size, 1 = natural. Setting it also updates {@link #w} and {@link #h}. */
    abstract float size();

    abstract void size(float value);

    abstract boolean on();

    abstract Spot spot();

    abstract void spot(Spot spot);

    /** The spot it ships with. */
    abstract Spot home();

    /** Writes the player's choice to disk. */
    abstract void save();

    final void on(boolean value) {
        Spot s = spot();
        spot(new Spot(s.x(), s.y(), s.scale(), value));
    }

    final boolean has(double px, double py) {
        return px >= x && px < x + w && py >= y && py < y + h;
    }

    final boolean touches(float ox, float oy, float ow, float oh) {
        return x < ox + ow && x + w > ox && y < oy + oh && y + h > oy;
    }

    static float clamp(float v, float min, float max) {
        return v < min ? min : Math.min(v, Math.max(min, max));
    }
}
