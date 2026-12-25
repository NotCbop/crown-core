package com.github.NGoedix.videoplayer.kit.widget;

import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.function.IntConsumer;

/** One of a few words, stepped with the arrows at its ends (or a click anywhere, or the wheel). Height 16. */
public class CrownChoice extends CrownWidget {

    private final String[] words;
    private final IntConsumer changed;
    private int index;

    public CrownChoice(int x, int y, int w, String label, int index, IntConsumer changed, String... words) {
        super(x, y, w, 16, label);
        this.words = words;
        this.index = Math.floorMod(index, words.length);
        this.changed = changed;
    }

    public int index() {
        return index;
    }

    public void set(int i) {
        index = Math.floorMod(i, words.length);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        float a = alphaIn * (active ? 1f : 0.5f), h = hover();
        Kit.well(g, getX(), getY(), width, height, Ink.light(Ink.ROYAL, 0.08f * h), a);
        Icon.draw(g, "arrow_left", getX() + 3, getY() + 3.5f, a);
        Icon.draw(g, "arrow_right", getX() + width - 12, getY() + 3.5f, a);
        Type.on(g, Type.fit(words[index], Type.TITLE, width - 30), getX() + width / 2f, getY() + 4, Ink.a(a, Ink.CREAM), Ink.DEEP, Type.CENTER);
        focusBrackets(g);
        handleCursor(g);
    }

    @Override
    protected String spokenValue() {
        return words[index];
    }

    private void step(int by) {
        set(index + by);
        changed.accept(index);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        step(event.x() < getX() + width / 2.0 ? -1 : 1);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!isMouseOver(mouseX, mouseY) || scrollY == 0) return false;
        step(scrollY > 0 ? -1 : 1);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isLeft()) step(-1);
        else if (event.isRight() || event.isSelection()) step(1);
        else return false;
        return true;
    }
}
