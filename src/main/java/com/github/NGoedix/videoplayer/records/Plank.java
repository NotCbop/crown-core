package com.github.NGoedix.videoplayer.records;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;

/** A shelf board: lit top edge, the game's checker strip along its front with the name on it, a shadow under it. */
final class Plank {

    static final int HEIGHT = 14;

    private Plank() {}

    /** @param dim 0 for a board in full colour, up to 1 for one that has nothing on it yet */
    static void draw(GuiGraphics g, Games.Game game, String name, int x, int y, int w, float dim, float alpha) {
        int edge = Ink.dark(game.rgb(), 0.62f);
        g.fill(x - 2, y, x + w + 2, y + HEIGHT, Ink.a(alpha, edge));
        game.drawChecker(g, x - 1, y + 3, w + 2, HEIGHT - 4, 0f, alpha);
        g.fill(x - 1, y + 1, x + w + 1, y + 2, Ink.a(alpha, Ink.light(game.rgb(), 0.62f)));
        g.fill(x - 1, y + 2, x + w + 1, y + 3, Ink.a(alpha, Ink.light(game.rgb(), 0.22f)));
        if (dim > 0f) g.fill(x - 1, y + 1, x + w + 1, y + HEIGHT - 1, Ink.a(alpha * dim, Ink.NIGHT));
        Draw.rect(g, x, y + HEIGHT, w, 5, Ink.a(alpha * 0.45f, 0x050914), Ink.a(0f, 0x050914));
        if (name.isEmpty()) return;
        int label = Ink.mix(Ink.dark(game.rgb(), 0.42f), Ink.NIGHT, dim * 0.6f);
        Kit.strip(g, x - 1, y + 3, Type.width(Type.title(name)) + 18, HEIGHT - 4, label, alpha, 7);
        Type.on(g, Type.title(name), x + 5, y + 4, Ink.a(alpha * (1f - dim * 0.4f), Ink.WHITE), label, Type.LEFT);
    }
}
