package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.update.CrownUpdateGate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Covers a server-list entry with barriers when the server needs a newer CrownCore (see {@link CrownUpdateGate}). */
@Mixin(ServerSelectionList.OnlineServerEntry.class)
public abstract class ServerEntryMixin {

    @Inject(method = "renderContent", at = @At("TAIL"))
    private void crown$updateBarrier(GuiGraphics guiGraphics, int mouseX, int mouseY, boolean hovered, float partialTick,
                                     CallbackInfo ci) {
        ServerSelectionList.OnlineServerEntry self = (ServerSelectionList.OnlineServerEntry) (Object) this;
        CrownUpdateGate.Requirement r = CrownUpdateGate.blocking(self.getServerData());
        if (r == null) return;
        CrownUpdateGate.drawBlocked(guiGraphics, Minecraft.getInstance().font, r,
                self.getContentX(), self.getContentY(), self.getContentWidth(), self.getContentHeight());
    }
}
