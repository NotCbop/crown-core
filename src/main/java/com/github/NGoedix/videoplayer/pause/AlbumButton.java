package com.github.NGoedix.videoplayer.pause;

import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.profile.AlbumScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * "My album" in Minecraft's pause menu: one more button of the same kind under the last one. Other mods may still move
 * that menu's buttons after this one is there, so it looks for its place again every frame.
 */
final class AlbumButton extends Button {

    private static final int WIDTH = 204, GAP = 4, ICON = 16;

    private final Screen menu;
    private final List<AbstractWidget> widgets;

    AlbumButton(Screen menu, List<AbstractWidget> widgets) {
        super(0, 0, WIDTH, DEFAULT_HEIGHT, Component.literal("My album"),
                b -> Minecraft.getInstance().setScreen(AlbumScreen.mine(menu)), DEFAULT_NARRATION);
        this.menu = menu;
        this.widgets = widgets;
        settle();
    }

    /** Under the lowest button in the middle, or in the lower corner of a window that ends there. */
    void settle() {
        int left = (menu.width - WIDTH) / 2, bottom = 0;
        for (AbstractWidget w : widgets) {
            boolean inColumn = w.getX() < left + WIDTH && w.getRight() > left && w.getHeight() <= 2 * DEFAULT_HEIGHT;
            if (w != this && w.visible && inColumn) bottom = Math.max(bottom, w.getBottom());
        }
        boolean fits = bottom + GAP + height <= menu.height;
        setWidth(fits ? WIDTH : Math.min(WIDTH, left - 2 * GAP));
        setPosition(fits ? left : menu.width - width - GAP, fits ? bottom + GAP : menu.height - height - GAP);
    }

    @Override
    protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float delta) {
        renderDefaultSprite(g);
        Font font = Minecraft.getInstance().font;
        int from = getX() + (width - ICON - 3 - font.width(getMessage())) / 2;
        Icon.large(g, "person", from, getY() + 2, alpha);
        g.drawString(font, getMessage(), from + ICON + 3, getY() + (height - 8) / 2, 0xFFFFFFFF);
    }
}
