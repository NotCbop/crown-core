package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.combat.ArrowPrediction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.debug.EntityHitboxDebugRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** F3+B only. The cyan outline is a prediction. Alt adds the raw client entity for comparison. */
@Mixin(EntityHitboxDebugRenderer.class)
abstract class ArrowDebugMixin {
    @Inject(method = "showHitboxes", at = @At("HEAD"), cancellable = true)
    private void crown$rawBox(Entity entity, float partial, boolean server, CallbackInfo ci) {
        if (!server && entity instanceof Arrow arrow && ArrowPrediction.hasPreview(arrow)
                && !Minecraft.getInstance().hasAltDown()) ci.cancel();
    }

    @Inject(method = "emitGizmos", at = @At("TAIL"))
    private void crown$previewBoxes(CallbackInfo ci) {
        ArrowPrediction.drawDebugBoxes();
    }
}
