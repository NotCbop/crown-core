package com.github.NGoedix.videoplayer.update;

import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownWidget;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;

/** The same news on Crown's pause menu and settings: a small gold plate hanging from the top edge that opens the page. */
final class UpdateTag extends CrownWidget {

    private static final int HEIGHT = 19, EDGE = 14;
    /** A search field starts this much left of where its text does. */
    private static final int GAP = 32;
    private static final long WAIT = 260, DROP = 520, GLINT = 900;

    private final Screen screen;
    private final Component text;
    private final long bornAt = Motion.now();

    UpdateTag(Screen screen, List<AbstractWidget> others) {
        super(0, 0, 10, HEIGHT, UpdateNotice.invitation());
        this.screen = screen;
        text = Type.title(UpdateNotice.invitation());
        width = Type.width(text) + 20;
        setX(freeRight(screen.width, others) - width);
    }

    /** Left of whatever the page already has in its top right corner. */
    private static int freeRight(int screenWidth, List<AbstractWidget> others) {
        int right = screenWidth - EDGE;
        for (AbstractWidget w : others) {
            if (w.getY() < HEIGHT && w.getX() > screenWidth / 2) right = Math.min(right, w.getX() - GAP);
        }
        return right;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long since = Motion.now() - bornAt;
        float in = Motion.out(Motion.progress(since, 0, WAIT, DROP));
        float glint = (since - WAIT - DROP) / (float) GLINT;
        // Pointing at it sends the light across once more: a plate that answers can be pressed.
        if (glint > 1f && hover() > 0.02f && hover() < 0.98f) glint = hover();
        boolean still = Motion.reduced();
        g.pose().pushMatrix();
        g.pose().translate(getX(), still ? 0f : (in - 1f) * (HEIGHT + 2) + hover());
        Kit.plate(g, 0, -4, width, HEIGHT + 4, still ? in : 1f, Kit.BOTTOM, still || glint < 0f || glint > 1f ? -1f : glint);
        Kit.plateText(g, text, 10, 5, still ? in : 1f, Type.LEFT);
        g.pose().popMatrix();
        focusBrackets(g);
        handleCursor(g);
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        UpdateNotice.openPage(screen);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!active || !visible || !event.isSelection()) return false;
        UpdateNotice.openPage(screen);
        return true;
    }
}
