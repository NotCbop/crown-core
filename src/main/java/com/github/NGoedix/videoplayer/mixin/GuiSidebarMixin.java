package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.scoreboard.BroadcastBoard;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hands the sidebar to {@link BroadcastBoard} on Crown servers. The whole of {@code renderScoreboardSidebar} is taken
 * over (not just the drawing) so the board can also slide out after the server has removed it.
 */
@Mixin(value = Gui.class, priority = 1100)
public abstract class GuiSidebarMixin {

    @WrapMethod(method = "render")
    private void crown$renderHud(GuiGraphics graphics, DeltaTracker delta, Operation<Void> original) {
        BroadcastBoard.withSidebar(() -> original.call(graphics, delta));
    }

    // Fabric runs the last HUD layers with subtitles, after Gui.render has returned.
    @WrapMethod(method = "renderDeferredSubtitles")
    private void crown$renderLateHud(Operation<Void> original) {
        BroadcastBoard.withSidebar(() -> original.call());
    }

    @Inject(method = "renderScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void crown$broadcastBoard(GuiGraphics guiGraphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        if (BroadcastBoard.render(guiGraphics)) ci.cancel();
    }
}
