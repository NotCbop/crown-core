package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.tab.TabBoard;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Holding Tab on a Crown server shows Crown's list. */
@Mixin(PlayerTabOverlay.class)
public class PlayerTabOverlayMixin {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void crown$render(GuiGraphics g, int screenWidth, Scoreboard scoreboard, @Nullable Objective objective, CallbackInfo ci) {
        if (TabBoard.replaces()) ci.cancel();
    }
}
