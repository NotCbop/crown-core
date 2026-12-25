package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.client.CrownServer;
import com.github.NGoedix.videoplayer.pause.EventPanel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The event's name and games beside the buttons of Minecraft's pause menu, on Crown servers only. */
@Mixin(PauseScreen.class)
public class PauseScreenMixin {

    @Unique
    private EventPanel crown$panel;

    @Inject(method = "renderBackground", at = @At("TAIL"))
    private void crown$event(GuiGraphics g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        PauseScreen menu = (PauseScreen) (Object) this;
        if (!menu.showsPauseMenu() || !CrownServer.isPresent()) return;
        if (crown$panel == null) crown$panel = new EventPanel();
        crown$panel.draw(menu, g);
    }
}
