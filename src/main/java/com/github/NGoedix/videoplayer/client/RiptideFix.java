package com.github.NGoedix.videoplayer.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;

/**
 * State for the Riptide + Depth Strider drag fix ({@code mixin/RiptideDepthStriderMixin},
 * bug MC-136249). It only applies on a Crown server, so it can never set off another server's
 * anticheat. The plugin can turn it off with {@code riptidefix off} on {@code crown:play}, for
 * example if a server-side movement anticheat flags the faster riptide. That switch resets to on
 * at every disconnect.
 */
@Environment(EnvType.CLIENT)
public final class RiptideFix {

    private static volatile boolean serverEnabled = true;

    private RiptideFix() {}

    public static boolean active() {
        return serverEnabled && CrownServer.isPresent();
    }

    public static void setServerEnabled(boolean enabled) {
        serverEnabled = enabled;
    }

    public static void register() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> serverEnabled = true);
    }
}
