package com.github.NGoedix.videoplayer.spectate;

import com.github.NGoedix.videoplayer.client.CrownKeys;
import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.network.PacketHandler;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Watching others once you are out. The plugin's SpectateModule moves the camera and says who may be watched (the shot
 * {@code spectate}); this side turns the keys into {@code spectate;<uuid>;<order>} and {@code spectate;off}, and keeps
 * the row of players that {@link SpectatorBar} draws, so a key always goes to the face you see next to the current one.
 */
public final class Spectate {

    /** Hammering a key steps through the faces at once, but moves the real camera no faster than this. */
    private static final long SEND_EVERY_MS = 250;
    /** How long to believe in a choice the server has not confirmed. */
    private static final long TRUST_MS = 2500;
    /** What the server sent before it knew that you let go. */
    private static final long STALE_MS = 400;

    private static boolean allowed;
    private static UUID target;
    private static UUID chosen;
    private static long chosenAt;
    private static boolean unsent;
    private static long sentAt;
    private static long stoppedAt;
    private static List<UUID> watchable = List.of();
    private static CrownState.Vital health;
    private static List<CrownState.Player> row = List.of();

    private Spectate() {}

    public static void register() {
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onShot(String topic, JsonObject data) {
                if (topic.equals("spectate")) accept(new GameData.Bag(data));
            }

            @Override
            public void onEvent(CrownState.Event was, CrownState.Event now) {
                if (!now.phase().inGame()) clear();
            }

            @Override
            public void onClear() {
                clear();
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(Spectate::tick);
        Hud.add(new SpectatorBar());
        SpectateDemo.register();
    }

    /** Who you are watching, or null while you play or fly around. */
    public static UUID watching() {
        return chosen != null ? chosen : target;
    }

    /** Whose numbers a HUD should show: the player you are watching, otherwise you. */
    public static UUID subject() {
        UUID w = watching();
        return w != null ? w : CrownState.selfId();
    }

    /** You are out of a game in which the server lets you look through others' eyes. */
    public static boolean allowed() {
        return allowed;
    }

    /** The players you can step through, in the order of the keys; whoever you are watching is always in it. */
    static List<CrownState.Player> row() {
        return row;
    }

    /** Still in, as opposed to the one who just went out while you watched. */
    static boolean standing(UUID id) {
        return watchable.contains(id);
    }

    /** Hearts of the player you are watching, when the server shares them. */
    static CrownState.Vital health(UUID id) {
        return health != null && id.equals(target) ? health : CrownState.vital(id);
    }

    private static void accept(GameData.Bag b) {
        allowed = b.b("can", false);
        UUID now = b.b("on", false) ? id(b.s("target", "")) : null;
        if (Util.getMillis() - stoppedAt < STALE_MS) now = null;
        // Back in the game before the server got the wish: it must not keep every HUD on somebody else.
        if (!allowed || !unsent && now != null && now.equals(chosen)) {
            chosen = null;
            unsent = false;
        }
        target = now;
        if (b.has("list")) {
            List<UUID> list = new ArrayList<>();
            for (String s : b.strings("list")) if (id(s) instanceof UUID id) list.add(id);
            watchable = List.copyOf(list);
        }
        health = b.json().get("hp") instanceof JsonArray a && a.size() == 3
                ? new CrownState.Vital(a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat(), "", Util.getMillis()) : null;
        sortRow();
    }

    private static UUID id(String s) {
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static void clear() {
        allowed = false;
        target = chosen = null;
        unsent = false;
        watchable = List.of();
        row = List.of();
        health = null;
    }

    /** Somebody who just went out keeps their place in the row until the camera has moved on. */
    private static void sortRow() {
        UUID current = watching();
        List<CrownState.Player> out = new ArrayList<>();
        for (CrownState.Player p : CrownState.players().values()) {
            if (watchable.contains(p.id()) || p.id().equals(current)) out.add(p);
        }
        CrownState.Team mine = CrownState.myTeam();
        int order = CrownConfig.spectateOrder.get();
        if (order == 0 && mine != null) {
            out.sort(Comparator.comparing((CrownState.Player p) -> !p.team().equals(mine.id())));
        } else if (order == 2 && !CrownState.hideScores()) {
            out.sort(Comparator.comparingInt((CrownState.Player p) -> p.teamInfo() == null ? 99 : p.teamInfo().place()));
        }
        row = List.copyOf(out);
    }

    // ---- keys ----

    private static void tick(Minecraft mc) {
        // Presses are always taken, so that one made while you were playing cannot go off later.
        int by = presses(CrownKeys.SPECTATE_NEXT) - presses(CrownKeys.SPECTATE_PREVIOUS);
        boolean free = presses(CrownKeys.SPECTATE_FREE) > 0;
        if (mc.player == null || !allowed) return;
        long now = Util.getMillis();
        if (chosen != null && !unsent && now - chosenAt > TRUST_MS) chosen = null;
        sortRow();
        if (mc.screen == null) {
            if (free && watching() != null) stop();
            else if (by != 0) step(by);
        }
        if (unsent && now - sentAt >= SEND_EVERY_MS) {
            unsent = false;
            sentAt = now;
            if (chosen != null) request(chosen + ";" + word(CrownConfig.spectateOrder.get()));
        }
    }

    private static int presses(KeyMapping key) {
        int n = 0;
        while (key.consumeClick()) n++;
        return n;
    }

    private static void step(int by) {
        List<CrownState.Player> choices = row;
        if (choices.isEmpty()) return;
        UUID current = watching();
        int at = by > 0 ? -1 : 0;
        for (int i = 0; i < choices.size(); i++) if (choices.get(i).id().equals(current)) at = i;
        UUID next = choices.get(Math.floorMod(at + by, choices.size())).id();
        if (next.equals(current) || !standing(next)) return;
        chosen = next;
        chosenAt = Util.getMillis();
        stoppedAt = 0;
        unsent = true;
        Sfx.ui("ui_click");
    }

    private static void stop() {
        chosen = target = null;
        unsent = false;
        stoppedAt = Util.getMillis();
        request("off");
        Sfx.ui("ui_click");
    }

    private static String word(int order) {
        return order == 1 ? "all" : order == 2 ? "place" : "team";
    }

    private static void request(String what) {
        if (!SpectateDemo.answer(what)) PacketHandler.sendC2SPlayBody("spectate;" + what);
    }
}
