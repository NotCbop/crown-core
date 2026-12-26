package com.github.NGoedix.videoplayer.pause;

import com.github.NGoedix.videoplayer.client.CrownServer;
import com.github.NGoedix.videoplayer.util.UserSwitch;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.PauseScreen;

import java.util.List;

/**
 * What Crown adds to Minecraft's own pause menu on its servers: the way to your album here, the event's name and games in
 * {@link EventPanel} (painted from {@code mixin/PauseScreenMixin}). {@code /crownmenu off} takes all of it away.
 */
public final class CrownPause {

    private static final UserSwitch SWITCH = new UserSwitch("crownmenu", "crown-menu.properties", "Pause menu",
            "Event and My album shown.", "Event and My album hidden. Use /crownmenu on to show them again.");

    private CrownPause() {}

    /** Whether the pause menu gets anything from Crown. */
    public static boolean active() {
        return SWITCH.on() && CrownServer.isPresent();
    }

    public static void register() {
        SWITCH.register();
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof PauseScreen menu) || !menu.showsPauseMenu() || !active()) return;
            List<AbstractWidget> widgets = Screens.getButtons(screen);
            AlbumButton button = new AlbumButton(screen, widgets);
            widgets.add(button);
            ScreenEvents.beforeRender(screen).register((s, g, mouseX, mouseY, delta) -> button.settle());
        });
    }
}
