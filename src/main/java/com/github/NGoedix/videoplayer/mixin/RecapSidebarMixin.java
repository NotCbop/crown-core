package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.recap.Recap;
import com.github.NGoedix.videoplayer.scoreboard.BroadcastBoard;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;

/** Slides the sidebar out of the way while the results band crosses the screen, and back in afterwards. */
@Mixin(value = Gui.class, priority = 1200)
public abstract class RecapSidebarMixin {

    @WrapMethod(method = "renderScoreboardSidebar")
    private void crown$makeRoom(GuiGraphics graphics, DeltaTracker delta, Operation<Void> original) {
        float covering = Recap.covering();
        if (covering >= 0.99f) return;
        if (covering <= 0f) {
            original.call(graphics, delta);
            return;
        }
        float[] board = BroadcastBoard.bounds();
        boolean atLeft = board != null && board[0] + board[2] / 2f < graphics.guiWidth() / 2f;
        graphics.pose().pushMatrix();
        graphics.pose().translate((atLeft ? -1f : 1f) * covering * 220f, 0f);
        original.call(graphics, delta);
        graphics.pose().popMatrix();
    }
}
