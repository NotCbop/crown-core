package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.scoreboard.BroadcastBoard;
import com.github.NGoedix.videoplayer.tab.TabBoard;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;

/** Boss bars and the sidebar slide off the screen while Crown's player list is up: they would show between the teams. */
@Mixin(value = Gui.class, priority = 1200)
public abstract class TabHudMixin {

    @WrapMethod(method = "renderBossOverlay")
    private void crown$bossBarsMakeRoom(GuiGraphics graphics, DeltaTracker delta, Operation<Void> original) {
        crown$aside(graphics, delta, original, 0f, -120f);
    }

    @WrapMethod(method = "renderScoreboardSidebar")
    private void crown$sidebarMakesRoom(GuiGraphics graphics, DeltaTracker delta, Operation<Void> original) {
        float[] board = BroadcastBoard.bounds();
        boolean atLeft = board != null && board[0] + board[2] / 2f < graphics.guiWidth() / 2f;
        crown$aside(graphics, delta, original, atLeft ? -220f : 220f, 0f);
    }

    private static void crown$aside(GuiGraphics graphics, DeltaTracker delta, Operation<Void> original, float dx, float dy) {
        float covering = TabBoard.covering();
        if (covering >= 0.99f) return;
        graphics.pose().pushMatrix();
        graphics.pose().translate(dx * covering, dy * covering);
        original.call(graphics, delta);
        graphics.pose().popMatrix();
    }
}
