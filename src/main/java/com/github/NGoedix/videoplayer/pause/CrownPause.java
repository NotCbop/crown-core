package com.github.NGoedix.videoplayer.pause;

import com.github.NGoedix.videoplayer.client.CrownServer;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import net.minecraft.client.Minecraft;

import java.util.Map;

/** The menu behind Esc on Crown servers (opened from {@code mixin/MinecraftPauseMixin}). */
public final class CrownPause {

    private CrownPause() {}

    public static void register() {
        Evening.register();
        Scenes.add("pause", "Pause menu during a game", () -> demo("skb"));
        Scenes.add("pause.lobby", "Pause menu between two games", () -> demo(""));
        Scenes.add("pause.finale", "Pause menu during Dodgebolt", () -> demo("db"));
        Scenes.add("pause.waiting", "Pause menu before the event says anything", () -> {
            Demo.stop();
            show();
        });
        Scenes.add("pause.leave", "Leaving in the middle of a game", () -> {
            demo("skb");
            Minecraft mc = Minecraft.getInstance();
            mc.setScreen(new LeaveScreen(mc.screen));
        });
    }

    /** @return true when Crown's menu was opened instead of the game's */
    public static boolean open() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !CrownConfig.pauseMenu.get()) return false;
        boolean crown = !mc.hasSingleplayerServer() && (CrownServer.isPresent() || CrownState.known());
        if (!crown && !Demo.active()) return false;
        show();
        return true;
    }

    private static void show() {
        Minecraft.getInstance().setScreen(new CrownPauseScreen());
    }

    private static void demo(String game) {
        Demo.start(game);
        Evening.pretend(Map.of("ar", 4, "bb", 1, "hitw", 7, "tgttos", 2));
        show();
    }
}
