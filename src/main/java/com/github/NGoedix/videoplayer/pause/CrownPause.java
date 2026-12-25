package com.github.NGoedix.videoplayer.pause;

import com.github.NGoedix.videoplayer.client.CrownServer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.PauseScreen;

import java.util.List;

/**
 * What Crown adds to Minecraft's own pause menu on its servers: the way to your album here, the event's name and games in
 * {@link EventPanel} (painted from {@code mixin/PauseScreenMixin}).
 */
public final class CrownPause {

    private CrownPause() {}

    public static void register() {
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof PauseScreen menu) || !menu.showsPauseMenu() || !CrownServer.isPresent()) return;
            List<AbstractWidget> widgets = Screens.getButtons(screen);
            AlbumButton button = new AlbumButton(screen, widgets);
            widgets.add(button);
            ScreenEvents.beforeRender(screen).register((s, g, mouseX, mouseY, delta) -> button.settle());
        });
    }
}
