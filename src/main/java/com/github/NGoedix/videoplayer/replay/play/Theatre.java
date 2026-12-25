package com.github.NGoedix.videoplayer.replay.play;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.replay.format.Replay;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ClientRegistryLayer;
import net.minecraft.client.multiplayer.CommonListenerCookie;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.telemetry.TelemetryEventSender;
import net.minecraft.client.telemetry.WorldSessionTelemetryManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.LayeredRegistryAccess;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.network.protocol.game.CommonPlayerSpawnInfo;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.ServerLinks;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.DoubleConsumer;

/**
 * An empty client-side world with only the recorded arena in it. There is no server behind it, not even the built-in
 * one: the game's own play listener is fed the login, time and chunk packets a server would send, over a
 * {@link MuteConnection}. That way opening takes about a second, nothing is written to disk, and renderers of other
 * mods see chunks arrive the way they expect.
 */
final class Theatre implements Stage {

    private static final int NOON = 6000;
    private static final int MIN_RADIUS = 12, MAX_RADIUS = 96;

    private final ClientPacketListener listener;
    private final ClientLevel level;
    private final Screen returnTo;

    private Theatre(ClientPacketListener listener, ClientLevel level, Screen returnTo) {
        this.listener = listener;
        this.level = level;
        this.returnTo = returnTo;
    }

    // ---- registries --------------------------------------------------------------------------------------------

    /** Biomes, enchantments, tags...: what a server sends while joining, read from the game's own data instead. */
    record Data(RegistryAccess.Frozen registries, List<Registry.PendingTags<?>> tags) {}

