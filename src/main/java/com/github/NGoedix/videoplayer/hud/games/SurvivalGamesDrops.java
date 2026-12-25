package com.github.NGoedix.videoplayer.hud.games;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The airdrops whose beam you can see. The server tells everybody only how far away one is, so the map may not know more
 * than your eyes: it shows those in the chunks around you, found by what the server builds under a crate (its -border.sk):
 * a beacon on iron with a white pane on top, which turns red once the crate is looted.
 */
final class SurvivalGamesDrops {

    private static final long LOOK_EVERY_MS = 1000;
    /** A beam is drawn up to 256 blocks away. */
    private static final int MAX_CHUNKS = 16;

    private record Drop(BlockPos beacon, boolean landed) {}

    /** Beacons whose crate has been seen on the ground: without it they are empty, not waiting. */
    private final Set<BlockPos> landedOnce = new HashSet<>();
    private List<Drop> seen = List.of();
    private ClientLevel level;
    private long lookedAt;

    /** @param landsIn seconds until the crate that is in the air is down, 0 when none is */
    List<SurvivalGamesMap.Crate> around(float landsIn, long now) {
        ClientLevel here = Minecraft.getInstance().level;
        if (here != level) {
            level = here;
            landedOnce.clear();
            seen = List.of();
            lookedAt = 0;
        }
        if (now - lookedAt >= LOOK_EVERY_MS) {
            lookedAt = now;
            seen = look();
        }
        List<SurvivalGamesMap.Crate> out = new ArrayList<>(2);
        for (Drop drop : seen) {
            if (!drop.landed() && landsIn <= 0f) continue;
            out.add(new SurvivalGamesMap.Crate(drop.beacon().getX() + 0.5, drop.beacon().getZ() + 0.5, drop.landed() ? -1f : landsIn));
        }
        return out;
    }

    private List<Drop> look() {
        Minecraft mc = Minecraft.getInstance();
        Entity eye = mc.getCameraEntity();
        if (level == null || eye == null) return List.of();
        List<Drop> out = new ArrayList<>(2);
        int reach = Math.min(MAX_CHUNKS, mc.options.getEffectiveRenderDistance());
        int cx = eye.blockPosition().getX() >> 4, cz = eye.blockPosition().getZ() >> 4;
        for (int x = cx - reach; x <= cx + reach; x++) {
            for (int z = cz - reach; z <= cz + reach; z++) {
                LevelChunk chunk = level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
                if (chunk == null) continue;
                for (BlockEntity block : chunk.getBlockEntities().values()) {
                    if (block instanceof BeaconBlockEntity) add(out, block.getBlockPos());
                }
            }
        }
        return out;
    }

    private void add(List<Drop> out, BlockPos beacon) {
        if (!level.getBlockState(beacon.above()).is(Blocks.WHITE_STAINED_GLASS_PANE)
                || !level.getBlockState(beacon.below()).is(Blocks.IRON_BLOCK)) return;
        boolean landed = crateBeside(beacon);
        if (landed) landedOnce.add(beacon.immutable());
        else if (landedOnce.contains(beacon)) return;
        out.add(new Drop(beacon.immutable(), landed));
    }

    /** The crate comes down on a corner of the iron, not on the beacon. */
    private boolean crateBeside(BlockPos beacon) {
        for (BlockPos at : BlockPos.betweenClosed(beacon.offset(-2, -1, -2), beacon.offset(2, 3, 2))) {
            if (level.getBlockState(at).is(Blocks.GILDED_BLACKSTONE)) return true;
        }
        return false;
    }
}
