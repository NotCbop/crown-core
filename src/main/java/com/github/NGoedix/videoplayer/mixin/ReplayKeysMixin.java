package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Watching a replay is not playing: hitting, using, dropping, the inventory and chat do nothing until it is closed. */
@Mixin(Minecraft.class)
public class ReplayKeysMixin {
    @Inject(method = "handleKeybinds", at = @At("HEAD"), cancellable = true)
    private void crown$watching(CallbackInfo ci) {
        if (ReplayPlayer.active()) {
            ReplayPlayer.swallowKeys();
            ci.cancel();
        }
    }
}
