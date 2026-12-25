package com.github.NGoedix.videoplayer.settings;

import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/** Runs one demo scene in the world with a strip that says so, and tidies up afterwards. */
public final class HudTrial {

    /** A scene that opens a screen of its own does so within this many ticks. */
    private static final int SCREEN_TICKS = 5;

    private static Scenes.Scene scene;
    private static Screen back;
    private static boolean hadScreen;
    private static int ticks;
    private static long startedAt;
    private static long stoppedAt;
    private static String words = "";

    private HudTrial() {}

    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> tick(mc));
        HudRenderCallback.EVENT.register((g, delta) -> strip(g));
        CrownState.onLeave(() -> {
            scene = null;
            back = null;
        });
    }

    /** True when a real event would be painted over. */
    static boolean realEvent() {
        return CrownState.known() && !Demo.active();
    }

    /** @param returnTo where stopping leads back to */
    static void start(Scenes.Offer chosen, Screen returnTo) {
        scene = chosen.scene();
        back = returnTo;
        words = chosen.name();
        ticks = 0;
        hadScreen = false;
        startedAt = Motion.now();
        Minecraft.getInstance().setScreen(null);
    }

    private static void tick(Minecraft mc) {
        if (scene == null || mc.player == null) return;
        if (ticks++ == 0) {
            Scenes.start(scene.id());
            return;
        }
        if (mc.screen != null && ticks <= SCREEN_TICKS) hadScreen = true;
        // The scene was a page and has been closed: there is nothing left to stop by hand.
        else if (hadScreen && mc.screen == null) stop();
    }

    /** Ends the scene; {@link CrownState#clear} brings the real event back. @return false when nothing was running */
    public static boolean stop() {
        if (scene == null) return false;
        scene = null;
        stoppedAt = Motion.now();
        Demo.stop();
        Minecraft.getInstance().setScreen(back);
        back = null;
        return true;
    }

    /** Sticks out of the left edge just above the bottom, where neither the HUD's panels nor the hotbar are. */
    private static void strip(GuiGraphics g) {
        long now = Motion.now();
        float p = scene != null ? Motion.out(Motion.progress(now, startedAt, 150, 480))
                : 1f - Motion.in(Motion.progress(now, stoppedAt, 0, 220));
        if (words.isEmpty() || p <= 0.02f) return;
        Draw.resetClips();
        var title = Type.title("Showing " + words);
        var hint = Type.body("Press Esc to stop");
        int w = Math.max(Type.width(title), Type.width(hint)) + 40, h = 27;
        g.nextStratum();
        g.pose().pushMatrix();
        g.pose().translate(Motion.reduced() ? 0f : (p - 1f) * 28f, g.guiHeight() - h - 8);
        Kit.panel(g, -6, 0, w + 6, h, Ink.NIGHT, p, 4, Kit.TR, false);
        Kit.plate(g, -6, 0, 28, h, p, Kit.NONE, -1f);
        Icon.large(g, "play", 3, 5, p);
        Type.on(g, title, 28, 5, Ink.a(p, Ink.CREAM), Ink.NIGHT, Type.LEFT);
        Type.on(g, hint, 28, 15, Ink.a(p, Ink.quietOn(Ink.NIGHT)), Ink.NIGHT, Type.LEFT);
        g.pose().popMatrix();
    }
}
