package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.settings.GameFov;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Lets {@link GameFov} stand in for the field of view option without ever changing the option itself. It scales the
 * sprint/bow factor the option is multiplied with, because the option is a whole number and would ease in steps.
 */
@Mixin(GameRenderer.class)
public class GameRendererFovMixin {

    @ModifyExpressionValue(method = "getFov", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;lerp(FFF)F", ordinal = 0))
    private float crown$fov(float effect) {
        double own = Minecraft.getInstance().options.fov().get();
        return (float) (effect * GameFov.apply(own) / own);
    }
}
