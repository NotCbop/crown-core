package com.github.NGoedix.videoplayer.kit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** The name of a picture without words, on a small dark panel next to it while the pointer is there. */
public final class NameTag {

    private static final int HEIGHT = 15, PAD = 6;

    private NameTag() {}

    /** Centred over {@code x} with its lower edge at {@code bottom}, but never off the screen. */
    public static void above(GuiGraphics g, String text, int x, int bottom, int screenWidth, float alpha) {
        Component t = Type.body(text);
        int w = Type.width(t) + 2 * PAD;
        draw(g, t, Math.max(3, Math.min(screenWidth - w - 3, x - w / 2)), bottom - HEIGHT, w, alpha);
    }

    /** To the right of {@code x}, level with {@code middle}. */
    public static void beside(GuiGraphics g, String text, int x, int middle, float alpha) {
        Component t = Type.body(text);
        draw(g, t, x, middle - HEIGHT / 2, Type.width(t) + 2 * PAD, alpha);
    }

    private static void draw(GuiGraphics g, Component text, int x, int y, int w, float alpha) {
        g.nextStratum();
        Kit.panel(g, x, y, w, HEIGHT, Ink.NIGHT, alpha, 2, Kit.DIAGONAL, false);
        Type.on(g, text, x + PAD, y + 4, Ink.a(alpha, Ink.CREAM), Ink.NIGHT, Type.LEFT);
    }
}
