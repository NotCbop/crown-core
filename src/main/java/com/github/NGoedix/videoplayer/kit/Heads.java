package com.github.NGoedix.videoplayer.kit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.UUID;

/**
 * Player faces for anyone: from the tab list when they are online, otherwise looked up once in the background by uuid
 * (event history, profiles, replays) with the default skin until it arrives.
 */
public final class Heads {

    private Heads() {}

    public static PlayerSkin skin(UUID id, String name) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) {
            PlayerInfo info = id != null ? mc.getConnection().getPlayerInfo(id) : null;
            if (info == null && name != null) info = mc.getConnection().getPlayerInfo(name);
            if (info != null) return info.getSkin();
        }
        if (id == null) return DefaultPlayerSkin.getDefaultSkin();
        PlayerSkin known = SkinShelf.find(id);
        return known != null ? known : DefaultPlayerSkin.get(id);
    }

    /** Face with hat layer. */
    public static void draw(GuiGraphics g, UUID id, String name, float x, float y, int size, float alpha) {
        draw(g, id, name, x, y, size, Ink.a(alpha, Ink.WHITE));
    }

    /** Face multiplied by a colour, e.g. a dark blue-grey for somebody who is out. */
    public static void draw(GuiGraphics g, UUID id, String name, float x, float y, int size, int argb) {
        if ((argb >>> 24) < 4) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        PlayerFaceRenderer.draw(g, skin(id, name), 0, 0, size, argb);
        g.pose().popMatrix();
    }

    /** Face in a 1 px frame of the team's dark tone (total size + 2); {@code out} darkens it and lays a cross on top. */
    public static void framed(GuiGraphics g, UUID id, String name, int x, int y, int size, int teamRgb, boolean out, float alpha) {
        Kit.cut(g, x, y, size + 2, size + 2, 1, Kit.ALL, Ink.a(alpha, Ink.dark(teamRgb, 0.66f)), Ink.a(alpha, Ink.dark(teamRgb, 0.66f)));
        draw(g, id, name, x + 1, y + 1, size, out ? Ink.a(alpha, 0x4A5470) : Ink.a(alpha, Ink.WHITE));
        if (out) Icon.draw(g, "cross", x + (size + 2 - 9) / 2f, y + (size + 2 - 9) / 2f, alpha);
    }
}
