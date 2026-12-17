package com.github.NGoedix.videoplayer.mixin;

import com.github.NGoedix.videoplayer.update.CrownUpdateGate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Every way of joining a server ends in {@code ConnectScreen.startConnecting}: when the server's last ping asked for a
 * newer CrownCore, the connection is not even started (see {@link CrownUpdateGate}).
 */
@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin {

    @Inject(method = "startConnecting", at = @At("HEAD"), cancellable = true)
    private static void crown$updateGate(Screen parent, Minecraft minecraft, ServerAddress address, ServerData data,
                                         boolean quickPlay, TransferState transferState, CallbackInfo ci) {
        CrownUpdateGate.Requirement r = CrownUpdateGate.blocking(data);
        if (r == null) return;
        ci.cancel();
        CrownUpdateGate.showBlocked(parent, r);
    }
}
