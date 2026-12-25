package com.github.NGoedix.videoplayer.replay.record;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Mark;
import com.github.NGoedix.videoplayer.replay.format.ReplayStore;
import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.CrownState.Phase;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Records every Crown game this client plays, from what the client itself sees, onto this computer only. No chat and no
 * server address are kept. Follows {@link CrownState}'s phases by itself; {@link #start} and {@link #stop} do it by hand.
 * All methods belong to the client thread.
 */
public final class Recorder {

    /** Chunks around the player that are copied as the arena. */
    public static int radius = 9;
    /** Memory the arena may take while recording; the file is far smaller. */
    public static long maxArenaBytes = 256L << 20;

    /** Kept running this long after a game, for the last fall and the final coins. */
    private static final int TAIL = 40;
    /** Shorter ones are a game that was called off, not a replay. */
    private static final int SHORTEST = 100;
    /** Two hours; a recording somebody forgot about. */
    private static final int LONGEST = 144_000;

    private static final List<Consumer<Path>> SAVED = new CopyOnWriteArrayList<>();
    private static Recording current;
    /** The game that should be recorded as soon as there is a world to record; null for none. */
    private static String wanted;
    private static int tail = -1;
    private static CompletableFuture<Path> saving = CompletableFuture.completedFuture(null);

