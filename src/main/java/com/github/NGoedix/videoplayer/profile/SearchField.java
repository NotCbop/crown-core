package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** Where the name of a player is typed to see their album. Height 18. */
final class SearchField extends EditBox {

    private static final String HINT = "Find a player";
    /** What is drawn around the strip of text itself. */
    private static final int BEFORE = 20, AFTER = 6, ABOVE = 5, HEIGHT = 18;

    SearchField(int x, int y, int w) {
        super(Type.font(), x + BEFORE, y + ABOVE, w - BEFORE - AFTER, 12, Component.literal(HINT));
        setBordered(false);
        setMaxLength(16);
        setTextColor(Ink.solid(Ink.CREAM));
    }

    /** The whole drawn field takes the click, with its icon and rim, not only the strip of text inside it. */
    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        return isActive() && mouseX >= getX() - BEFORE && mouseX < getX() + width + AFTER
                && mouseY >= getY() - ABOVE && mouseY < getY() - ABOVE + HEIGHT;
    }

    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int x = getX() - BEFORE, y = getY() - ABOVE, w = width + BEFORE + AFTER;
        Kit.well(g, x, y, w, HEIGHT, isFocused() ? Ink.light(Ink.ROYAL, 0.10f) : Ink.ROYAL, 1f);
        if (isFocused()) g.fill(x + 1, y + HEIGHT - 1, x + w - 2, y + HEIGHT, Ink.solid(Ink.GOLD));
        Icon.draw(g, "search", x + 5, y + 4.5f, 1f);
        if (getValue().isEmpty() && !isFocused())
            Type.on(g, Type.body(HINT), getX(), getY(), Ink.a(0.8f, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.LEFT);
        super.renderWidget(g, mouseX, mouseY, delta);
    }
}
