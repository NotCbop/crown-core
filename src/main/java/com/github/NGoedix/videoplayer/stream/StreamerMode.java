package com.github.NGoedix.videoplayer.stream;

import com.github.NGoedix.videoplayer.client.CrownServer;
import com.github.NGoedix.videoplayer.hud.Notices;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.killfeed.KillEntry;
import com.github.NGoedix.videoplayer.killfeed.KillFeed;
import com.github.NGoedix.videoplayer.killfeed.KillMethod;
import com.github.NGoedix.videoplayer.killfeed.PlayerRef;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

/**
 * What to hide while streaming, as picked in the settings. Everything that draws a name, a score or an address asks
 * here (scores also through {@link CrownState#hideScores()}). It is a plain switch: a mod cannot tell whether a
 * capture program is running, so this does not pretend to know.
 */
public final class StreamerMode {

    /** Numbers for players the event's state does not know (another server, an old plugin), in order of appearance. */
    private static final Map<String, Integer> STRANGERS = new HashMap<>();

    /** Set on joining, until the server turns out to be Crown's: there is nothing to cover on others. */
    private static boolean remindSoon;

    private StreamerMode() {}

    public static void register() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> remindSoon = CrownConfig.streamer.get());
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!remindSoon || mc.player == null || !CrownServer.isPresent()) return;
            remindSoon = false;
            remind();
        });
        CrownState.onLeave(() -> {
            remindSoon = false;
            STRANGERS.clear();
        });
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) ->
                dispatcher.register(literal("crowncore").then(command())));
        Scenes.add("streamer", "Streamer mode, with your own choices", StreamerMode::demo);
    }

    // ---- what is hidden ----

    /** Other players' names. */
    public static boolean names() {
        return CrownConfig.streamer.get() && CrownConfig.streamerNames.get();
    }

    /** Coins, places and gaps, until the event is over. */
    public static boolean scores() {
        return CrownConfig.streamer.get() && CrownConfig.streamerScores.get()
                && CrownState.event().phase() != CrownState.Phase.FINISHED;
    }

    /** The address, versions and links. */
    public static boolean server() {
        return CrownConfig.streamer.get() && CrownConfig.streamerServer.get();
    }

    /** The name to print for a player known only by name (chat, the sidebar); see also {@link CrownState.Player#shownName()}. */
    public static String shown(String name) {
        if (!names() || name.equalsIgnoreCase(Minecraft.getInstance().getUser().getName())) return name;
        CrownState.Player player = CrownState.playerByName(name);
        if (player != null) return player.shownName();
        return "Player " + STRANGERS.computeIfAbsent(name.toLowerCase(Locale.ROOT), k -> STRANGERS.size() + 1);
    }

    /**
     * What stands where something is covered: a quiet plate in the tone of the surface, as wide as what it hides. Its dark
     * edge keeps it visible when the world shines through the surface in the same tone.
     */
    public static void block(GuiGraphics g, int x, int y, int w, int h, int surface, float alpha) {
        int edge = Ink.a(alpha, Ink.dark(surface, 0.2f)), fill = Ink.a(alpha, Ink.light(surface, 0.3f));
        Kit.cut(g, x, y, w, h, w > 6 ? 1 : 0, Kit.DIAGONAL, edge, edge);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    // ---- telling the player ----

    private static void remind() {
        Notices.push("streamer", "Streamer mode is on", hidden());
    }

    /** "Names and standings are hidden." */
    private static String hidden() {
        List<String> parts = new ArrayList<>();
        if (names()) parts.add("names");
        if (scores()) parts.add("standings");
        if (server()) parts.add("server details");
        if (parts.isEmpty()) return "You have not picked anything to hide yet.";
        String last = parts.removeLast();
        String all = parts.isEmpty() ? last : String.join(", ", parts) + " and " + last;
        return Character.toUpperCase(all.charAt(0)) + all.substring(1) + " are hidden.";
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> command() {
        return literal("streamer").executes(c -> say(c.getSource()))
                .then(literal("on").executes(c -> set(c.getSource(), CrownConfig.streamer, true)))
                .then(literal("off").executes(c -> set(c.getSource(), CrownConfig.streamer, false)))
                .then(part("names", CrownConfig.streamerNames))
                .then(part("standings", CrownConfig.streamerScores))
                .then(part("server", CrownConfig.streamerServer));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> part(String word, CrownConfig.Option<Boolean> option) {
        return literal(word)
                .then(literal("hide").executes(c -> set(c.getSource(), option, true)))
                .then(literal("show").executes(c -> set(c.getSource(), option, false)));
    }

    private static int set(FabricClientCommandSource source, CrownConfig.Option<Boolean> option, boolean value) {
        option.set(value);
        return say(source);
    }

    private static int say(FabricClientCommandSource source) {
        source.sendFeedback(Component.literal(CrownConfig.streamer.get()
                ? "Streamer mode is on. " + hidden()
                : "Streamer mode is off."));
        return 1;
    }

    /** A pretend game with a few kills and the reminder: what is covered follows the settings. */
    private static void demo() {
        Demo.start("skb");
        List<Demo.Member> all = Demo.roster();
        Demo.Member me = all.stream().filter(m -> m.team.equals("blue")).findFirst().orElseThrow();
        kill(all.get(5), all.get(0), 1);
        kill(all.get(12), me, 2);
        kill(me, all.get(20), 1);
        remind();
    }

    private static void kill(Demo.Member victim, Demo.Member attacker, int streak) {
        KillFeed.add(new KillEntry(ref(victim), ref(attacker), KillMethod.MELEE, streak, false));
    }

    private static PlayerRef ref(Demo.Member m) {
        return new PlayerRef(m.name, CrownState.team(m.team).rgb());
    }
}
