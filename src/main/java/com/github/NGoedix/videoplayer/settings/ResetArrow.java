package com.github.NGoedix.videoplayer.settings;

import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.widget.CrownWidget;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/** The small arrow next to a changed setting that puts it back. It fades in once there is something to undo. */
final class ResetArrow extends CrownWidget {

    static final int SIZE = 15;
    private final Line line;
    private final Runnable touched;
    private final Motion.Glide shown;

    ResetArrow(Line line, Runnable touched) {
        super(0, 0, SIZE, SIZE, "Reset " + line.label);
        this.line = line;
        this.touched = touched;
        this.active = !line.untouched();
        this.shown = new Motion.Glide(260f, active ? 1f : 0f);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        active = !line.untouched();
        float a = alphaIn * shown.to(active ? 1f : 0f);
        if (a <= 0.02f) return;
        Icon.draw(g, "reset", getX() + 3, getY() + 3, a * (0.82f + 0.18f * hover()));
        focusBrackets(g);
        handleCursor(g);
    }

    private void undo() {
        line.reset();
        touched.run();
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        undo();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!active || !event.isSelection()) return false;
        undo();
        return true;
    }
}
