package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.tablist.SlidingTab;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Slides the player list in and out of the top edge on Crown servers ({@link SlidingTab}). */
@Mixin(Gui.class)
public abstract class GuiTabListMixin {

    @ModifyExpressionValue(method = "renderTabList", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z"))
    private boolean crown$untilItIsOut(boolean held) {
        return SlidingTab.visible(held);
    }

    @WrapOperation(method = "renderTabList", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/PlayerTabOverlay;render(Lnet/minecraft/client/gui/GuiGraphics;ILnet/minecraft/world/scores/Scoreboard;Lnet/minecraft/world/scores/Objective;)V"))
    private void crown$slide(PlayerTabOverlay list, GuiGraphics graphics, int width, Scoreboard scoreboard, Objective objective, Operation<Void> original) {
        SlidingTab.slide(graphics, () -> original.call(list, graphics, width, scoreboard, objective));
    }
}
