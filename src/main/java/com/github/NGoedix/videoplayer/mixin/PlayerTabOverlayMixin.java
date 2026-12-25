package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.client.CrownServer;
import com.github.NGoedix.videoplayer.tablist.SlidingTab;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rounds the player list's box on Crown servers ({@link SlidingTab}). */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {

    @Shadow private Component header;
    @Shadow private Component footer;

    /** How many of the list's boxes this frame has drawn. */
    @Unique private int crown$boxes;

    @Inject(method = "render", at = @At("HEAD"))
    private void crown$newList(GuiGraphics graphics, int width, Scoreboard scoreboard, Objective objective, CallbackInfo ci) {
        crown$boxes = 0;
    }

    /** The boxes are the fills in this one colour; the lighter bars behind the players stay as they are. */
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;fill(IIIII)V"))
    private void crown$roundedBox(GuiGraphics graphics, int x0, int y0, int x1, int y1, int color, Operation<Void> original) {
        if (color != Integer.MIN_VALUE || !CrownServer.isPresent()) {
            original.call(graphics, x0, y0, x1, y1, color);
            return;
        }
        int last = (header == null ? 0 : 1) + (footer == null ? 0 : 1);
        SlidingTab.box(graphics, x0, y0, x1, y1, crown$boxes == 0, crown$boxes == last);
        crown$boxes++;
    }
}
