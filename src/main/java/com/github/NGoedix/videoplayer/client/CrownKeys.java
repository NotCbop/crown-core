package com.github.NGoedix.videoplayer.client;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

/** Every key CrownCore uses, all in one group of the controls screen. */
public final class CrownKeys {

    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Draw.id("crowncore"));

    public static final KeyMapping SPECTATE_NEXT = key("spectate_next", GLFW.GLFW_KEY_RIGHT);
    public static final KeyMapping SPECTATE_PREVIOUS = key("spectate_previous", GLFW.GLFW_KEY_LEFT);
    public static final KeyMapping SPECTATE_FREE = key("spectate_free", GLFW.GLFW_KEY_DOWN);
    public static final KeyMapping EVENTS = key("events", InputConstants.UNKNOWN.getValue());
    public static final KeyMapping REPLAYS = key("replays", InputConstants.UNKNOWN.getValue());
    public static final KeyMapping SETTINGS = key("settings", InputConstants.UNKNOWN.getValue());
    public static final KeyMapping LAYOUT = key("layout", InputConstants.UNKNOWN.getValue());

    private CrownKeys() {}

    private static KeyMapping key(String name, int code) {
        return KeyBindingHelper.registerKeyBinding(new KeyMapping("key.crown." + name, InputConstants.Type.KEYSYM, code, CATEGORY));
    }

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.player == null || mc.screen != null) return;
            while (EVENTS.consumeClick()) Pages.open("events");
            while (REPLAYS.consumeClick()) Pages.open("replays");
            while (SETTINGS.consumeClick()) Pages.open("settings");
            while (LAYOUT.consumeClick()) Pages.open("layout");
        });
    }
}
