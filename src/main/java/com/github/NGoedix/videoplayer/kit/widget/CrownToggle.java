package com.github.NGoedix.videoplayer.kit.widget;

import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.sounds.SoundManager;

import java.util.function.Consumer;

/** On/off: a gold diamond that slides in a slanted slot, green side for on. 34x14. */
public class CrownToggle extends CrownWidget {

    private boolean on;
    private final Consumer<Boolean> changed;
    private final Motion.Glide slide;

    public CrownToggle(int x, int y, String label, boolean on, Consumer<Boolean> changed) {
        super(x, y, 34, 14, label);
        this.on = on;
        this.changed = changed;
        this.slide = new Motion.Glide(260f, on ? 1f : 0f);
    }

    public boolean isOn() {
        return on;
    }

    /** Changes the state without telling anybody. */
    public void set(boolean value) {
        on = value;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        float p = slide.to(on ? 1f : 0f), a = alphaIn * (active ? 1f : 0.5f), h = hover();
        int x = getX(), y = getY() + 2;
        int slot = Ink.mix(0x35456F, 0x2E9E3F, p);
        Kit.cut(g, x, y, 34, 10, 4, Kit.DIAGONAL, Ink.a(a, Ink.dark(slot, 0.62f)), Ink.a(a, Ink.dark(slot, 0.62f)));
        Kit.cut(g, x + 1, y + 1, 32, 8, 3, Kit.DIAGONAL, Ink.a(a, Ink.dark(slot, 0.22f)), Ink.a(a, Ink.light(slot, 0.10f + 0.10f * h)));
        g.pose().pushMatrix();
        g.pose().translate(x + 1 + p * 19f, y - 2);
        Kit.diamond(g, 0, 0, 13, a);
        g.pose().popMatrix();
        focusBrackets(g);
        handleCursor(g);
    }

    @Override
    protected String spokenValue() {
        return on ? "On" : "Off";
    }

    private void flip() {
        on = !on;
        Sfx.ui(on ? "ui_toggle_on" : "ui_toggle_off");
        changed.accept(on);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        flip();
    }

    @Override
    public void playDownSound(SoundManager manager) {}

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!active || !event.isSelection()) return false;
        flip();
        return true;
    }
}
