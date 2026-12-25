package com.github.NGoedix.videoplayer.kit.widget;

import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** A button: a gold plate for the one thing you are most likely to want, coloured enamel for the rest. */
public class CrownButton extends CrownWidget {

    private final String icon;
    private final boolean gold;
    private final int rgb;
    private final Runnable action;
    private long pressedAt;
    private long glintAt;
    private boolean wasHovered;
    private String spoken;

    private CrownButton(int x, int y, int w, int h, String label, String icon, boolean gold, int rgb, Runnable action) {
        super(x, y, w, h, label);
        this.icon = icon;
        this.gold = gold;
        this.rgb = rgb;
        this.action = action;
    }

    /** @param icon a name from {@code kit.Icon} or null */
    public static CrownButton gold(int x, int y, int w, String label, String icon, Runnable action) {
        return new CrownButton(x, y, w, 20, label, icon, true, Ink.GOLD, action);
    }

    public static CrownButton enamel(int x, int y, int w, String label, String icon, Runnable action) {
        return new CrownButton(x, y, w, 20, label, icon, false, Ink.ROYAL, action);
    }

    public static CrownButton enamel(int x, int y, int w, int h, int rgb, String label, String icon, Runnable action) {
        return new CrownButton(x, y, w, h, label, icon, false, rgb, action);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = Motion.now();
        float h = hover();
        if (isHovered() && !wasHovered && active) glintAt = now;
        wasHovered = isHovered();
        float a = alphaIn * (active ? 1f : 0.55f);
        boolean down = now - pressedAt < 110;
        g.pose().pushMatrix();
        g.pose().translate(getX(), getY() + (down ? 1f : Motion.reduced() ? 0f : -h));
        int surface;
        if (gold) {
            float t = (now - glintAt) / 700f;
            Kit.plate(g, 0, 0, width, height, a, Kit.DIAGONAL, t <= 1f && !Motion.reduced() ? t : -1f);
            surface = Ink.GOLD;
        } else {
            surface = Ink.light(rgb, 0.12f * h);
            Kit.panel(g, 0, 0, width, height, surface, a, 3, Kit.DIAGONAL, width > 60);
        }
        String label = getMessage().getString();
        int iw = icon == null ? 0 : (label.isEmpty() ? 16 : 20);
        Component text = label.isEmpty() ? Component.empty() : Type.fit(label, Type.TITLE, width - iw - 2);
        int tw = Type.width(text);
        int left = (width - tw - iw) / 2, ty = (height - 8) / 2 + (gold ? 0 : 0);
        if (icon != null) Icon.large(g, icon, left - 1, (height - 16) / 2f, a);
        if (gold) Kit.plateText(g, text, left + iw, ty, a, Type.LEFT);
        else Type.on(g, text, left + iw, ty, Ink.a(a, Ink.textOn(rgb)), surface, Type.LEFT);
        g.pose().popMatrix();
        focusBrackets(g);
        handleCursor(g);
    }

    /** What the narrator says for a button that is only a picture. */
    public CrownButton spoken(String words) {
        spoken = words;
        return this;
    }

    @Override
    protected MutableComponent createNarrationMessage() {
        return spoken == null ? super.createNarrationMessage() : wrapDefaultNarrationMessage(Component.literal(spoken));
    }

    private void press() {
        pressedAt = Motion.now();
        action.run();
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        press();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!active || !visible || !((InputWithModifiers) event).isSelection()) return false;
        playDownSound(net.minecraft.client.Minecraft.getInstance().getSoundManager());
        press();
        return true;
    }
}
