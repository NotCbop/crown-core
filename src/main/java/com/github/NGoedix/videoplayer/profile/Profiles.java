package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.client.Pages;
import com.github.NGoedix.videoplayer.web.Archive;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.UUID;

/** Career pages: every player's sticker album. */
public final class Profiles {

    private Profiles() {}

    public static void register() {
        AlbumStore.register();
        AlbumDemo.register();
        Pages.add("profile", "My album", "Your career and stickers", "person", true, Profiles::mine);
    }

    /** Opens someone's album over whatever is on screen. Either argument may be missing (null), not both. */
    public static void open(UUID id, String name) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new AlbumScreen(mc.screen, id, name));
    }

    private static Screen mine(Screen parent) {
        Archive.demo = false;
        var user = Minecraft.getInstance().getUser();
        return new AlbumScreen(parent, user.getProfileId(), user.getName());
    }
}
