package com.github.NGoedix.videoplayer.ready;

import com.github.NGoedix.videoplayer.client.CrownServer;
import com.github.NGoedix.videoplayer.client.Pages;
import com.github.NGoedix.videoplayer.hud.Notices;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.network.PacketHandler;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.update.CrownUpdateGate;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Util;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Is this game ready for the event? Gathers the facts, keeps the last {@link Report}, and answers the staff's
 * {@code /crown ready} with {@code ready;<yes|no>;<json>} once and again whenever the answer changes.
 * Looks only at this game's own process and at how much room its drive has.
 */
public final class ReadyCheck {

    private static final String OUR_KEYS = "key.crown.";
    private static final String DOWNLOAD = "https://modrinth.com/mod/crown-core";
    /** Between two looks while the staff is waiting for this player. */
    private static final int WATCH_TICKS = 100;
    private static final int FPS_SAMPLES = 15;

    private static Report report;
    private static boolean running;
    /** Counts resource reloads, so a pack verdict from before one is thrown away. */
    private static int packAge;
    private static PackCheck.Result pack;

    private static List<Flagged> flagged;
    private static String need = "", url = DOWNLOAD;
    private static boolean asked, loud;
    private static String sent = "";
    private static final Map<UUID, Boolean> TEAM = new HashMap<>();

    private static final int[] FPS = new int[FPS_SAMPLES];
    private static int fpsCount;
    private static int ticks;

    private ReadyCheck() {}

