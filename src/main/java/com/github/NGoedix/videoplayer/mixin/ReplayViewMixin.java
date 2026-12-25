package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.level.GameType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The replay moves on right before the camera is set up; its zoom applies and the viewer's own hand stays out of it. */
@Mixin(GameRenderer.class)
public class ReplayViewMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void crown$replayFrame(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        ReplayPlayer.renderFrame(deltaTracker.getGameTimeDeltaPartialTick(true));
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void crown$replayFov(net.minecraft.client.Camera camera, float partialTicks, boolean applyEffects, CallbackInfoReturnable<Float> cir) {
        if (applyEffects && ReplayPlayer.active()) cir.setReturnValue(ReplayPlayer.fov(cir.getReturnValue()));
    }

    /** Looks only: a mod that already changed this line may keep it. */
    @ModifyExpressionValue(method = "renderItemInHand", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;getPlayerMode()Lnet/minecraft/world/level/GameType;"))
    private GameType crown$noHand(GameType mode) {
        return ReplayPlayer.active() ? GameType.SPECTATOR : mode;
    }
}
