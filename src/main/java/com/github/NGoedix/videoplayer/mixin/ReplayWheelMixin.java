package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The wheel sets the replay camera's speed or distance instead of picking a hotbar slot. */
@Mixin(MouseHandler.class)
public class ReplayWheelMixin {
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void crown$replayWheel(long window, double xOffset, double yOffset, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (!ReplayPlayer.active() || mc.screen != null || mc.getOverlay() != null) return;
        ReplayPlayer.get().camera().scroll(yOffset);
        ci.cancel();
    }
}
