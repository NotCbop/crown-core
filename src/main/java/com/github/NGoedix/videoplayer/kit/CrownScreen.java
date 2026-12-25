package com.github.NGoedix.videoplayer.kit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;

/**
 * Base of every CrownCore screen: Crown's faceted blue backdrop (or a veil over the world), the gold title plate
 * hanging from the top edge, one entrance for everything, and Esc going back to where you came from.
 * Subclasses add widgets in {@link #build()} and paint in {@link #paint}.
 */
public abstract class CrownScreen extends Screen {

    /** PAGE is opaque, VEIL lets the world through (menus you open mid-event), CLEAR paints nothing. */
    public enum Backdrop { PAGE, VEIL, CLEAR }

    protected final Screen parent;
    private final Backdrop backdrop;
    private long openedAt;
    private float plateGlint = -1f;

    protected CrownScreen(String title, Screen parent, Backdrop backdrop) {
        super(Component.literal(title));
        this.parent = parent;
        this.backdrop = backdrop;
    }

    @Override
    public void added() {
        openedAt = Motion.now();
        Sfx.ui("ui_open");
    }

    @Override
    protected final void init() {
        if (openedAt == 0) openedAt = Motion.now();
        build();
    }

    /** Create and place widgets; runs again on every resize. */
    protected abstract void build();

    /** Paint the page under its widgets. */
    protected abstract void paint(GuiGraphics g, int mouseX, int mouseY, long now);

    /** Anything that goes over the widgets, e.g. a hovering card. */
    protected void paintOver(GuiGraphics g, int mouseX, int mouseY, long now) {}

    @Override
    public final void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        Draw.resetClips();
        long now = Motion.now();
        paint(g, mouseX, mouseY, now);
        super.render(g, mouseX, mouseY, delta);
        paintOver(g, mouseX, mouseY, now);
    }

    /** Eased 0..1 of the n-th part to arrive; use it for alpha and with {@link Motion#lerp} for short slides. */
    public final float arrive(int part) {
        return Motion.out(Motion.progress(Motion.now(), openedAt, part * 45L, 520));
    }

    public final long openedAt() {
        return openedAt;
    }

    // ---- shared furniture ----

    /**
     * The page title on a gold plate hanging from the top of the screen, left of centre. Returns the y where content
     * may start.
     */
    protected final int titlePlate(GuiGraphics g, int x) {
        return titlePlate(g, getTitle().getString(), x);
    }

    protected final int titlePlate(GuiGraphics g, String title, int x) {
        float p = arrive(0);
        Component t = Type.title(title);
        int w = Type.width(t) * 2 + 30, h = 31;
        g.pose().pushMatrix();
        g.pose().translate(0f, Motion.reduced() ? 0f : (p - 1f) * h);
        float since = (Motion.now() - openedAt - 350) / 900f;
        plateGlint = since >= 0f && since <= 1f && !Motion.reduced() ? since : -1f;
        Kit.plate(g, x, -2, w, h, 1f, Kit.BOTTOM, plateGlint);
        Type.draw(g, t, x + 15, 4, 2f, Ink.solid(Ink.GOLD_OUTLINE), Ink.GOLD_LIGHT, Type.LEFT);
        g.pose().popMatrix();
        return h + 6;
    }

    /** One quiet line of help along the bottom edge. */
    protected final void footnote(GuiGraphics g, String text) {
        Type.on(g, Type.fit(text, FontDescription.DEFAULT, width - 28), 14, height - 14, Ink.a(arrive(3), Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.LEFT);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
        float in = Math.min(1f, (Motion.now() - openedAt) / 160f);
        switch (backdrop) {
            case PAGE -> page(g, width, height, 1f);
            case VEIL -> {
                if (minecraft.level == null) {
                    page(g, width, height, 1f);
                } else {
                    renderBlurredBackground(g);
                    veil(g, width, height, in);
                }
            }
            case CLEAR -> {}
        }
    }

    /** Crown's backdrop: royal blue enamel cut by two broad beams of light, darker towards the lower corners. */
    public static void page(GuiGraphics g, int w, int h, float alpha) {
        Draw.rect(g, 0, 0, w, h, Ink.a(alpha, 0x1B57D2), Ink.a(alpha, 0x133F9F));
        int beam = Ink.a(alpha * 0.16f, 0x7FB2FF), beamLow = Ink.a(0.02f * alpha, 0x7FB2FF);
        float lean = h * 0.55f;
        Draw.quad(g, w * 0.60f + lean, 0, beam, w * 0.86f + lean, 0, beam, w * 0.86f - lean * 0.3f, h, beamLow, w * 0.60f - lean * 0.3f, h, beamLow);
        Draw.quad(g, w * 0.92f + lean, 0, beam, w * 0.97f + lean, 0, beam, w * 0.97f - lean * 0.3f, h, beamLow, w * 0.92f - lean * 0.3f, h, beamLow);
        Draw.quad(g, w * 0.04f + lean, 0, beam, w * 0.16f + lean, 0, beam, w * 0.16f - lean * 0.3f, h, beamLow, w * 0.04f - lean * 0.3f, h, beamLow);
        int low = Ink.a(alpha * 0.55f, 0x0E2F7C);
        Draw.poly(g, low, 0, h * 0.62f, w * 0.26f, h, 0, h);
        Draw.poly(g, low, w, h * 0.55f, w, h, w * 0.72f, h);
    }

    /** The same blue as a veil: the world stays recognisable but quiet. */
    public static void veil(GuiGraphics g, int w, int h, float alpha) {
        Draw.rect(g, 0, 0, w, h, Ink.a(alpha * 0.62f, 0x0E2660), Ink.a(alpha * 0.82f, 0x0A1B49));
        int beam = Ink.a(alpha * 0.10f, 0x7FB2FF), none = Ink.a(0f, 0x7FB2FF);
        float lean = h * 0.55f;
        Draw.quad(g, w * 0.58f + lean, 0, beam, w * 0.84f + lean, 0, beam, w * 0.84f - lean * 0.3f, h, none, w * 0.58f - lean * 0.3f, h, none);
    }

    @Override
    public void onClose() {
        Sfx.ui("ui_close");
        minecraft.setScreen(parent);
    }

    /** Opens another page; its Esc comes back here. */
    protected final void go(Screen next) {
        minecraft.setScreen(next);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
