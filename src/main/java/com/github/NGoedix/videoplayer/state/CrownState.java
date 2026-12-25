package com.github.NGoedix.videoplayer.state;

import com.github.NGoedix.videoplayer.Reference;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The event as the server last described it: its name, the games in their order, the one being played and its clock. Fed
 * by {@code state;<topic>;<json>} bodies on {@code crown:play} from the plugin's event feed. Client thread only.
 */
@Environment(EnvType.CLIENT)
public final class CrownState {

    public enum Phase {
        /** Not told anything (other server, old plugin). */
        NONE, LOBBY, INTRO, DOME, VOTING, COUNTDOWN, LIVE, BREAK, RESULTS, DODGEBOLT, FINISHED;

        /** A game is on the server right now, whatever part of it. */
        public boolean inGame() {
            return this == COUNTDOWN || this == LIVE || this == BREAK || this == RESULTS || this == DODGEBOLT;
        }
    }

    /**
     * @param num    which game of the event this is, 1-based, one more than {@code of} once the last one is over
     * @param played ids of the games so far, the current one last
     * @param places where your team came in each of {@code played}; 0 where that is not known or not told yet
     * @param hold   true while the scores of the final game are being kept secret
     */
    public record Event(String name, Phase phase, String game, int num, int of, double mult, String map,
                        int round, int rounds, List<String> played, List<Integer> places, boolean hold) {
        static final Event NONE = new Event("", Phase.NONE, "", 0, 0, 1, "", 0, 0, List.of(), List.of(), false);

        public Games.Game gameInfo() {
            return Games.of(game);
        }
    }

    /** The round clock. {@link #left()} runs on by itself between updates. */
    public record Timer(long leftMs, boolean running, long at) {
        static final Timer NONE = new Timer(0, false, 0);

        public long left() {
            return Math.max(0, running ? leftMs - (Util.getMillis() - at) : leftMs);
        }

        public boolean shown() {
            return leftMs > 0 || running;
        }
    }

    /** Far more than an event has. The pause menu makes a row of each, so an endless list would stop the game. */
    private static final int MAX_GAMES = 100;

    private static Event event = Event.NONE;
    private static Timer timer = Timer.NONE;
    private static volatile boolean left;
    private static final List<Runnable> CLEANUPS = new ArrayList<>();

    private CrownState() {}

    public static void register() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            left = true;
            client.execute(CrownState::leaveIfLeft);
        });
        // Leaving throws away the tasks still waiting, that one included, and a proxy changes servers without a disconnect.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> leave());
        ClientTickEvents.END_CLIENT_TICK.register(mc -> leaveIfLeft());
    }

    /**
     * Runs on the client thread after leaving a server or being passed on to another one. Use this instead of queueing
     * work in Fabric's DISCONNECT event: Minecraft throws its waiting tasks away when it leaves.
     */
    public static void onLeave(Runnable cleanup) {
        CLEANUPS.add(cleanup);
    }

    public static Event event() {
        return event;
    }

    public static Phase phase() {
        return event.phase();
    }

    /** True once the server has said something about the event. */
    public static boolean known() {
        return event.phase() != Phase.NONE;
    }

    public static Timer timer() {
        return timer;
    }

    /** One {@code state;<topic>;<json>} body. Topics this build does not know are left alone, bad input is logged. */
    public static void receive(String topic, String json) {
        try {
            switch (topic) {
                case "event" -> event = event(JsonParser.parseString(json).getAsJsonObject());
                case "timer" -> timer = timer(JsonParser.parseString(json).getAsJsonObject());
                default -> {}
            }
        } catch (RuntimeException e) {
            Reference.LOGGER.warn("Ignored a bad '" + topic + "' state from the server: " + e);
        }
    }

    private static Event event(JsonObject o) {
        Phase phase;
        try {
            phase = Phase.valueOf(text(o, "phase", "lobby").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            phase = Phase.LOBBY;
        }
        List<String> played = new ArrayList<>();
        List<Integer> places = new ArrayList<>();
        if (o.has("played")) for (JsonElement e : o.getAsJsonArray("played")) if (played.size() < MAX_GAMES) played.add(e.getAsString());
        if (o.has("places")) for (JsonElement e : o.getAsJsonArray("places")) if (places.size() < MAX_GAMES) places.add(e.getAsInt());
        return new Event(text(o, "name", "Crown Championship"), phase, text(o, "game", ""), count(o, "num"), count(o, "of"),
                o.has("mult") ? o.get("mult").getAsDouble() : 1, text(o, "map", ""), count(o, "round"), count(o, "rounds"),
                List.copyOf(played), List.copyOf(places), o.has("hold") && o.get("hold").getAsBoolean());
    }

    private static Timer timer(JsonObject o) {
        return o.has("left") ? new Timer(o.get("left").getAsLong(), !o.has("run") || o.get("run").getAsBoolean(), Util.getMillis()) : Timer.NONE;
    }

    private static String text(JsonObject o, String key, String fallback) {
        return o.has(key) ? o.get(key).getAsString() : fallback;
    }

    private static int count(JsonObject o, String key) {
        return o.has(key) ? Math.clamp(o.get(key).getAsInt(), 0, MAX_GAMES) : 0;
    }

    private static void leaveIfLeft() {
        if (left) leave();
    }

    private static void leave() {
        left = false;
        forget();
        for (Runnable cleanup : CLEANUPS) cleanup.run();
    }

    private static void forget() {
        event = Event.NONE;
        timer = Timer.NONE;
    }
}
