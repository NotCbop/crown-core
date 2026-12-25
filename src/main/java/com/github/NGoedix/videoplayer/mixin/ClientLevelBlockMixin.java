package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.replay.record.Recorder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tells the replay recorder about block changes. {@code Level#setBlock} ends here for every block that really changed,
 * whether one packet, a whole section, or the player's own (later corrected) guess caused it, with the old state in hand.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelBlockMixin {

    @Inject(method = "setBlocksDirty", at = @At("HEAD"))
    private void crown$recordBlock(BlockPos pos, BlockState oldState, BlockState newState, CallbackInfo ci) {
        Recorder.onBlock((ClientLevel) (Object) this, pos, oldState, newState);
    }
}