    private Recorder() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(Recorder::tick);
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
            if (current != null) current.chunk(level, chunk.getPos());
        });
        CrownState.onLeave(Recorder::left);
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            left();
            try {
                saving.get(15, TimeUnit.SECONDS);
            } catch (Exception e) {
                Reference.LOGGER.warn("The last replay was not saved in time: " + e);
            }
        });
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onEvent(CrownState.Event was, CrownState.Event now) {
                follow(was, now);
            }

            @Override
            public void onPlayers(Map<UUID, CrownState.Player> was, Map<UUID, CrownState.Player> now) {
                if (current != null) current.players(was, now);
            }

            @Override
            public void onShot(String topic, JsonObject data) {
                if (current != null) shot(topic, new GameData.Bag(data));
            }

            @Override
            public void onClear() {
                wanted = null;
                if (current != null && !current.manual) stop();
            }
        });
    }

    // ---- by hand ----

    public static boolean recording() {
        return current != null;
    }

    /** Length so far. */
    public static int seconds() {
        return current == null ? 0 : current.ticks() / 20;
    }

    /** Starts now, whatever the server is doing; needs a world. {@code gameId} may be "" outside a game. A running recording is saved first. */
    public static void start(String gameId) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        if (current != null) stop();
        begin(mc, gameId == null ? "" : gameId, true);
        current.mark(Mark.START, -1, -1, "");
    }

    /**
     * Ends the recording and saves it in the background. Completes with the file, or with null when there was nothing
     * to save, off the client thread.
     */
    public static CompletableFuture<Path> stop() {
        Recording done = current;
        current = null;
        tail = -1;
        wanted = null;
        if (done == null) return CompletableFuture.completedFuture(null);
        if (!done.manual && done.ticks() < SHORTEST || done.ticks() == 0) {
            done.discard();
            return CompletableFuture.completedFuture(null);
        }
        done.describe();
        CompletableFuture<Path> file = done.finish().thenCompose(r -> ReplayStore.save(r, CrownConfig.replayKeep.get()));
        saving = file;
        file.whenComplete((path, error) -> {
            if (error != null) Reference.LOGGER.error("Could not save the replay", error);
            else Minecraft.getInstance().execute(() -> SAVED.forEach(s -> s.accept(path)));
        });
        return file;
    }

    /** Runs on the client thread after each replay is on disk. */
    public static void onSaved(Consumer<Path> listener) {
        SAVED.add(listener);
    }

    // ---- hooks ----

    /** From {@code ClientLevelBlockMixin}, for every block that changed. */
    public static void onBlock(ClientLevel level, BlockPos pos, BlockState was, BlockState now) {
        if (current != null && level == Minecraft.getInstance().level && !ReplayPlayer.staging()) current.block(level, pos, was, now);
    }

    // ---- by itself ----

    private static boolean starts(Phase p) {
        return p == Phase.COUNTDOWN || p == Phase.LIVE || p == Phase.DODGEBOLT;
    }

    /** The finale has no game id of its own on some servers. */
    static String gameOf(CrownState.Event e) {
        return e.game().isEmpty() && e.phase() == Phase.DODGEBOLT ? "db" : e.game();
    }

    private static void follow(CrownState.Event was, CrownState.Event now) {
        String game = gameOf(now);
        boolean playing = !game.isEmpty() && (starts(now.phase()) || now.phase() == Phase.BREAK);
        if (current != null && current.manual) {
            events(was, now);
            return;
        }
        if (current != null && (!playing || !current.game.equals(game))) {
            if (now.phase() == Phase.RESULTS && current.game.equals(game)) {
                if (tail < 0) tail = TAIL;
            } else {
                stop();
            }
        } else if (current != null) {
            tail = -1;
        }
        // A finished countdown does not bring back a recording the player stopped by hand.
        if (current == null && playing && starts(now.phase()) && (!game.equals(gameOf(was)) || !starts(was.phase()) && was.phase() != Phase.BREAK)) {
            wanted = game;
        }
        if (!playing) wanted = null;
        if (current != null) events(was, now);
    }

    private static void events(CrownState.Event was, CrownState.Event now) {
        if (now.phase() != was.phase() && (now.phase() == Phase.LIVE || now.phase() == Phase.DODGEBOLT)) begun();
        if (now.round() != was.round() && now.round() > 0) current.mark(Mark.ROUND, -1, -1, "Round " + now.round());
    }

    private static void begun() {
        if (!current.live && !current.manual) current.mark(Mark.START, -1, -1, "");
        current.live = true;
    }

    private static void shot(String topic, GameData.Bag data) {
        if (topic.equals("moment")) {
            UUID player = null;
            try {
                player = UUID.fromString(data.s("player", ""));
            } catch (IllegalArgumentException e) {
                // A moment about a whole team names nobody.
            }
            String text = data.s("text", "");
            if (text.isEmpty()) text = switch (data.s("type", "")) {
                case "team_wipe" -> "Team wipe";
                case "last_standing" -> "Last one standing";
                case "clutch" -> "Clutch";
                case "flawless" -> "Flawless";
                case "overtake" -> "Overtake";
                case "personal_best" -> "Personal best";
                case "round_win" -> "Round won";
                default -> "Moment";
            };
            current.moment(player, text);
        } else if (topic.equals("recap") && data.s("game", "").equals(current.game) && data.i("place", 0) > 0) {
            current.place(data.i("place", 0));
        }
    }

    private static void begin(Minecraft mc, String game, boolean manual) {
        current = new Recording(mc, game, manual, radius, maxArenaBytes);
        wanted = null;
        tail = -1;
    }

    private static void left() {
        wanted = null;
        stop();
    }

    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        try {
            if (current == null) {
                if (wanted == null || !CrownConfig.recordReplays.get() || Demo.active() || ReplayPlayer.active()) return;
                begin(mc, wanted, false);
                if (CrownState.phase() == Phase.LIVE || CrownState.phase() == Phase.DODGEBOLT) begun();
            } else if (!current.manual && !current.live && !current.in(mc.level)) {
                // The countdown began in another world; the game is in this one.
                String game = current.game;
                current.discard();
                begin(mc, game, false);
            }
            current.tick(mc);
            if (tail > 0) tail--;
            if (tail == 0 || current.ticks() >= LONGEST) stop();
        } catch (RuntimeException e) {
            // A replay is never worth a crash in the middle of an event.
            Reference.LOGGER.error("Recording stopped after an error", e);
            if (current != null) current.discard();
            current = null;
            wanted = null;
        }
    }
}
