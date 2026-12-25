package com.github.NGoedix.videoplayer.kit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.UUID;

/**
 * Skins for anyone: from the tab list when they are online, otherwise looked up once in the background by uuid with the
 * default skin until it arrives.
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
}
