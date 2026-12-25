package com.github.NGoedix.videoplayer.kit.widget;

import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** A line of text in a sunken field with an icon at its start. Height 18. */
public class CrownField extends EditBox {

    private final String icon;
    private final String hint;
    private float alphaIn = 1f;

    /** @param hint shown while empty, e.g. "Find a player" */
    public CrownField(int x, int y, int w, String icon, String hint, String text, Consumer<String> changed) {
        super(Type.font(), x + 20, y + 5, w - 26, 12, Component.literal(hint));
        this.icon = icon;
        this.hint = hint;
        setBordered(false);
        setMaxLength(48);
        setTextColor(Ink.solid(Ink.CREAM));
        setValue(text);
        setResponder(changed);
    }

    public void setArrival(float alpha) {
        alphaIn = Ink.clamp01(alpha);
    }

    /** The whole drawn field takes the click, with its icon and rim, not only the strip of text inside it. */
    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        return isActive() && mouseX >= getX() - 20 && mouseX < getX() + width + 6 && mouseY >= getY() - 5 && mouseY < getY() + 13;
    }

    @Override
    public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int x = getX() - 20, y = getY() - 5, w = width + 26;
        Kit.well(g, x, y, w, 18, isFocused() ? Ink.light(Ink.ROYAL, 0.10f) : Ink.ROYAL, alphaIn);
        if (isFocused()) g.fill(x + 1, y + 17, x + w - 2, y + 18, Ink.a(alphaIn, Ink.GOLD));
        Icon.draw(g, icon, x + 5, y + 4.5f, alphaIn);
        if (getValue().isEmpty() && !isFocused())
            Type.on(g, Type.body(hint), getX(), getY(), Ink.a(alphaIn * 0.8f, Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.LEFT);
        super.renderWidget(g, mouseX, mouseY, delta);
    }
}
