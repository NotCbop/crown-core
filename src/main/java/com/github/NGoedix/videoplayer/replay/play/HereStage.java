package com.github.NGoedix.videoplayer.replay.play;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Plays in the level the player is already in, for a quick look between two games. Every block it touches is put back
 * on exit, except where the server has changed it in the meantime: the server's block is then the real one.
 */
final class HereStage implements Stage {

    private record Swap(BlockState real, BlockState shown) {}

    /** True while the replay itself changes a block, so a running recording does not take it for part of the game. */
    static boolean laying;

    private final ClientLevel level;
    private final Long2ObjectOpenHashMap<Swap> swaps = new Long2ObjectOpenHashMap<>();

    HereStage(ClientLevel level) {
        this.level = level;
    }

    @Override
    public ClientLevel level() {
        return level;
    }

    @Override
    public void setBlock(BlockPos pos, BlockState state) {
        if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) return;
        BlockState now = level.getBlockState(pos);
        long key = pos.asLong();
        Swap swap = swaps.get(key);
        BlockState real = swap == null || now != swap.shown ? now : swap.real;
        if (now != state) lay(pos, state);
        if (real == state) {
            swaps.remove(key);
        } else {
            swaps.put(key, new Swap(real, state));
        }
    }

    @Override
    public void close() {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (Long2ObjectMap.Entry<Swap> e : swaps.long2ObjectEntrySet()) {
            pos.set(e.getLongKey());
            if (level.hasChunkAt(pos) && level.getBlockState(pos) == e.getValue().shown) {
                lay(pos.immutable(), e.getValue().real);
            }
        }
        swaps.clear();
    }

    private void lay(BlockPos pos, BlockState state) {
        laying = true;
        try {
            level.setBlock(pos, state, FLAGS);
        } finally {
            laying = false;
        }
    }
}
