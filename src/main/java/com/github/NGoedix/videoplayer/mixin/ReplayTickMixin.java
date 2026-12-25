package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replayed arrows, TNT and animals go where the recording says, not where the game would take them. */
@Mixin(ClientLevel.class)
public class ReplayTickMixin {
    @Inject(method = "tickNonPassenger", at = @At("HEAD"), cancellable = true)
    private void crown$replayTick(Entity entity, CallbackInfo ci) {
        if (ReplayPlayer.owns(entity)) {
            ReplayPlayer.tickEntity(entity);
            ci.cancel();
        }
    }
}
