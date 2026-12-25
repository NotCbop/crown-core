package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.settings.HudTrial;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While a HUD is being tried out, Esc ends that first. Applied before the pause menu's own mixin. */
@Mixin(value = Minecraft.class, priority = 900)
public class HudTrialEscMixin {

    @Inject(method = "pauseGame", at = @At("HEAD"), cancellable = true)
    private void crown$endTrial(boolean pauseOnly, CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        // Losing the window's focus pauses as well; that is nobody pressing Esc.
        boolean pressed = mc.isWindowActive() || !mc.options.pauseOnLostFocus;
        if (!pauseOnly && pressed && mc.screen == null && HudTrial.stop()) ci.cancel();
    }
}
