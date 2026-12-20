package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.combat.ArrowPrediction;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.LevelRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelRenderer.class)
abstract class ArrowRenderMixin {
    @Inject(method = "extractVisibleEntities", at = @At("TAIL"))
    private void crown$previews(Camera camera, Frustum frustum, DeltaTracker delta, LevelRenderState output, CallbackInfo ci) {
        ArrowPrediction.render(camera, output);
    }

    @Inject(method = "extractEntity", at = @At("RETURN"))
    private void crown$handoff(Entity entity, float partial, CallbackInfoReturnable<EntityRenderState> cir) {
        if (entity instanceof Arrow arrow) ArrowPrediction.reconcile(arrow, cir.getReturnValue());
    }
}
