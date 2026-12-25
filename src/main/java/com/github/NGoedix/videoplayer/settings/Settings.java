package com.github.NGoedix.videoplayer.settings;

import com.github.NGoedix.videoplayer.client.Pages;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.Minecraft;

/** The settings page and the two that hang off it: a field of view per game, and trying the HUD without a server. */
public final class Settings {

    private Settings() {}

    public static void register() {
        Pages.add("settings", "Settings", "Make CrownCore yours", "gear", true, SettingsScreen::new);
        Pages.add("fov", "Field of view", "One for each game", "fov", false, FovScreen::new);
        Pages.add("try", "Try the HUD", "See every panel with pretend scores", "play", false, TryHudScreen::new);
        Scenes.add("settings", "Settings", () -> Minecraft.getInstance().setScreen(new SettingsScreen(null)));
        Scenes.add("fov", "Field of view per game", () -> Minecraft.getInstance().setScreen(new FovScreen(null)));
        HudTrial.register();
        offers();
    }

    /** What "Try the HUD" shows: each game, then the parts that belong to none of them. */
    private static void offers() {
        for (Games.Game game : Games.ALL) Scenes.offer("hud." + game.id(), game.name(), "", "");
        Scenes.offer("team", "Team panel", "Your teammates in a fight", "teams");
        Scenes.offer("moments", "Crown moments", "All of them, one by one", "star");
        Scenes.offer("recap", "Results", "After a game of Sky Battle", "trophy");
        Scenes.offer("tab", "Player list", "What holding Tab shows", "list");
        Scenes.offer("spectate", "Spectator bar", "Once you are out", "eye");
        Scenes.offer("loading.skb", "Loading screen", "While a game starts", "hourglass");
        Scenes.offer("media.image", "Pictures", "Shown by the server", "camera");
    }

    /** These pages show the world itself behind their pictures, so the HUD in between has to go (see the mixin). */
    public static boolean coversHud() {
        var screen = Minecraft.getInstance().screen;
        return screen instanceof SettingsScreen || screen instanceof FovScreen;
    }
}
