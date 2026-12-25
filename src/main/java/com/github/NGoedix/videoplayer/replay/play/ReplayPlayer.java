package com.github.NGoedix.videoplayer.replay.play;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.hud.Notices;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.replay.format.EntityTrack;
import com.github.NGoedix.videoplayer.replay.format.Replay;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Actor;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.CrownState.Phase;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

/**
 * Plays a recorded game. {@link #open} builds a private world for it (see {@link Theatre}), {@link #openHere} plays it
 * in the level the player is in. The state of any moment is worked out from the recording alone, so jumping anywhere
 * costs the same as playing on. Client thread only, except where noted.
 */
public final class ReplayPlayer {

    public static final float MIN_SPEED = 0.1f, MAX_SPEED = 8f;

    private static final int GHOST_IDS = -1_000_000, PROP_IDS = -2_000_000;
    /** How long a frame may spend taking in chunks while loading. */
    private static final long LOAD_NANOS = 14_000_000;
    private static final Set<KeyMapping.Category> IDLE_KEYS = Set.of(KeyMapping.Category.INVENTORY, KeyMapping.Category.GAMEPLAY,
            KeyMapping.Category.MULTIPLAYER, KeyMapping.Category.MISC, KeyMapping.Category.CREATIVE, KeyMapping.Category.SPECTATOR);

    private static ReplayPlayer current;
    private static Opening opening;

    private final Replay replay;
    private final Stage stage;
    private final List<Ghost> ghosts = new ArrayList<>();
    private final List<Prop> props = new ArrayList<>();
    private final Camera camera;
    private final int lastTick;
    private final CameraType cameraTypeBefore;
    private final float viewerYaw, viewerPitch;

    private double tick;
    private int shownTick = -1;
    private boolean playing, jumped = true;
    private float speed = 1;
    private long lastFrame = System.nanoTime();

    // ---- opening -----------------------------------------------------------------------------------------------

    /** A replay on its way to the screen. A newer one, or {@link #cancel}, makes it stop at its next step. */
    private static final class Opening {
        final CompletableFuture<Void> done = new CompletableFuture<>();
        final Screen from = Minecraft.getInstance().screen;
        volatile float progress;
        volatile String text = "Opening the replay";
        Replay replay;
        Theatre theatre;
        Deque<ClientboundLevelChunkWithLightPacket> chunks;
        int chunkCount;
    }

