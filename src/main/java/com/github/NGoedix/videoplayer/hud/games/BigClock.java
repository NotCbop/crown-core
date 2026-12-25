package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.client.gui.GuiGraphics;

/** A running time in the event's large lettering. Every figure has a cell of the same width, so it does not wobble. */
final class BigClock {

    private static final int DIGIT = 10, SIGN = 4, GAP = 2;

    private BigClock() {}

    static int width(String text) {
        int w = -GAP;
        for (int i = 0; i < text.length(); i++) w += cell(text.charAt(i));
        return w;
    }

    static void draw(GuiGraphics g, String text, int x, int y, int rgb, int edge, float alpha) {
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            Type.big(g, Type.title(String.valueOf(ch)), x + (ch == '1' ? 1 : 0), y, 2, Ink.a(alpha, rgb), edge, Type.LEFT);
            x += cell(ch);
        }
    }

    private static int cell(char ch) {
        return Character.isDigit(ch) ? DIGIT : SIGN;
    }
}
