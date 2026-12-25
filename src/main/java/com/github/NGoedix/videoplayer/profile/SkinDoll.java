package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Heads;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.UUID;

/** A player cut out of paper: the front of their skin, flat, with a sticker's white edge. 16 x 32 skin pixels. */
final class SkinDoll {

    /** Place on the doll, then the part on the skin and its outer layer. */
    private record Part(int x, int y, int w, int h, int u, int v, int outerU, int outerV) {}

    private static final Part HEAD = new Part(4, 0, 8, 8, 8, 8, 40, 8);
    private static final Part[] WIDE = parts(4), SLIM = parts(3);

    private SkinDoll() {}

    private static Part[] parts(int arm) {
        return new Part[]{
                new Part(4, 20, 4, 12, 4, 20, 4, 36), new Part(8, 20, 4, 12, 20, 52, 4, 52),
                new Part(4, 8, 8, 12, 20, 20, 20, 36),
                new Part(4 - arm, 8, arm, 12, 44, 20, 44, 36), new Part(12, 8, arm, 12, 36, 52, 52, 52), HEAD};
    }

    static void draw(GuiGraphics g, UUID id, String name, int x, int y, int scale) {
        PlayerSkin skin = Heads.skin(id, name);
        Identifier texture = skin.body().texturePath();
        Part[] parts = skin.model() == PlayerModelType.SLIM ? SLIM : WIDE;
        edge(g, parts, x + 2, y + 3, scale, 2, Ink.a(0.30f, 0x050914));
        edge(g, parts, x, y, scale, 2, Ink.solid(0xC9D6FF));
        edge(g, parts, x, y - 1, scale, 2, Ink.solid(Ink.WHITE));
        for (Part p : parts) {
            part(g, texture, p, p.u, p.v, x, y, scale);
            part(g, texture, p, p.outerU, p.outerV, x, y, scale);
        }
    }

    private static void part(GuiGraphics g, Identifier texture, Part p, int u, int v, int x, int y, int scale) {
        Draw.image(g, texture, x + p.x * scale, y + p.y * scale, p.w * scale, p.h * scale, u, v, p.w, p.h, 64, 64, -1);
    }

    private static void edge(GuiGraphics g, Part[] parts, int x, int y, int scale, int out, int argb) {
        if (argb >>> 24 < 255) {
            // a see-through shadow must not stack where parts meet
            Kit.cut(g, x - out, y + 8 * scale - out, 16 * scale + 2 * out, 12 * scale + 2 * out, 1, Kit.ALL, argb, argb);
            g.fill(x + 4 * scale - out, y + 20 * scale + out, x + 12 * scale + out, y + 32 * scale + out, argb);
            return;
        }
        for (Part p : parts)
            Kit.cut(g, x + p.x * scale - out, y + p.y * scale - out, p.w * scale + 2 * out, p.h * scale + 2 * out, 1, Kit.ALL, argb, argb);
    }
}
