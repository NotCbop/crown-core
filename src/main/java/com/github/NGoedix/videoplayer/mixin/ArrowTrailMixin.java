package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.combat.ArrowPrediction;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AbstractArrow.class)
abstract class ArrowTrailMixin {
    // Only the particle branch in the client tick. Leave damage calculations alone. Looks only, so another mod may win.
    @ModifyExpressionValue(method = "tick", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/arrow/AbstractArrow;isCritArrow()Z"))
    private boolean crown$trail(boolean critical) {
        AbstractArrow arrow = (AbstractArrow) (Object) this;
        return critical && (!arrow.level().isClientSide() || !ArrowPrediction.hasPreview(arrow));
    }
}