    /** Adds the demo scenes. */
    public static void register() {
        Scenes.add("replay.sample", "Replay in its own world", () -> {
            Minecraft mc = Minecraft.getInstance();
            // A demo must never throw anybody off a server: real replays ask first, see LeaveToWatch.
            if (mc.level != null && !mc.hasSingleplayerServer()) {
                Notices.push("warning", "Not while on a server", "Try /crowncore demo replay.here");
                return;
            }
            openAnywhere(SampleReplay::create);
        });
        Scenes.add("replay.here", "Replay in this world", () -> {
            LocalPlayer viewer = Minecraft.getInstance().player;
            openHere(SampleReplay.create(viewer.getBlockX(), viewer.getBlockY() + 12, viewer.getBlockZ()));
        });
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onEvent(CrownState.Event was, CrownState.Event now) {
                // Nobody misses the start of a game because they were watching the last one.
                boolean begins = now.phase() == Phase.COUNTDOWN || now.phase() == Phase.LIVE || now.phase() == Phase.DODGEBOLT;
                if (begins && was.phase() != now.phase() && active() && current.stage instanceof HereStage) current.close();
            }
        });
    }

    /**
     * Opens a file in its own world and starts playing. Completes when the first picture is up; fails with a message
     * fit for the player. Not possible while in a world: leave it first, or use {@link #leaveAndOpen}.
     */
    public static CompletableFuture<Void> open(Path file) {
        return open(() -> Replay.read(file));
    }

    /** For a replay that is already in memory. */
    public static CompletableFuture<Void> open(Replay replay) {
        return open(() -> replay);
    }

    /** Leaves the current world or server, if any, then opens the file. */
    public static CompletableFuture<Void> leaveAndOpen(Path file) {
        return openAnywhere(() -> Replay.read(file));
    }

    private static CompletableFuture<Void> openAnywhere(Callable<Replay> loader) {
        Minecraft mc = Minecraft.getInstance();
        if (active()) current.close();
        if (mc.level != null) mc.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
        return open(loader);
    }

    private static CompletableFuture<Void> open(Callable<Replay> loader) {
        Minecraft mc = Minecraft.getInstance();
        cancel();
        if (active()) current.close();
        if (mc.level != null) return CompletableFuture.failedFuture(new IllegalStateException("Leave the server first to watch this replay."));
        Opening o = opening = new Opening();
        mc.setScreen(new ReplayLoadingScreen());
        Executor worker = r -> {
            Thread thread = new Thread(r, "Crown replay loader");
            thread.setDaemon(true);
            thread.start();
        };
        CompletableFuture.supplyAsync(() -> {
            try {
                o.replay = check(loader.call());
            } catch (Exception e) {
                throw e instanceof RuntimeException r ? r : new IllegalStateException(e.getMessage(), e);
            }
            step(o, 0.2f, "Setting up the arena");
            return Theatre.loadData();
        }, worker).thenApplyAsync(data -> {
            step(o, 0.4f, "Setting up the arena");
            o.theatre = Theatre.enter(data, o.replay, o.from == null ? new TitleScreen() : o.from);
            mc.setScreen(new ReplayLoadingScreen());
            return o.theatre;
        }, mc).thenApplyAsync(theatre -> theatre.buildChunks(o.replay, p -> step(o, 0.4f + (float) p * 0.4f, "Setting up the arena")),
                worker).whenCompleteAsync((chunks, error) -> {
            if (error != null) {
                fail(o, error);
            } else if (opening == o) {
                o.chunkCount = Math.max(1, chunks.size());
                o.chunks = chunks;
            }
        }, mc);
        return o.done;
    }

    private static Replay check(Replay replay) {
        if (replay.header.ticks < 2) throw new IllegalStateException("This replay is empty.");
        return replay;
    }

    /** Any thread. Ends the loading chain when somebody has closed it. */
    private static void step(Opening o, float progress, String text) {
        if (opening != o) throw new CancellationException();
        o.progress = progress;
        o.text = text;
    }

    private static void fail(Opening o, Throwable error) {
        Throwable cause = error instanceof CompletionException && error.getCause() != null ? error.getCause() : error;
        if (!(cause instanceof CancellationException)) Reference.LOGGER.warn("Could not open a replay", cause);
        if (opening == o) {
            opening = null;
            leave(o);
        }
        o.done.completeExceptionally(cause);
    }

    private static void leave(Opening o) {
        Minecraft mc = Minecraft.getInstance();
        if (o.theatre != null) o.theatre.close();
        else if (mc.screen instanceof ReplayLoadingScreen) mc.setScreen(o.from);
    }

    /** Stops loading and goes back to where {@link #open} was called from. */
    public static void cancel() {
        Opening o = opening;
        if (o == null) return;
        opening = null;
        leave(o);
        o.done.cancel(false);
    }

    /** True from {@link #open} until the replay plays or has failed. */
    public static boolean opening() {
        return opening != null;
    }

    /** 0..1; 1 when nothing is loading. */
    public static float loading() {
        Opening o = opening;
        return o == null ? 1 : o.progress;
    }

    /** What is being done right now, "" when nothing is loading. */
    public static String loadingText() {
        Opening o = opening;
        return o == null ? "" : o.text;
    }

    /** Whether the player stands in the world the replay was recorded in, so that it can be played in place. */
    public static boolean canPlayHere(ReplayHeader header) {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && !active() && header.dimension.equals(level.dimension().identifier().toString())
                && level.hasChunkAt(BlockPos.containing(header.originX, header.originY, header.originZ));
    }

    /**
     * Plays a loaded replay in the current level. The recorded blocks are laid over the real ones on this client only
     * and taken away again by {@link #close}. The player keeps standing where they are, as far as the server can tell.
     */
    public static void openHere(Replay replay) {
        Minecraft mc = Minecraft.getInstance();
        cancel();
        if (active()) current.close();
        if (mc.level == null) throw new IllegalStateException("Join a world first.");
        HereStage stage = new HereStage(mc.level);
        check(replay).snapshot.forEachSection(s -> {
            if (!mc.level.hasChunk(s.x, s.z) || s.y < mc.level.getMinSectionY() || s.y > mc.level.getMaxSectionY()) return;
            // Straight from the section: millions of blocks are compared here, and most of them are air above air.
            LevelChunkSection real = mc.level.getChunk(s.x, s.z).getSection(mc.level.getSectionIndexFromSectionY(s.y));
            if (s.onlyAir() && real.hasOnlyAir()) return;
            for (int i = 0; i < 4096; i++) {
                int x = i & 15, y = i >> 8, z = i >> 4 & 15;
                BlockState state = s.get(x, y, z);
                if (real.getBlockState(x, y, z) != state) stage.setBlock(new BlockPos((s.x << 4) + x, (s.y << 4) + y, (s.z << 4) + z), state);
            }
        });
        start(replay, stage);
    }

    private static void start(Replay replay, Stage stage) {
        current = new ReplayPlayer(replay, stage);
        current.enter();
    }

    // ---- the running replay ------------------------------------------------------------------------------------

    private ReplayPlayer(Replay replay, Stage stage) {
        Minecraft mc = Minecraft.getInstance();
        this.replay = replay;
        this.stage = stage;
        lastTick = replay.header.ticks - 1;
        cameraTypeBefore = mc.options.getCameraType();
        viewerYaw = mc.player.getYRot();
        viewerPitch = mc.player.getXRot();
        camera = new Camera(this, new Lens(stage.level()));
    }

    private void enter() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = stage.level();
        ReplayHeader h = replay.header;
        for (int i = 0; i < h.actors.size(); i++) {
            Ghost ghost = new Ghost(level, h.actors.get(i), replay.tracks.get(i), GHOST_IDS - i);
            ghosts.add(ghost);
            level.addEntity(ghost);
        }
        for (EntityTrack track : replay.entities) props.add(new Prop(track, PROP_IDS - props.size()));
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        camera.moveTo(h.originX, h.originY + 8, h.originZ, 0, 30);
        show(0, 1);
        Actor self = h.self == null ? null : h.actor(h.self);
        if (self != null && alive(self.index())) camera.follow(self.index());
        else if (ghosts.stream().anyMatch(g -> g.aliveAt(0))) camera.next();
        camera.frame(0);
        mc.setCameraEntity(camera.lens());
        lastFrame = System.nanoTime();
        playing = true;
    }

    /** Ends the replay: back to the screen it was opened from, or the untouched level when it was played in place. */
    public void close() {
        if (current != this) return;
        current = null;
        leaveLevel();
        stage.close();
    }

    private void leaveLevel() {
        Minecraft mc = Minecraft.getInstance();
        props.forEach(Prop::remove);
        for (Ghost ghost : ghosts) ghost.discard();
        mc.options.setCameraType(cameraTypeBefore);
        LocalPlayer viewer = mc.player;
        if (viewer == null || mc.level != stage.level()) return;
        viewer.setYRot(viewerYaw);
        viewer.setXRot(viewerPitch);
        mc.setCameraEntity(viewer);
    }

    /** Whether a replay is on screen. Everything that shows or does something about a live game stays out of it then. */
    public static boolean active() {
        return current != null;
    }

    /** The replay on screen, null when there is none. */
    public static ReplayPlayer get() {
        return current;
    }

    public Replay replay() {
        return replay;
    }

    public Camera camera() {
        return camera;
    }

    // ---- time --------------------------------------------------------------------------------------------------

    /** The current moment, with the fraction; 0 to {@code header.ticks - 1}. */
    public double tick() {
        return tick;
    }

    public double seconds() {
        return tick / 20;
    }

    /** In seconds. */
    public double length() {
        return lastTick / 20.0;
    }

    public boolean playing() {
        return playing;
    }

    /** Starts again from the beginning when it had reached the end. */
    public void play() {
        if (tick >= lastTick) seek(0);
        playing = true;
    }

    public void pause() {
        playing = false;
    }

    public void toggle() {
        if (playing) pause();
        else play();
    }

    public float speed() {
        return speed;
    }

    public void speed(float times) {
        speed = Mth.clamp(times, MIN_SPEED, MAX_SPEED);
    }

    /**
     * Jumps to a moment. Players can be asked about at once; the blocks follow with the next frame, so dragging along a
     * timeline costs one update per frame however often the mouse reports. Keeps playing or stays paused.
     */
    public void seek(double to) {
        tick = Mth.clamp(to, 0, lastTick);
        jumped = true;
        camera.jumped();
        pose(0, 1);
    }

    /** Pauses and moves by whole ticks, for looking at something frame by frame. */
    public void step(int ticks) {
        pause();
        seek(Math.floor(tick) + ticks);
    }

    // ---- players -----------------------------------------------------------------------------------------------

    /** Everybody who is in sight and in the game right now, in the order of the header. */
    public List<Actor> actors() {
        List<Actor> out = new ArrayList<>();
        for (Ghost ghost : ghosts) if (ghost.aliveAt(Mth.floor(tick))) out.add(ghost.actor);
        return out;
    }

    public boolean alive(int actor) {
        return has(actor) && ghosts.get(actor).aliveAt(Mth.floor(tick));
    }

    public float health(int actor) {
        return has(actor) ? ghosts.get(actor).track.health(Mth.floor(tick)) : 0;
    }

    /** The player's feet right now, or where they were last seen; null for an unknown index. */
    public Vec3 position(int actor) {
        return has(actor) ? ghosts.get(actor).position() : null;
    }

    boolean has(int actor) {
        return actor >= 0 && actor < ghosts.size();
    }

    Ghost ghost(int actor) {
        return ghosts.get(actor);
    }

    List<Ghost> ghosts() {
        return Collections.unmodifiableList(ghosts);
    }

    float viewerYaw() {
        return viewerYaw;
    }

    float viewerPitch() {
        return viewerPitch;
    }

    // ---- frames ------------------------------------------------------------------------------------------------

    /** Before every rendered frame, from the mixin. */
    public static void renderFrame(float partial) {
        if (opening != null && opening.chunks != null) loadFrame(opening);
        if (current != null) current.frame(partial);
    }

    private static void loadFrame(Opening o) {
        if (Minecraft.getInstance().level != o.theatre.level()) {
            opening = null;
            o.done.cancel(false);
            return;
        }
        long until = System.nanoTime() + LOAD_NANOS;
        while (!o.chunks.isEmpty() && System.nanoTime() < until) o.theatre.receive(o.chunks.poll());
        o.progress = 1 - 0.2f * o.chunks.size() / o.chunkCount;
        if (!o.chunks.isEmpty()) return;
        try {
            start(o.replay, o.theatre);
        } catch (RuntimeException e) {
            current = null;
            fail(o, e);
            return;
        }
        opening = null;
        Minecraft.getInstance().setScreen(null);
        o.done.complete(null);
    }

    private void frame(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != stage.level() || mc.player == null) {
            // Left through the pause menu, kicked, or moved to another world: nothing is left to restore there.
            current = null;
            leaveLevel();
            return;
        }
        long now = System.nanoTime();
        double dt = Math.min(0.25, (now - lastFrame) / 1e9);
        lastFrame = now;
        double before = tick;
        if (playing) {
            tick = Math.min(lastTick, tick + dt * 20 * speed);
            if (tick >= lastTick) playing = false;
        }
        show(tick - before, partial);
        jumped = false;
        camera.frame(dt);
        if (mc.getCameraEntity() != camera.lens()) mc.setCameraEntity(camera.lens());
    }

    private void show(double passed, float partial) {
        int now = Mth.floor(tick);
        if (now != shownTick) {
            replay.blocks.applyTo(shownTick, now, (x, y, z, state) -> stage.setBlock(new BlockPos(x, y, z), state));
            shownTick = now;
        }
        pose(passed, partial);
    }

    private void pose(double passed, float partial) {
        int inside = camera.mode() == Camera.Mode.POV ? camera.actor() : -1;
        for (int i = 0; i < ghosts.size(); i++) ghosts.get(i).frame(tick, passed, jumped, i == inside, partial);
        for (Prop prop : props) prop.frame(stage.level(), tick, passed, jumped, partial);
    }

    // ---- for the mixins ----------------------------------------------------------------------------------------

    /** True while a replay played in place changes a block of the level; no such change is the server's. */
    public static boolean staging() {
        return HereStage.laying;
    }

    /** One of the replay's own entities. */
    public static boolean owns(Entity entity) {
        return current != null && entity.getId() <= GHOST_IDS;
    }

    /** Takes the place of the entity's own tick. */
    public static void tickEntity(Entity entity) {
        if (current.playing) entity.tickCount++;
        if (entity instanceof Ghost ghost) {
            if (current.playing) ghost.tick();
            return;
        }
        Prop prop = current.props.get(PROP_IDS - entity.getId());
        if (prop.is(entity)) prop.tick(current.tick);
    }

    /** The camera's zoom, keeping what the game itself adds (under water, for example). */
    public static float fov(float fov) {
        return (float) (fov * current.camera.fov() / Minecraft.getInstance().options.fov().get());
    }

    /** Forgets presses of keys that only make sense in a game, or they would all go off when the replay ends. */
    public static void swallowKeys() {
        for (KeyMapping key : Minecraft.getInstance().options.keyMappings) {
            if (!IDLE_KEYS.contains(key.getCategory())) continue;
            while (key.consumeClick()) {
                // counted down by asking
            }
        }
    }

    @Override
    public String toString() {
        return String.format(Locale.ROOT, "%s at %.2f/%.2f s, %s, x%.2f, camera %s", replay.header.gameName, seconds(), length(),
                playing ? "playing" : "paused", speed, camera.mode());
    }
}
