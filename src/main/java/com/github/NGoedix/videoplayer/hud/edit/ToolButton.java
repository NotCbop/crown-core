package com.github.NGoedix.videoplayer.hud.edit;

import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownWidget;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;

/** A small enamel button of the tool strip: a word, or an arrow for undo and redo. What it does shows in the strip. */
final class ToolButton extends CrownWidget {

    static final int H = 16;

    private final String hint;
    private final Runnable action;
    /** The word on it, or null for the arrow. */
    private String word;
    private boolean mirrored;
    private int rgb = Ink.ROYAL;
    private long pressedAt;

    private ToolButton(int w, String word, String hint, Runnable action) {
        super(0, 0, w, H, hint);
        this.word = word;
        this.hint = hint;
        this.action = action;
    }

    static ToolButton word(String word, String hint, Runnable action) {
        return new ToolButton(Math.max(H, Type.width(Type.title(word)) + 12), word, hint, action);
    }

    /** The pack's back arrow; mirrored it reads as "again". */
    static ToolButton arrow(boolean mirrored, String hint, Runnable action) {
        ToolButton b = new ToolButton(18, null, hint, action);
        b.mirrored = mirrored;
        return b;
    }

    String hint() {
        return hint;
    }

    /** Another word and colour in the same place, e.g. while it asks for a second click. */
    void face(String word, int rgb) {
        this.word = word;
        this.rgb = rgb;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        float a = alphaIn * (active ? 1f : 0.45f), h = hover();
        int surface = Ink.light(rgb, 0.14f * h);
        g.pose().pushMatrix();
        g.pose().translate(getX(), getY() + (Motion.now() - pressedAt < 110 ? 1f : 0f));
        Kit.panel(g, 0, 0, width, H, surface, a, 2, Kit.DIAGONAL, false);
        if (word != null) Type.on(g, Type.title(word), width / 2f, 4, Ink.a(a, Ink.CREAM), surface, Type.CENTER);
        else arrow(g, a);
        g.pose().popMatrix();
        handleCursor(g);
    }

    private void arrow(GuiGraphics g, float a) {
        if (!mirrored) {
            Icon.sized(g, "back", 2, 1, 14, a);
            return;
        }
        float px = Art.screenPixels(g), s = Math.max(1f, (float) Math.floor(14f / 16f * px + 0.38f)) / px;
        float in = Math.round((14f - 16f * s) / 2f * px) / px;
        g.pose().pushMatrix();
        g.pose().translate(2 + in, 1 + in);
        g.pose().scale(s, s);
        g.blit(RenderPipelines.GUI_TEXTURED, Art.pack(Icon.path("back")), 0, 0, 16f, 0f, 16, 16, -16, 16, 16, 16, Ink.a(a, Ink.WHITE));
        g.pose().popMatrix();
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        pressedAt = Motion.now();
        action.run();
    }
}
