package com.github.NGoedix.videoplayer.pause;

import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownWidget;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The one button nearly everybody wants here: a gold plate as tall as all the other buttons together. */
final class BackPlate extends CrownWidget {

    private final Runnable action;
    private long glintAt;
    private boolean wasHovered;

    BackPlate(int x, int y, int w, int h, Runnable action) {
        super(x, y, w, h, "Back to game");
        this.action = action;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = Motion.now();
        float h = hover();
        if (isHovered() && !wasHovered) glintAt = now;
        wasHovered = isHovered();
        float t = (now - glintAt) / 700f;
        g.pose().pushMatrix();
        g.pose().translate(getX(), getY() - (Motion.reduced() ? 0f : h));
        Kit.plate(g, 0, 0, width, height, alphaIn, Kit.DIAGONAL, t <= 1f && !Motion.reduced() ? t : -1f);
        if (height >= 40 && width >= 96) big(g);
        else small(g);
        g.pose().popMatrix();
        focusBrackets(g);
        handleCursor(g);
    }

    private void big(GuiGraphics g) {
        Component back = Type.title("Back"), rest = Type.title("to game");
        int text = Math.max(Type.width(back) * 2, Type.width(rest));
        int x = (width - text - 34) / 2, y = (height - 28) / 2;
        Icon.sized(g, "play", x - 2, (height - 32) / 2f, 32f, alphaIn);
        Type.draw(g, back, x + 34, y, 2f, Ink.a(alphaIn, Ink.GOLD_OUTLINE), Ink.GOLD_LIGHT, Type.LEFT);
        Kit.plateText(g, rest, x + 34, y + 19, alphaIn, Type.LEFT);
    }

    private void small(GuiGraphics g) {
        Component text = Type.title(getMessage().getString());
        int x = (width - Type.width(text) - 20) / 2;
        Icon.large(g, "play", x - 1, (height - 16) / 2f, alphaIn);
        Kit.plateText(g, text, x + 20, (height - 8) / 2f, alphaIn, Type.LEFT);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        action.run();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!((InputWithModifiers) event).isSelection()) return false;
        action.run();
        return true;
    }
}