    public static void register() {
        Pages.add("ready", "Ready for the event?", "Pack, mods and settings at a glance", "ready_check", true, parent -> new ReadyScreen(parent, null));
        ReadyDemo.register();
        ClientTickEvents.END_CLIENT_TICK.register(ReadyCheck::tick);
        CrownState.onLeave(ReadyCheck::forget);
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onShot(String topic, JsonObject data) {
                if (topic.equals("ready")) onReady(new GameData.Bag(data));
                else if (topic.equals("flagged")) onFlagged(new GameData.Bag(data));
            }
        });
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override
            public Identifier getFabricId() {
                return Draw.id("ready_check");
            }

            @Override
            public void onResourceManagerReload(ResourceManager manager) {
                packAge++;
                pack = null;
            }
        });
    }

    /** The last result, null before the first. */
    static Report report() {
        return report;
    }

    /** Who of the team has answered the staff, and with what. Empty while nobody asked. */
    static Map<UUID, Boolean> team() {
        return TEAM;
    }

    private static void forget() {
        report = null;
        flagged = null;
        need = "";
        url = DOWNLOAD;
        asked = loud = false;
        sent = "";
        fpsCount = 0;
        TEAM.clear();
    }

    // ---- the server's side ----

    private static void onReady(GameData.Bag shot) {
        switch (shot.s("a", "")) {
            case "check" -> {
                need = shot.s("need", "").trim();
                String link = shot.s("url", "");
                url = link.startsWith("https://") ? link : DOWNLOAD;
                asked = true;
                loud |= !shot.b("silent", false);
                sent = "";
                refresh();
            }
            case "team" -> {
                TEAM.clear();
                GameData.Bag members = shot.bag("t");
                for (String id : members.json().keySet()) TEAM.put(UUID.fromString(id), members.b(id, false));
            }
            case "stop" -> {
                asked = loud = false;
                TEAM.clear();
            }
            default -> {}
        }
    }

    private static void onFlagged(GameData.Bag shot) {
        List<Flagged> was = flagged;
        flagged = Flagged.read(shot);
        boolean news = !flagged.equals(was) && flagged.stream().anyMatch(f -> f.action().equals("remove"));
        if (news && !(Minecraft.getInstance().screen instanceof ReadyScreen)) {
            Notices.push("warning", "One of your mods is not allowed", "Open the ready check in the pause menu.");
        }
        refresh();
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null) return;
        ticks++;
        if (ticks % 20 == 0 && mc.screen == null && mc.isWindowActive() && mc.getOverlay() == null) {
            FPS[fpsCount++ % FPS_SAMPLES] = mc.getFps();
        }
        if (asked && ticks % WATCH_TICKS == 0) refresh();
    }

    /** Tells the staff, and the player if the staff wanted that. */
    private static void answer(Minecraft mc) {
        if (!asked || mc.getOverlay() != null || report.waiting()) return;
        String body = "ready;" + (report.ready() ? "yes" : "no") + ";" + report.facts();
        if (!body.equals(sent)) {
            sent = body;
            PacketHandler.sendC2SPlayBody(body);
        }
        if (!loud) return;
        loud = false;
        int fixes = report.count(Check.Level.FIX);
        if (fixes == 0) Notices.push("check", "You're ready", "Nothing to fix before the event.");
        else if (mc.screen == null && !CrownState.phase().inGame()) Pages.open("ready");
        else Notices.push("warning", Type.count(fixes, "thing", "things") + " to fix", "Open the ready check in the pause menu.");
    }

    // ---- gathering ----

    /** Looks again; the result is there a moment later. */
    static void refresh() {
        if (running) return;
        running = true;
        Minecraft mc = Minecraft.getInstance();
        ResourceManager manager = mc.getResourceManager();
        PackCheck.Result known = pack;
        int age = packAge;
        CompletableFuture.supplyAsync(() -> new Slow(known != null ? known : PackCheck.run(manager), room(mc.gameDirectory)), Util.ioPool())
                .whenCompleteAsync((slow, error) -> {
                    running = false;
                    if (slow == null) return;
                    if (age == packAge && slow.pack.state() == PackCheck.State.LOADED) pack = slow.pack;
                    report = look(mc, slow);
                    answer(mc);
                }, mc);
    }

    /** What takes a moment to find out. */
    private record Slow(PackCheck.Result pack, long room) {}

    private static long room(File folder) {
        long free = folder.getUsableSpace();
        return free > 0 ? free : -1;
    }

    private static Report look(Minecraft mc, Slow slow) {
        CrownUpdateGate.Requirement listed = need.isEmpty() ? CrownUpdateGate.requirement(mc.getCurrentServer()) : null;
        int ping = ping(mc);
        FabricLoader loader = FabricLoader.getInstance();
        return new Report(List.of(
                Checks.version(CrownUpdateGate.ownVersion(), listed != null ? listed.version() : need, listed != null ? listed.url() : url),
                Checks.pack(slow.pack, CrownServer.isPresent()),
                Checks.mods(flagged),
                Checks.screen(Shaders.on(), loader.isModLoaded("exordium")),
                Checks.speed(fps(), mc.options.renderDistance().get(), Runtime.getRuntime().maxMemory() >> 20),
                Checks.connection(ping),
                Checks.keys(clashes(mc)),
                Checks.replays(CrownConfig.recordReplays.get(), slow.room)), ping);
    }

    private static int ping(Minecraft mc) {
        PlayerInfo me = mc.getConnection() == null || mc.player == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
        return me == null ? 0 : me.getLatency();
    }

    /** The average of the last seconds spent playing: menus and the desktop would only blur it. */
    private static int fps() {
        int n = Math.min(fpsCount, FPS_SAMPLES);
        if (n < 5) return 0;
        int sum = 0;
        for (int i = 0; i < n; i++) sum += FPS[i];
        return sum / n;
    }

    private static List<Checks.Clash> clashes(Minecraft mc) {
        List<Checks.Clash> out = new ArrayList<>();
        for (KeyMapping ours : mc.options.keyMappings) {
            if (!ours.getName().startsWith(OUR_KEYS) || ours.isUnbound()) continue;
            for (KeyMapping other : mc.options.keyMappings) {
                if (other == ours || !ours.same(other)) continue;
                boolean twice = other.getName().startsWith(OUR_KEYS) && other.getName().compareTo(ours.getName()) < 0;
                if (!twice) out.add(new Checks.Clash(ours.getTranslatedKeyMessage().getString(), name(ours), name(other)));
            }
        }
        return out;
    }

    private static String name(KeyMapping key) {
        return Component.translatable(key.getName()).getString();
    }
}
