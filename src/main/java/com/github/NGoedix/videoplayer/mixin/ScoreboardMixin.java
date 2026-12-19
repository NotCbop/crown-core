package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.scoreboard.BroadcastBoard;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Scoreboard.class)
public abstract class ScoreboardMixin {

    @Inject(method = "getDisplayObjective", at = @At("HEAD"), cancellable = true)
    private void crown$hideDuplicateSidebar(DisplaySlot slot, CallbackInfoReturnable<Objective> cir) {
        // All remaining slots are the default sidebar and the team-colour sidebars.
        if (slot == DisplaySlot.LIST || slot == DisplaySlot.BELOW_NAME) return;
        if (BroadcastBoard.ownsSidebar((Scoreboard) (Object) this)) cir.setReturnValue(null);
    }
}
