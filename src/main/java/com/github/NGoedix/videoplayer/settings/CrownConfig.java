package com.github.NGoedix.videoplayer.settings;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.killfeed.KillFeed;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.util.Util;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Every player preference of CrownCore, saved in {@code config/crown-core.json}. The settings screen is built from
 * {@link #ALL}, so adding an option here is all it takes to make it adjustable. Where a HUD piece sits is not here but
 * in {@code hud.HudLayout}.
 */
public final class CrownConfig {

    public enum Group {
        INTERFACE("Interface", "monitor"), HUD("Game HUD", "target"), KILL_FEED("Kill feed", "swords"),
        SPECTATING("Spectating", "eye"), STREAMING("Streaming", "streamer"), REPLAYS("Replays", "film"), SOUND("Sound", "sound");

        public final String title;
        public final String icon;

        Group(String title, String icon) {
            this.title = title;
            this.icon = icon;
        }
    }

    /** One preference. {@code type} decides the control the settings screen draws. */
    public static final class Option<T> {
        public final String key;
        public final Group group;
        public final String label;
        public final String about;
        public final T fallback;
        /** For numbers. */
        public final double min, max, step;
        /** For choices: the words shown, indexed by the (Integer) value. */
        public final String[] choices;
        /** How a number reads: "%d s", "%d%%"; null for plain. */
        public final String unit;
        private T value;
        private Consumer<T> onChange = v -> {};

        private Option(String key, Group group, String label, String about, T fallback,
                       double min, double max, double step, String unit, String[] choices) {
            this.key = key;
            this.group = group;
            this.label = label;
            this.about = about;
            this.fallback = fallback;
            this.value = fallback;
            this.min = min;
            this.max = max;
            this.step = step;
            this.unit = unit;
            this.choices = choices;
            ALL.add(this);
        }

        public T get() {
            return value;
        }

        /** Sets, applies and saves. */
        public void set(T v) {
            if (v == null || v.equals(value)) return;
            value = v;
            onChange.accept(v);
            save();
        }

        public void reset() {
            set(fallback);
        }

        public boolean isDefault() {
            return fallback.equals(value);
        }

        /** Runs {@code hook} on every change and once at load. */
        public Option<T> onChange(Consumer<T> hook) {
            onChange = hook;
            return this;
        }
    }

    public static final List<Option<?>> ALL = new ArrayList<>();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    /** A slider being dragged changes ten times a second; the file is written once it rests. */
    private static final long WRITE_AFTER_MS = 600;
    private static boolean loading;
    private static long unsavedSince;

    // ---- interface ----
    public static final Option<Boolean> pauseMenu = toggle("pauseMenu", Group.INTERFACE, "Crown pause menu",
            "Standings and Crown's own pages when you press Esc on a Crown server.", true);
    public static final Option<Boolean> tabList = toggle("tabList", Group.INTERFACE, "Crown player list",
            "Holding Tab shows the teams, who is still in and how far apart everyone is.", true);
    public static final Option<Boolean> loadingInfo = toggle("loadingInfo", Group.INTERFACE, "Loading screen details",
            "Your team's place, the map and a tip while a game loads.", true);
    public static final Option<Boolean> recap = toggle("recap", Group.INTERFACE, "Results after each game",
            "How your team moved and what you did, before the hub.", true);
    public static final Option<Boolean> serverMedia = toggle("serverMedia", Group.INTERFACE, "Pictures from the server",
            "Lets the event show images and short animations during reveals.", true);
    public static final Option<Boolean> updateNotice = toggle("updateNotice", Group.INTERFACE, "Tell me about updates",
            "A note on the title screen when a newer CrownCore is out.", true);
    public static final Option<Boolean> reducedMotion = toggle("reducedMotion", Group.INTERFACE, "Reduced motion",
            "Things fade in place instead of sliding, and numbers do not count up.", false);

    // ---- HUD ----
    public static final Option<Boolean> hud = toggle("hud", Group.HUD, "Show the Crown HUD",
            "Everything CrownCore draws while you play.", true);
    public static final Option<Integer> hudScale = number("hudScale", Group.HUD, "HUD size",
            "On top of each piece's own size and Minecraft's GUI scale.", 100, 50, 200, 5, "%d%%");
    public static final Option<Boolean> gameHud = toggle("gameHud", Group.HUD, "Game panel",
            "The panel made for the game you are playing.", true);
    public static final Option<Boolean> teamHud = toggle("teamHud", Group.HUD, "Team panel",
            "Your teammates, their hearts and who is out.", true);
    public static final Option<Integer> teamHudStyle = choice("teamHudStyle", Group.HUD, "Team panel style",
            "A face and hearts for each teammate, or all of them in one short line.", 0, "Faces and hearts", "Compact line");
    public static final Option<Boolean> teamHudMe = toggle("teamHudMe", Group.HUD, "Include me in the team panel",
            "Adds your own face, with a gold edge.", false);
    public static final Option<Boolean> moments = toggle("moments", Group.HUD, "Crown moments",
            "Team wipes, clutches, last one standing.", true);
    public static final Option<Boolean> personalBests = toggle("personalBests", Group.HUD, "Personal bests",
            "Tells you when you beat your own record.", true);
    public static final Option<Boolean> gameFov = toggle("gameFov", Group.HUD, "Field of view per game",
            "Uses the field of view you picked for each game and puts yours back afterwards.", false);

    // ---- kill feed ----
    public static final Option<Integer> killFeedMax = number("killFeedMax", Group.KILL_FEED, "Kills shown",
            "How many stay on screen at once.", 5, 1, 12, 1, null).onChange(v -> KillFeed.maxKills = v);
    public static final Option<Integer> killFeedSeconds = number("killFeedSeconds", Group.KILL_FEED, "Time on screen",
            "Before a kill fades. Zero keeps it until newer ones push it out.", 10, 0, 60, 1, "%d s").onChange(v -> KillFeed.removeSeconds = v);
    public static final Option<Boolean> killFeedReverse = toggle("killFeedReverse", Group.KILL_FEED, "Newest at the bottom",
            "Otherwise the newest kill is on top.", true).onChange(v -> KillFeed.reverseOrder = !v);
    public static final Option<Integer> killFeedSide = choice("killFeedSide", Group.KILL_FEED, "Side of the screen",
            "Kills slide in from this edge.", 0, "Right", "Left").onChange(v -> KillFeed.rightSide = v == 0);
    public static final Option<Integer> killFeedTop = number("killFeedTop", Group.KILL_FEED, "Distance from the top",
            "Move it down if it covers boss bars or the scoreboard.", 20, 0, 600, 2, null).onChange(v -> KillFeed.positionY = v);
    public static final Option<Integer> killFeedMargin = number("killFeedMargin", Group.KILL_FEED, "Distance from the edge",
            "Zero puts it right against the side.", 6, 0, 400, 2, null).onChange(v -> KillFeed.marginX = v);
    public static final Option<Integer> killFeedSize = number("killFeedSize", Group.KILL_FEED, "Kill feed size",
            "On top of Minecraft's GUI scale.", 100, 50, 200, 5, "%d%%").onChange(v -> KillFeed.scale = v / 100f);
    public static final Option<Boolean> killFeedYou = toggle("killFeedYou", Group.KILL_FEED, "Point out your own kills",
            "Adds (YOU) next to your name.", true).onChange(v -> KillFeed.showYouInKill = v);

    // ---- spectating ----
    public static final Option<Boolean> spectatorBar = toggle("spectatorBar", Group.SPECTATING, "Spectator bar",
            "Who you are watching and who is still in, once you are out.", true);
    public static final Option<Integer> spectateOrder = choice("spectateOrder", Group.SPECTATING, "Next player goes to",
            "What the next and previous keys step through.", 0, "Teammates first", "Everyone still in", "Best placed first");

    // ---- streaming ----
    public static final Option<Boolean> streamer = toggle("streamer", Group.STREAMING, "Streamer mode",
            "Hides what you pick below, in everything CrownCore draws.", false);
    public static final Option<Boolean> streamerNames = toggle("streamerNames", Group.STREAMING, "Hide other players' names",
            "Shows their team and a number instead.", false);
    public static final Option<Boolean> streamerScores = toggle("streamerScores", Group.STREAMING, "Hide standings",
            "Places and coins stay covered until the event is over.", false);
    public static final Option<Boolean> streamerServer = toggle("streamerServer", Group.STREAMING, "Hide server details",
            "The address, the version and links.", true);

    // ---- replays ----
    public static final Option<Boolean> recordReplays = toggle("recordReplays", Group.REPLAYS, "Record my games",
            "Keeps a replay of every Crown game you play, on this computer only.", true);
    public static final Option<Integer> replayKeep = number("replayKeep", Group.REPLAYS, "Replays to keep",
            "The oldest one goes when a new one is saved. Starred replays stay.", 30, 5, 200, 5, null);

    // ---- sound ----
    public static final Option<Float> uiVolume = volume("uiVolume", "Menus", "Clicks, toggles and pages.", 0.6f);
    public static final Option<Float> eventVolume = volume("eventVolume", "Event", "Moments, results and countdowns.", 0.8f);

    /** Field of view per game id, 0 = leave alone. */
    public static final java.util.Map<String, Integer> fovByGame = new java.util.TreeMap<>();

    private CrownConfig() {}

    private static Option<Boolean> toggle(String key, Group group, String label, String about, boolean fallback) {
        return new Option<>(key, group, label, about, fallback, 0, 1, 1, null, null);
    }

    private static Option<Integer> number(String key, Group group, String label, String about, int fallback, int min, int max, int step, String unit) {
        return new Option<>(key, group, label, about, fallback, min, max, step, unit, null);
    }

    private static Option<Integer> choice(String key, Group group, String label, String about, int fallback, String... words) {
        return new Option<>(key, group, label, about, fallback, 0, words.length - 1, 1, null, words);
    }

    private static Option<Float> volume(String key, String label, String about, float fallback) {
        return new Option<>(key, Group.SOUND, label, about, fallback, 0, 1, 0.05, "%d%%", null);
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("crown-core.json");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void load() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (unsavedSince != 0 && Util.getMillis() - unsavedSince > WRITE_AFTER_MS) write();
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
            if (unsavedSince != 0) write();
        });
        loading = true;
        try {
            Path f = file();
            if (Files.exists(f)) {
                JsonObject o = GSON.fromJson(Files.readString(f), JsonObject.class);
                if (o != null) {
                    for (Option option : ALL) {
                        JsonElement e = o.get(option.key);
                        if (e == null || !e.isJsonPrimitive()) continue;
                        JsonPrimitive p = e.getAsJsonPrimitive();
                        if (option.fallback instanceof Boolean && p.isBoolean()) option.value = p.getAsBoolean();
                        else if (option.fallback instanceof Integer && p.isNumber())
                            option.value = (int) Math.max(option.min, Math.min(option.max, p.getAsInt()));
                        else if (option.fallback instanceof Float && p.isNumber())
                            option.value = (float) Math.max(option.min, Math.min(option.max, p.getAsFloat()));
                    }
                    if (o.has("fovByGame") && o.get("fovByGame").isJsonObject()) {
                        for (var e : o.getAsJsonObject("fovByGame").entrySet()) {
                            if (e.getValue() instanceof JsonPrimitive p && p.isNumber()) fovByGame.put(e.getKey(), p.getAsInt());
                        }
                    }
                }
            }
        } catch (Exception e) {
            Reference.LOGGER.warn("Could not read crown-core.json, using defaults: " + e);
            ConfigFile.keepBroken(file());
        }
        for (Option option : ALL) option.onChange.accept(option.value);
        loading = false;
    }

    /** Remembers that something changed; the file follows a moment later. */
    public static void save() {
        if (!loading) unsavedSince = Util.getMillis();
    }

    private static void write() {
        unsavedSince = 0;
        JsonObject o = new JsonObject();
        for (Option<?> option : ALL) {
            Object v = option.value;
            if (v instanceof Boolean b) o.addProperty(option.key, b);
            else if (v instanceof Number n) o.addProperty(option.key, n);
        }
        JsonObject fov = new JsonObject();
        fovByGame.forEach(fov::addProperty);
        o.add("fovByGame", fov);
        try {
            ConfigFile.write(file(), GSON.toJson(o));
        } catch (Exception e) {
            Reference.LOGGER.warn("Could not write crown-core.json: " + e);
        }
    }
}
