package com.github.NGoedix.videoplayer.kit.widget;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** What Crown's controls share: a hover that eases, the white focus brackets, our click sound, narration. */
public abstract class CrownWidget extends AbstractWidget {

    private final Motion.Glide hover = new Motion.Glide(180f, 0f);
    protected float alphaIn = 1f;

    protected CrownWidget(int x, int y, int w, int h, String label) {
        super(x, y, w, h, Component.literal(label));
    }

    /** For pages that fade their controls in. */
    public void setArrival(float alpha) {
        alphaIn = Ink.clamp01(alpha);
    }

    /** 0..1, eased. */
    protected final float hover() {
        return hover.to(active && isHoveredOrFocused() ? 1f : 0f);
    }

    protected final void focusBrackets(GuiGraphics g) {
        if (!isFocused()) return;
        int x0 = getX() - 3, y0 = Math.max(0, getY() - 3), x1 = getX() + width + 3, y1 = getY() + height + 3, c = Ink.a(alphaIn, Ink.WHITE);
        g.fill(x0, y0, x0 + 7, y0 + 1, c);
        g.fill(x0, y0, x0 + 1, y0 + 5, c);
        g.fill(x1 - 7, y1 - 1, x1, y1, c);
        g.fill(x1 - 1, y1 - 5, x1, y1, c);
    }

    /** What the narrator adds to the label, e.g. "On" or the chosen word; null for a plain button. */
    protected String spokenValue() {
        return null;
    }

    @Override
    protected MutableComponent createNarrationMessage() {
        String value = spokenValue();
        return wrapDefaultNarrationMessage(value == null ? getMessage() : Component.literal(getMessage().getString() + ", " + value));
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        defaultButtonNarrationText(out);
    }

    @Override
    public void playDownSound(SoundManager manager) {
        Sfx.ui("ui_click");
    }
}
