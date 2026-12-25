package com.github.NGoedix.videoplayer.replay.ui;

import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.NameTag;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Shapes the replay pages share, all put together from the kit's. */
public final class Pieces {

    private Pieces() {}

    /** A key that leans to the right, in whole pixel steps: outline, body, lit top edge, dark underside. */
    static void slab(GuiGraphics g, int x, int y, int w, int h, int lean, int rgb, int outline, float alpha) {
        if (alpha <= 0.01f) return;
        lean(g, x, y, w, h, lean, 0, Ink.a(alpha, outline), 0, h);
        lean(g, x, y, w, h, lean, 1, Ink.a(alpha, rgb), 1, h - 1);
        lean(g, x, y, w, h, lean, 1, Ink.a(alpha, Ink.light(rgb, 0.36f)), 1, 2);
        lean(g, x, y, w, h, lean, 1, Ink.a(alpha, Ink.dark(rgb, 0.28f)), h - 2, h - 1);
    }

    /** Rows {@code from..to} of the leaning shape, {@code inset} in from its sides; rows that line up are one fill. */
    private static void lean(GuiGraphics g, int x, int y, int w, int h, int lean, int inset, int argb, int from, int to) {
        int r = from;
        while (r < to) {
            int shift = lean * (h - 1 - r) / Math.max(1, h - 1), end = r + 1;
            while (end < to && lean * (h - 1 - end) / Math.max(1, h - 1) == shift) end++;
            g.fill(x + shift + inset, y + r, x + w - lean + shift - inset, y + end, argb);
            r = end;
        }
    }

    /** A line of text on a small dark panel, centred over {@code x} with its lower edge at {@code bottom}. */
    static void tag(GuiGraphics g, String text, int x, int bottom, int screenWidth, float alpha) {
        NameTag.above(g, text, x, bottom, screenWidth, alpha);
    }

    /** The game's checker with corners cut like a ticket's. */
    public static void checker(GuiGraphics g, Games.Game game, int x, int y, int w, int h, int cut, int corners, float scroll, float alpha) {
        if (game == null || game.strip().isEmpty()) {
            int rgb = game == null ? Ink.DEEP : game.rgb();
            Kit.cut(g, x, y, w, h, cut, corners, Ink.a(alpha, rgb), Ink.a(alpha, Ink.dark(rgb, 0.18f)));
            return;
        }
        Identifier strip = Art.pack("games/" + game.strip() + "_anim");
        for (int r = 0; r < cut; r++) {
            int in = cut - r;
            row(g, strip, x, y, w, r, 1, (corners & Kit.TL) != 0 ? in : 0, (corners & Kit.TR) != 0 ? in : 0, scroll, alpha);
            row(g, strip, x, y, w, h - 1 - r, 1, (corners & Kit.BL) != 0 ? in : 0, (corners & Kit.BR) != 0 ? in : 0, scroll, alpha);
        }
        row(g, strip, x, y, w, cut, h - 2 * cut, 0, 0, scroll, alpha);
    }

    private static void row(GuiGraphics g, Identifier strip, int x, int y, int w, int at, int h, int left, int right, float scroll, float alpha) {
        Draw.tile(g, strip, 32, 32, 8, x + left, y + at, w - left - right, h, scroll + left, scroll + at, Ink.a(alpha, Ink.WHITE));
    }
}
