package com.github.NGoedix.videoplayer.replay.play;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** The world a replay is played in: its own empty one ({@link Theatre}) or the one the player stands in ({@link HereStage}). */
interface Stage {

    /** Show the change to the client only, without neighbour updates, drops or particles. */
    int FLAGS = 2 | 16 | 32;

    ClientLevel level();

    void setBlock(BlockPos pos, BlockState state);

    /** Leaves the level the way it was found. */
    void close();
}
