package com.github.NGoedix.videoplayer.kit.widget;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;

/** A number on a groove with a gold diamond to drag; the value is written at the right end. Height 14. */
public class CrownSlider extends CrownWidget {

    private static final int VALUE_ROOM = 34;
    /** Nothing when the page writes the value somewhere else: the groove then takes the whole width. */
    private final int valueRoom;
    private final double min, max, step;
    private final DoubleFunction<String> words;
    private final DoubleConsumer changed;
    private final int rgb;
    private final Motion.Glide knob;
    private double value;

    /** @param words how the value reads, e.g. {@code v -> (int) v + " s"} */
    public CrownSlider(int x, int y, int w, String label, double min, double max, double step, double value, int rgb,
                       DoubleFunction<String> words, DoubleConsumer changed) {
        super(x, y, w, 14, label);
        this.min = min;
        this.max = max;
        this.step = step;
        this.words = words;
        this.valueRoom = words.apply(value).isEmpty() ? 0 : VALUE_ROOM;
        this.changed = changed;
        this.rgb = rgb;
        this.value = value;
        this.knob = new Motion.Glide(120f, share());
    }

    private float share() {
        return max <= min ? 0f : (float) ((value - min) / (max - min));
    }

    public double value() {
        return value;
    }

    public void set(double v) {
        value = v;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        float a = alphaIn * (active ? 1f : 0.5f), h = hover(), p = knob.to(share());
        int track = width - valueRoom;
        Kit.gauge(g, getX(), getY() + 4, track, 6, p, Ink.light(rgb, 0.10f + 0.15f * h), Ink.DEEP, a);
        g.pose().pushMatrix();
        g.pose().translate(getX() + p * (track - 13), getY());
        Kit.diamond(g, 0, 0, 13, a);
        g.pose().popMatrix();
        Type.on(g, Type.title(words.apply(value)), getX() + width, getY() + 3, Ink.a(a, Ink.CREAM), Ink.DEEP, Type.RIGHT);
        focusBrackets(g);
        handleCursor(g);
    }

    @Override
    protected String spokenValue() {
        return words.apply(value);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        out.add(NarratedElementType.TITLE, Component.translatable("gui.narrate.slider", getMessage().getString() + ", " + spokenValue()));
        if (active) out.add(NarratedElementType.USAGE, Component.translatable(isFocused() ? "narration.slider.usage.focused" : "narration.slider.usage.hovered"));
    }

    private void put(double v) {
        v = Math.max(min, Math.min(max, min + Math.round((v - min) / step) * step));
        // Generous: a value that was kept as a float is not quite on its step.
        if (Math.abs(v - value) < step * 0.01) return;
        value = v;
        Sfx.ui("ui_slider_tick");
        changed.accept(v);
    }

    private void at(double mouseX) {
        double track = width - valueRoom - 13;
        put(min + (mouseX - getX() - 6.5) / track * (max - min));
    }

    /** The written value is not part of the groove: a click on it must not jump to the maximum. */
    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        if (event.x() < getX() + width - valueRoom + 4) at(event.x());
    }

    @Override
    protected void onDrag(MouseButtonEvent event, double dx, double dy) {
        at(event.x());
    }

    @Override
    public void playDownSound(SoundManager manager) {}

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isLeft()) put(value - step);
        else if (event.isRight()) put(value + step);
        else return false;
        return true;
    }
}
