package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.pause.CrownPause;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Esc on a Crown server opens Crown's menu; F3+Esc and every other server keep the game's. */
@Mixin(Minecraft.class)
public class MinecraftPauseMixin {

    @Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
    private void crown$pause(boolean pauseOnly, CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        if (!pauseOnly && mc.screen == null && CrownPause.open()) ci.cancel();
    }
}
