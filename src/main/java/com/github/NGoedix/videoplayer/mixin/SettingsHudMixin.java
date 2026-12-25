package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.settings.Settings;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The settings pages look out into the world; the hotbar and sidebar would only be in the way there. */
@Mixin(Gui.class)
public class SettingsHudMixin {

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void crown$clearView(GuiGraphics g, DeltaTracker delta, CallbackInfo ci) {
        if (Settings.coversHud()) ci.cancel();
    }
}
