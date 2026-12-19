package com.github.NGoedix.videoplayer.scoreboard;

import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/**
 * Client-side {@code /crownboard on|off}: the player's own choice between the broadcast-style scoreboard and the
 * client's sidebar (saved by {@link BoardToggle}). The server can also switch it off for everyone with a
 * {@code board on|off} body on {@code crown:play}.
 */
public final class BoardCommand {

    private BoardCommand() {}

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommandManager.literal("crownboard")
                        .then(ClientCommandManager.literal("on").executes(ctx -> {
                            BroadcastBoard.setUserEnabled(true);
                            feedback(ctx.getSource(), BroadcastBoard.serverEnabled
                                    ? "Crown scoreboard on."
                                    : "Crown scoreboard on (the server has it switched off right now).");
                            return 1;
                        }))
                        .then(ClientCommandManager.literal("off").executes(ctx -> {
                            BroadcastBoard.setUserEnabled(false);
                            feedback(ctx.getSource(), "Crown scoreboard off. Use /crownboard on to switch back.");
                            return 1;
                        }))));
    }

    private static void feedback(FabricClientCommandSource source, String text) {
        source.sendFeedback(Component.literal("[Scoreboard] " + text));
    }
}
