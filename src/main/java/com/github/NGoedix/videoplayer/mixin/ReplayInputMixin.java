package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Flying the replay camera uses the movement keys; the player, and the server, must not see them pressed. */
@Mixin(KeyboardInput.class)
public abstract class ReplayInputMixin extends ClientInput {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void crown$standStill(CallbackInfo ci) {
        if (!ReplayPlayer.active()) return;
        keyPresses = Input.EMPTY;
        moveVector = Vec2.ZERO;
        ci.cancel();
    }
}
