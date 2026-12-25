package com.github.NGoedix.videoplayer.ready;

import com.github.NGoedix.videoplayer.client.Pages;
import com.github.NGoedix.videoplayer.ready.Check.Fix;
import com.github.NGoedix.videoplayer.ready.Check.Level;
import com.github.NGoedix.videoplayer.ready.Check.Station;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;

/**
 * The rules: each method turns plain facts into a verdict and says what to do about it. Kept apart from where the facts
 * come from, so the demo scenes show the real wording.
 */
final class Checks {

    static final String COVERED = "Covered";
    /** From here a hit or a jump arrives noticeably late. */
    static final int SLOW_PING = 180;

    private static final int LOW_FPS = 45;
    private static final int SMALL_DISTANCE = 8;
    private static final long MIN_MEMORY_MB = 1900;
    private static final long GB = 1L << 30;
    private static final int MOST_COVERS = 3, MOST_KEYS = 3;

    /** Two things on one key. */
    record Clash(String key, String ours, String other) {}

    private Checks() {}

    // ---- what the event needs ----

    /** @param need the oldest version the server takes, "" when it does not say */
    static Check version(String have, String need, String url) {
        String shown = StreamerMode.server() ? "Installed" : have;
        if (need.isEmpty() || !older(have, need)) {
            return Check.ok(Station.VERSION, shown, (StreamerMode.server() ? "Your CrownCore" : "CrownCore " + have) + (need.isEmpty() ? " is running." : " is new enough for this event."));
        }
        return Check.trouble(Station.VERSION, shown, List.of(new Fix(Level.FIX, "Your CrownCore is too old",
                (StreamerMode.server() ? "The event needs a newer one" : "You have " + have + ", the event needs " + need) + ". Swap the file in your mods folder and restart.",
                "Get the update", "link", screen -> ConfirmLinkScreen.confirmLinkNow(screen, url, false))));
    }

    /** @param onCrown on a Crown server; elsewhere there is no event pack to have */
    static Check pack(PackCheck.Result pack, boolean onCrown) {
        if (pack.state() == PackCheck.State.LOADED) return covers(pack.covers());
        if (!onCrown) return Check.skip(Station.PACK, "Not here", "The event's pack comes with the event's server.");
        if (pack.state() == PackCheck.State.LOADING) return Check.skip(Station.PACK, "Loading", "The event's pack is still on its way.");
        String why = switch (pack.state()) {
            case NOT_DOWNLOADED -> "The download did not finish. Join again to give it another try.";
            case NOT_LOADED -> "Minecraft could not load it. Turn off your other packs, then join again.";
            default -> "You miss icons, titles and sounds. Join again to download it.";
        };
        return Check.trouble(Station.PACK, "Missing", List.of(new Fix(Level.FIX, "The event's pack is not loaded", why,
                "Join again", "exit", Checks::rejoin)));
    }

    private static Check covers(List<PackCheck.Cover> covers) {
        if (covers.isEmpty()) return Check.ok(Station.PACK, "Loaded", "The event's pack is loaded and nothing covers it.");
        List<Fix> fixes = new ArrayList<>();
        for (PackCheck.Cover c : covers.subList(0, Math.min(MOST_COVERS, covers.size()))) {
            fixes.add(new Fix(c.area().serious() ? Level.FIX : Level.NOTE, c.pack() + " covers the event's pack",
                    c.area().effect + " Turn it off for today.", "Open packs", "pack", Checks::packs));
        }
        return Check.trouble(Station.PACK, COVERED, fixes);
    }

    /** @param items null when the server has not looked yet */
    static Check mods(List<Flagged> items) {
        if (items == null) return Check.skip(Station.MODS, "Waiting", "The server has not looked at your mods yet.");
        if (items.isEmpty()) return Check.ok(Station.MODS, "Allowed", "The event is fine with all of your mods.");
        List<Fix> fixes = new ArrayList<>();
        for (Flagged f : items) fixes.add(flagged(f));
        return Check.trouble(Station.MODS, items.size() == 1 ? "1 issue" : items.size() + " issues", fixes);
    }

    private static Fix flagged(Flagged f) {
        String name = f.name().isEmpty() ? "Something in your game" : f.name();
        return switch (f.action()) {
            case "remove" -> new Fix(Level.FIX, name + " is not allowed",
                    f.reason() + " Take it out of your mods folder and restart.", "Open mods folder", "chest", s -> modsFolder());
            case "info" -> Fix.byHand(Level.NOTE, name + " is on the staff's list", f.reason());
            default -> Fix.byHand(Level.NOTE, name + " needs a word with the staff",
                    f.reason() + " Talk to them before the first game.");
        };
    }

    // ---- what makes it nicer ----

    static Check screen(boolean shaders, boolean exordium) {
        List<Fix> fixes = new ArrayList<>();
        if (shaders) {
            fixes.add(new Fix(Level.NOTE, "A shader pack is on",
                    "It replaces the event's own effects, so some of them will not show.", "Turn shaders off", "eye_off",
                    s -> Shaders.turnOff()));
        }
        if (exordium) {
            fixes.add(Fix.byHand(Level.NOTE, "Exordium slows the HUD down",
                    "It draws the HUD less often to save time, so timers and panels will stutter."));
        }
        return fixes.isEmpty() ? Check.ok(Station.SCREEN, "Clear", "Nothing gets in the way of the event's HUD.")
                : Check.trouble(Station.SCREEN, shaders ? "Shaders" : "Slow HUD", fixes);
    }

