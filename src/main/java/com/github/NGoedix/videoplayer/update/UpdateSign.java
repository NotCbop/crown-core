package com.github.NGoedix.videoplayer.update;

import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.kit.widget.CrownButton;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * The gold plate that says a newer CrownCore is out. It hangs on two cords at the top right of the title screen with
 * its two answers hanging off the lower edge; where the game's logo leaves no room for that, it is one flat plate
 * along the top edge instead.
 */
final class UpdateSign extends AbstractContainerWidget {

    /** Half of the game's logo, and room for the splash text sticking out of it. */
    private static final int LOGO_HALF = 128, SPLASH = 72;
    private static final int EDGE = 8;
    private static final int CORD = 9, PLATE = 36, BUTTON = 20;
    private static final long WAIT = 500, DROP = 700, GLINT = 900, RISE = 220;

    /** The sign drops once; coming back from another menu it is simply there. */
    private static long firstSeen;

    private final boolean hanging;
    private final Component title;
    private final Component detail;
    private final CrownButton get;
    private final CrownButton notNow;
    private long leavingAt;

    UpdateSign(Screen screen, int screenWidth) {
        super(0, 0, 10, 10, Component.literal(UpdateNotice.headline() + ". " + UpdateNotice.detail() + "."));
        title = Type.title(UpdateNotice.headline());
        detail = Type.body(UpdateNotice.detail());
        int text = Math.max(Type.width(title), Type.width(detail));
        int full = Math.max(text + 44, 136);
        hanging = screenWidth / 2 + LOGO_HALF + SPLASH + full + EDGE <= screenWidth;
        Runnable open = () -> UpdateNotice.openPage(screen);
        if (hanging) {
            setSize(full, CORD + PLATE + BUTTON - 7);
            setPosition(screenWidth - full - EDGE, 0);
            int y = CORD + PLATE - 7;
            get = CrownButton.enamel(getX() + full - 128, y, 54, "Get it", null, open);
            notNow = CrownButton.enamel(getX() + full - 70, y, 62, BUTTON, Ink.NIGHT, "Not now", null, this::leave);
        } else {
            int w = Math.min(screenWidth, 28 + text + 10 + 48 + 4 + 58 + 8);
            setSize(w, 27);
            setPosition(Math.max(0, screenWidth - w - EDGE), 0);
            get = CrownButton.enamel(getX() + w - 118, 4, 48, 18, Ink.ROYAL, "Get it", null, open);
            notNow = CrownButton.enamel(getX() + w - 66, 4, 58, 18, Ink.NIGHT, "Not now", null, this::leave);
        }
    }

    static void replay() {
        firstSeen = 0;
    }

    private void leave() {
        UpdateNotice.notNow();
        leavingAt = Motion.now();
        get.active = false;
        notNow.active = false;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
        long now = Motion.now();
        if (firstSeen == 0) firstSeen = now;
        float in = Motion.out(Motion.progress(now, firstSeen, WAIT, DROP));
        float out = leavingAt == 0 ? 0f : Motion.in(Motion.progress(now, leavingAt, 0, RISE));
        if (out >= 1f) {
            visible = false;
            return;
        }
        boolean still = Motion.reduced();
        float alpha = still ? in * (1f - out) : 1f;
        if (in <= 0f || alpha <= 0.02f) return;
        float glint = (now - firstSeen - WAIT - DROP * 0.7f) / GLINT;
        g.nextStratum();
        g.pose().pushMatrix();
        if (!still) g.pose().translate(0f, (in - 1f - out) * (height + 6));
        paint(g, alpha, still || glint < 0f || glint > 1f ? -1f : glint);
        get.setArrival(alpha);
        notNow.setArrival(alpha);
        get.render(g, mouseX, mouseY, delta);
        notNow.render(g, mouseX, mouseY, delta);
        g.pose().popMatrix();
    }

    private void paint(GuiGraphics g, float alpha, float glint) {
        int x = getX();
        int quiet = Ink.a(alpha, Ink.mix(Ink.GOLD_OUTLINE, Ink.GOLD_DEEP, 0.45f));
        if (!hanging) {
            Kit.plate(g, x, -2, width, height + 2, alpha, Kit.BOTTOM, glint);
            Icon.large(g, "crown", x + 7, 4, alpha);
            Kit.plateText(g, title, x + 28, 4, alpha, Type.LEFT);
            Type.plain(g, detail, x + 28, 15, quiet, Type.LEFT);
            return;
        }
        cord(g, x + 16, alpha);
        cord(g, x + width - 18, alpha);
        Kit.plate(g, x, CORD, width, PLATE, alpha, Kit.ALL, glint);
        Icon.large(g, "crown", x + 9, CORD + 7, alpha);
        Kit.plateText(g, title, x + 32, CORD + 6, alpha, Type.LEFT);
        Type.plain(g, detail, x + 32, CORD + 17, quiet, Type.LEFT);
    }

    /** Starts well above the screen, so nothing is missing at the top while the sign drops. */
    private void cord(GuiGraphics g, int x, float alpha) {
        g.fill(x - 1, -height, x + 3, CORD + 2, Ink.a(alpha, Ink.GOLD_OUTLINE));
        g.fill(x, -height, x + 2, CORD + 1, Ink.a(alpha, Ink.GOLD_UNDER));
        g.fill(x, -height, x + 1, CORD + 1, Ink.a(alpha, Ink.GOLD_LIGHT));
    }

    @Override
    public List<? extends GuiEventListener> children() {
        return List.of(get, notNow);
    }

    @Override
    protected int contentHeight() {
        return height;
    }

    @Override
    protected double scrollRate() {
        return 0;
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        out.add(NarratedElementType.TITLE, getMessage());
    }
}
