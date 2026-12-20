package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.combat.ArrowPrediction;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MultiPlayerGameMode.class)
abstract class BowReleaseMixin {
    // The marker must precede the vanilla release on the same connection.
    @Inject(method = "releaseUsingItem", at = @At("HEAD"))
    private void crown$release(Player player, CallbackInfo ci) {
        ArrowPrediction.release(player);
    }
}