    /**
     * @param fps       average while playing, 0 when not known yet
     * @param distance  render distance in chunks
     * @param memoryMb  the most memory Minecraft may take
     */
    static Check speed(int fps, int distance, long memoryMb) {
        List<Fix> fixes = new ArrayList<>();
        if (fps > 0 && fps < LOW_FPS) {
            String title = "The game runs at " + fps + " frames a second";
            fixes.add(distance > SMALL_DISTANCE
                    ? new Fix(Level.NOTE, title, "You see " + distance + " chunks far. " + SMALL_DISTANCE + " is enough for every arena.",
                            "See " + SMALL_DISTANCE + " chunks", "fov", s -> nearer())
                    : new Fix(Level.NOTE, title, "Lower the graphics or close other programs.", "Video settings", "monitor",
                            s -> Minecraft.getInstance().setScreen(new VideoSettingsScreen(s, Minecraft.getInstance(), Minecraft.getInstance().options))));
        }
        if (memoryMb < MIN_MEMORY_MB) {
            fixes.add(Fix.byHand(Level.NOTE, "Minecraft has little memory",
                    "It may use " + Math.max(1, Math.round(memoryMb / 100f)) / 10f + " GB. Give it 4 GB in your launcher to avoid freezes."));
        }
        String value = fps > 0 ? fps + " fps" : "Fine";
        return fixes.isEmpty() ? Check.ok(Station.SPEED, value, "The game runs well on this computer.")
                : Check.trouble(Station.SPEED, fps > 0 && fps < LOW_FPS ? value : "Memory", fixes);
    }

    static Check connection(int ping) {
        if (ping <= 0) return Check.skip(Station.CONNECTION, "Waiting", "The server has not measured your connection yet.");
        if (ping < SLOW_PING) return Check.ok(Station.CONNECTION, ping + " ms", "The server answers in " + ping + " milliseconds.");
        return Check.trouble(Station.CONNECTION, ping + " ms", List.of(Fix.byHand(Level.NOTE, "Your connection is slow",
                "The server answers after " + ping + " milliseconds. Use a cable, or stop downloads.")));
    }

    static Check keys(List<Clash> clashes) {
        if (clashes.isEmpty()) return Check.ok(Station.KEYS, "All set", "None of CrownCore's keys do two things at once.");
        List<Fix> fixes = new ArrayList<>();
        for (Clash c : clashes.subList(0, Math.min(MOST_KEYS, clashes.size()))) {
            fixes.add(new Fix(Level.NOTE, c.key() + " does two things",
                    "It is set to \"" + c.ours() + "\" and to \"" + c.other() + "\".", "Change keys", "gear",
                    s -> Minecraft.getInstance().setScreen(new KeyBindsScreen(s, Minecraft.getInstance().options))));
        }
        return Check.trouble(Station.KEYS, clashes.size() == 1 ? "1 clash" : clashes.size() + " clashes", fixes);
    }

    /** @param free bytes left on the drive, negative when unknown */
    static Check replays(boolean recording, long free) {
        if (!recording) return Check.ok(Station.REPLAYS, "Off", "Your games are not being recorded.");
        if (free < 0) return Check.skip(Station.REPLAYS, "Unknown", "Could not tell how much room is left for replays.");
        String room = free >= 10 * GB ? free / GB + " GB" : Math.round(free * 10d / GB) / 10d + " GB";
        if (free >= GB) return Check.ok(Station.REPLAYS, room, "There is room to record every game.");
        return Check.trouble(Station.REPLAYS, room, List.of(new Fix(Level.NOTE, "Your drive is almost full",
                "Only " + room + " is left, so today's replays may not be saved.", "Open replays", "film", s -> Pages.open("replays"))));
    }

    // ---- what the buttons do ----

    private static void packs(Screen back) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new PackSelectionScreen(mc.getResourcePackRepository(), repository -> {
            mc.options.updateResourcePacks(repository);
            mc.setScreen(back);
        }, mc.getResourcePackDirectory(), Component.translatable("resourcePack.title")));
    }

    private static void rejoin(Screen back) {
        Minecraft mc = Minecraft.getInstance();
        ServerData server = mc.getCurrentServer();
        if (server == null) return;
        mc.disconnectFromWorld(Component.literal("Joining again"));
        ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(server.ip), server, false, null);
    }

    private static void modsFolder() {
        Util.getPlatform().openPath(FabricLoader.getInstance().getGameDir().resolve("mods"));
    }

    private static void nearer() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.renderDistance().set(SMALL_DISTANCE);
        mc.options.save();
    }

    /** Like the plugin, ignores what follows a dash: 2.0.0-beta may join where 2.0.0 is asked for. */
    private static boolean older(String have, String need) {
        try {
            return Version.parse(have.split("[-+]", 2)[0]).compareTo(Version.parse(need.split("[-+]", 2)[0])) < 0;
        } catch (VersionParsingException e) {
            return false;
        }
    }
}
