package com.github.NGoedix.videoplayer.records;

import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.widget.CrownWidget;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.function.Consumer;

/** A plate on a game's own shelf: gold while its history is shown, blue otherwise. */
final class PlaqueButton extends CrownWidget {

    final Plaque plaque;
    private final int rgb;
    private final Consumer<Track> choose;
    private boolean chosen;
    private long chosenAt;

    PlaqueButton(Plaque plaque, int x, int floor, int rgb, Consumer<Track> choose) {
        super(x, floor - plaque.height, plaque.width, plaque.height, plaque.track.label());
        this.plaque = plaque;
        this.rgb = rgb;
        this.choose = choose;
    }

    void setChosen(boolean now) {
        if (now && !chosen) chosenAt = Motion.now();
        chosen = now;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        float glint = (Motion.now() - chosenAt) / 700f;
        g.pose().pushMatrix();
        g.pose().translate(getX(), Motion.reduced() || chosen ? 0f : -Math.round(hover() * 2f));
        plaque.draw(g, 0, getY() + height, rgb, chosen, false, alphaIn, glint <= 1f && !Motion.reduced() ? glint : -1f);
        g.pose().popMatrix();
        focusBrackets(g);
        handleCursor(g);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        choose.accept(plaque.track);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!active || !visible || !((InputWithModifiers) event).isSelection()) return false;
        playDownSound(net.minecraft.client.Minecraft.getInstance().getSoundManager());
        choose.accept(plaque.track);
        return true;
    }
}
