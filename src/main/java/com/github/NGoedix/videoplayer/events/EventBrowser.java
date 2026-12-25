package com.github.NGoedix.videoplayer.events;

import com.github.NGoedix.videoplayer.client.Pages;
import com.github.NGoedix.videoplayer.hud.Scenes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Past events: the page behind the pause menu's entry, its key and {@code /crowncore events}. */
public final class EventBrowser {

    private EventBrowser() {}

    public static void register() {
        Pages.add("events", "Past events", "Results, finals and records", "list", true, EventBrowser::open);
        Scenes.add("events", "Past events: a whole evening", () -> sample("", false));
        Scenes.add("events.game", "Past events: one game", () -> sample("bb", false));
        Scenes.add("events.final", "Past events: the final", () -> sample("db", false));
        Scenes.add("events.records", "Past events: records", () -> sample("", true));
    }

    private static Screen open(Screen parent) {
        return new EventsScreen(parent, false);
    }

    /** Invented events, so the page can be looked at without the website. */
    private static void sample(String game, boolean records) {
        Minecraft.getInstance().setScreen(new EventsScreen(null, true).at(game, records));
    }
}
