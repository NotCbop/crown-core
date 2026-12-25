package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A replay played in the current level shows only its own players and things, not who is standing around there now. */
@Mixin(EntityRenderer.class)
public class ReplayEntityMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void crown$onlyReplay(Entity entity, Frustum culler, double camX, double camY, double camZ, CallbackInfoReturnable<Boolean> cir) {
        if (ReplayPlayer.active() && !ReplayPlayer.owns(entity)) cir.setReturnValue(false);
    }
}
