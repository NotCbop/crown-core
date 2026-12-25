package com.github.NGoedix.videoplayer.client;

import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.settings.HudTrial;
import com.github.NGoedix.videoplayer.state.Demo;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

/**
 * {@code /crowncore <page>} opens a page, {@code /crowncore demo <scene>} shows a feature with pretend data.
 * Not {@code /crown}: a client command of that name would swallow the plugin's.
 */
public final class CrownCommand {

    private static Runnable pending;

    private CrownCommand() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            Runnable r = pending;
            pending = null;
            if (r != null) r.run();
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> {
            var root = literal("crowncore").executes(c -> open("settings"));
            for (String id : Pages.all().keySet()) root.then(literal(id).executes(c -> open(id)));
            root.then(literal("demo").then(argument("scene", StringArgumentType.word())
                    .suggests((c, b) -> {
                        b.suggest("stop");
                        return SharedSuggestionProvider.suggest(Scenes.all().keySet(), b);
                    })
                    .executes(c -> {
                        String id = StringArgumentType.getString(c, "scene");
                        if (id.equals("stop")) {
                            later(() -> {
                                if (!HudTrial.stop()) Demo.stop();
                            });
                        } else if (Scenes.all().containsKey(id)) {
                            later(() -> Scenes.start(id));
                        } else {
                            c.getSource().sendError(Component.literal("There is no scene called " + id + "."));
                        }
                        return 1;
                    })));
            dispatcher.register(root);
        });
    }

    private static int open(String page) {
        later(() -> Pages.open(page));
        return 1;
    }

    /** The chat screen is still closing while a command runs, and would close our screen with it: wait for the tick to end. */
    private static void later(Runnable r) {
        pending = r;
    }
}
