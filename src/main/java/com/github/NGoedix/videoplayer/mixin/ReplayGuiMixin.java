package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The viewer's crosshair, hotbar and bars have nothing to do with the replay on screen. */
@Mixin(Gui.class)
public class ReplayGuiMixin {
    @Inject(method = {"renderCrosshair", "renderHotbarAndDecorations", "renderEffects"}, at = @At("HEAD"), cancellable = true)
    private void crown$onlyTheReplay(CallbackInfo ci) {
        if (ReplayPlayer.active()) ci.cancel();
    }
}
