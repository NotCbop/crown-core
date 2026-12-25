package com.github.NGoedix.videoplayer.replay.play;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Covers the second or so in which the arena is put together. Escape goes back. */
final class ReplayLoadingScreen extends Screen {

    private float shown = ReplayPlayer.loading();

    ReplayLoadingScreen() {
        super(Component.literal("Opening the replay"));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fillGradient(0, 0, width, height, Ink.solid(Ink.DEEP), Ink.solid(Ink.INK));
        Kit.facets(g, 0, 0, width, height, Ink.DEEP, 1, 0, Kit.NONE);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        shown = Motion.lerp(shown, ReplayPlayer.loading(), 0.15f);
        int w = Math.min(180, width - 40), x = (width - w) / 2, y = height / 2;
        Type.on(g, Type.title(ReplayPlayer.loadingText()), width / 2f, y - 16, Ink.solid(Ink.CREAM), Ink.DEEP, Type.CENTER);
        Kit.gauge(g, x, y, w, 6, shown, Ink.GOLD, Ink.DEEP, 1);
    }

    @Override
    public void onClose() {
        ReplayPlayer.cancel();
    }
}
