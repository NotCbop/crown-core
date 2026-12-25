package com.github.NGoedix.videoplayer.hud.edit;

import com.github.NGoedix.videoplayer.client.Pages;
import com.github.NGoedix.videoplayer.hud.Scenes;

/** Moving and resizing everything Crown draws: page "layout", {@code /crowncore layout}. */
public final class HudEditor {

    private HudEditor() {}

    public static void register() {
        Pages.add("layout", "Move the HUD", "Put every part of the HUD where you like it.", "tools", false, LayoutScreen::new);
        Scenes.add("layout", "Layout editor", () -> Pages.open("layout"));
    }
}