    /** Off-thread; about half a second. */
    static Data loadData() {
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(ServerPacksSource.createVanillaPackSource()))) {
            LayeredRegistryAccess<ClientRegistryLayer> layers = ClientRegistryLayer.createRegistryAccess();
            RegistryAccess.Frozen base = layers.getAccessForLoading(ClientRegistryLayer.REMOTE);
            List<Registry.PendingTags<?>> tags = TagLoader.loadTagsForExistingRegistries(resources, base);
            List<HolderLookup.RegistryLookup<?>> context = TagLoader.buildUpdatedLookups(base, tags);
            RegistryAccess.Frozen loaded = RegistryDataLoader.load(resources, context, RegistryDataLoader.SYNCHRONIZED_REGISTRIES);
            return new Data(layers.replaceFrom(ClientRegistryLayer.REMOTE, loaded).compositeAccess(), tags);
        }
    }

    // ---- building ----------------------------------------------------------------------------------------------

    /** Enters the empty world. Client thread, not in a world. */
    static Theatre enter(Data data, Replay replay, Screen returnTo) {
        Minecraft mc = Minecraft.getInstance();
        data.tags.forEach(Registry.PendingTags::apply);

        ReplayHeader h = replay.header;
        ChunkPos centre = new ChunkPos(BlockPos.containing(h.originX, h.originY, h.originZ));
        int[] radius = {MIN_RADIUS};
        replay.snapshot.forEachSection(s ->
                radius[0] = Math.max(radius[0], Math.max(Math.abs(s.x - centre.x), Math.abs(s.z - centre.z)) + 2));

        MuteConnection connection = new MuteConnection();
        ClientPacketListener listener = new ClientPacketListener(mc, connection, new CommonListenerCookie(
                new LevelLoadTracker(), mc.getGameProfile(),
                new WorldSessionTelemetryManager(TelemetryEventSender.DISABLED, false, null, null),
                data.registries, FeatureFlags.DEFAULT_FLAGS, null, null, returnTo, Map.of(), null, Map.of(),
                ServerLinks.EMPTY, Map.of(), true));
        connection.onClose(() -> announceLeaving(listener, mc));
        ResourceKey<Level> dimension = dimension(h.dimension);
        listener.handleLogin(new ClientboundLoginPacket(1, false, Set.of(dimension), 1,
                Math.min(radius[0], MAX_RADIUS), Math.min(radius[0], MAX_RADIUS), false, false, false,
                new CommonPlayerSpawnInfo(dimensionType(data.registries, h), dimension, 0L, GameType.SPECTATOR, null, false, false,
                        Optional.empty(), 0, 63),
                false));
        listener.handleSetTime(new ClientboundSetTimePacket(0, NOON, false));

        ClientLevel level = listener.getLevel();
        level.getChunkSource().updateViewCenter(centre.x, centre.z);
        mc.player.setPos(h.originX, h.originY + 2, h.originZ);
        mc.player.setOldPosAndRot();
        return new Theatre(listener, level, returnTo);
    }

    private static ResourceKey<Level> dimension(String id) {
        if (id != null && id.contains("nether")) return Level.NETHER;
        return id != null && id.contains("the_end") ? Level.END : Level.OVERWORLD;
    }

    /** The recorded world's kind of dimension with its exact height, which custom maps often change. */
    private static Holder<DimensionType> dimensionType(RegistryAccess registries, ReplayHeader h) {
        ResourceKey<Level> dimension = dimension(h.dimension);
        ResourceKey<DimensionType> key = dimension == Level.NETHER ? BuiltinDimensionTypes.NETHER
                : dimension == Level.END ? BuiltinDimensionTypes.END : BuiltinDimensionTypes.OVERWORLD;
        Holder<DimensionType> holder = registries.lookupOrThrow(Registries.DIMENSION_TYPE).getOrThrow(key);
        DimensionType t = holder.value();
        if (t.minY() == h.minY && t.height() == h.height) return holder;
        return Holder.direct(new DimensionType(t.hasFixedTime(), t.hasSkyLight(), t.hasCeiling(), t.coordinateScale(), h.minY,
                h.height, h.height, t.infiniburn(), t.ambientLight(), t.monsterSettings(), t.skybox(), t.cardinalLightType(),
                t.attributes(), t.timelines()));
    }

    /**
     * Turns the snapshot into lit chunk packets, off-thread. Neighbours of recorded chunks are added empty: the game
     * only draws a chunk once all eight around it are there.
     */
    Deque<ClientboundLevelChunkWithLightPacket> buildChunks(Replay replay, DoubleConsumer progress) {
        Long2ObjectLinkedOpenHashMap<LevelChunk> chunks = new Long2ObjectLinkedOpenHashMap<>();
        // A made-up file can scatter single blocks all over the world, each asking for nine whole chunks.
        long most = Runtime.getRuntime().maxMemory() / 2000 / level.getSectionsCount();
        replay.snapshot.forEachSection(s -> {
            if (s.y < level.getMinSectionY() || s.y > level.getMaxSectionY() || s.onlyAir() || chunks.size() > most) return;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    ChunkPos pos = new ChunkPos(s.x + dx, s.z + dz);
                    chunks.computeIfAbsent(pos.toLong(), k -> new LevelChunk(level, pos));
                }
            }
            LevelChunkSection section = chunks.get(ChunkPos.asLong(s.x, s.z)).getSection(level.getSectionIndexFromSectionY(s.y));
            for (int i = 0; i < 4096; i++) {
                BlockState state = s.get(i & 15, i >> 8, i >> 4 & 15);
                if (!state.isAir()) section.setBlockState(i & 15, i >> 8, i >> 4 & 15, state, false);
            }
        });
        progress.accept(0.35);

        LevelLightEngine light = new LevelLightEngine(new LightChunkGetter() {
            @Override
            public LightChunk getChunkForLighting(int x, int z) {
                return chunks.get(ChunkPos.asLong(x, z));
            }

            @Override
            public BlockGetter getLevel() {
                return level;
            }
        }, true, level.dimensionType().hasSkyLight());
        for (LevelChunk chunk : chunks.values()) {
            Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.WORLD_SURFACE, Heightmap.Types.MOTION_BLOCKING,
                    Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR));
            chunk.initializeLightSources();
            for (int i = 0; i < chunk.getSectionsCount(); i++) {
                if (!chunk.getSection(i).hasOnlyAir()) {
                    light.updateSectionStatus(SectionPos.of(chunk.getPos(), level.getSectionYFromSectionIndex(i)), false);
                }
            }
        }
        for (LevelChunk chunk : chunks.values()) light.propagateLightSources(chunk.getPos());
        light.runLightUpdates();
        progress.accept(0.75);

        List<LevelChunk> ordered = new ArrayList<>(chunks.values());
        BlockPos eye = BlockPos.containing(replay.header.originX, 0, replay.header.originZ);
        ordered.sort((a, b) -> Double.compare(distance(a.getPos(), eye), distance(b.getPos(), eye)));
        Deque<ClientboundLevelChunkWithLightPacket> packets = new ArrayDeque<>(ordered.size());
        for (LevelChunk chunk : ordered) packets.add(new ClientboundLevelChunkWithLightPacket(chunk, light, null, null));
        progress.accept(1);
        return packets;
    }

    private static double distance(ChunkPos pos, BlockPos to) {
        return Math.hypot(pos.getMiddleBlockX() - to.getX(), pos.getMiddleBlockZ() - to.getZ());
    }

    /** Hands the client one chunk. Chests, signs and the like get their block entity, which the snapshot leaves out. */
    void receive(ClientboundLevelChunkWithLightPacket packet) {
        listener.handleLevelChunkWithLight(packet);
        level.pollLightUpdates();
        LevelChunk chunk = level.getChunk(packet.getX(), packet.getZ());
        for (int i = 0; i < chunk.getSectionsCount(); i++) {
            LevelChunkSection section = chunk.getSection(i);
            if (section.hasOnlyAir() || !section.maybeHas(BlockState::hasBlockEntity)) continue;
            int minY = SectionPos.sectionToBlockCoord(level.getSectionYFromSectionIndex(i));
            for (int c = 0; c < 4096; c++) {
                if (section.getBlockState(c & 15, c >> 8, c >> 4 & 15).hasBlockEntity()) {
                    chunk.getBlockEntity(chunk.getPos().getBlockAt(c & 15, minY + (c >> 8), c >> 4 & 15));
                }
            }
        }
    }

    /** Joining was announced to every mod by the login; nobody but us can announce the leaving, by the pause menu too. */
    private static void announceLeaving(ClientPacketListener listener, Minecraft mc) {
        try {
            ClientPlayConnectionEvents.DISCONNECT.invoker().onPlayDisconnect(listener, mc);
        } catch (RuntimeException e) {
            Reference.LOGGER.warn("A mod failed to leave the replay world", e);
        }
    }

    // ---- stage -------------------------------------------------------------------------------------------------

    @Override
    public ClientLevel level() {
        return level;
    }

    @Override
    public void setBlock(BlockPos pos, BlockState state) {
        if (!level.isOutsideBuildHeight(pos) && level.hasChunkAt(pos)) level.setBlock(pos, state, FLAGS);
    }

    /** Back to the screen the replay was opened from. */
    @Override
    public void close() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) return;
        listener.getConnection().disconnect(Component.empty());
        mc.disconnect(returnTo, true);
    }
}
