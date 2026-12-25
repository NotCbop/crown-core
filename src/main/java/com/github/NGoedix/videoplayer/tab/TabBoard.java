package com.github.NGoedix.videoplayer.tab;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.loading.LoadingScreen;
import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Crown's player list while Tab is held. The mixin only keeps the game's own list away; the drawing hangs on the HUD
 * callback, because the way out still has to be drawn after the key is released.
 */
public final class TabBoard {

    static final long EXIT_MS = 160;

    private static final Ladder LADDER = new Ladder();
    private static final Motion.Glide COVERING = new Motion.Glide(320f, 0f);
    private static boolean open;
    private static long openedAt;
    private static long closedAt;
    private static long pinnedUntil;
    private static boolean broken;

    private TabBoard() {}

    public static void register() {
        // After everything else on the HUD, so no panel lies on top of the list.
        var last = Draw.id("player_list");
        HudRenderCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, last);
        HudRenderCallback.EVENT.register(last, (g, delta) -> frame(g));
        // The order it recalls when it opens must not be another event's, or a demo's.
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onClear() {
                pinnedUntil = 0;
                LADDER.forget();
            }
        });
        TabDemo.register();
    }

    /** True when Crown's list takes the place of the game's own. */
    public static boolean replaces() {
        return wanted();
    }

    /** The list is on screen or on its way out. */
    public static boolean visible() {
        return open || Motion.now() - closedAt < EXIT_MS;
    }

    /** 0..1: how far the rest of the HUD has made room for the list. */
    public static float covering() {
        return COVERING.to(open ? 1f : 0f);
    }

    static Crowd crowd() {
        return LADDER.crowd();
    }

    /** Keeps the list open without the key, for the demo scenes. */
    static void pin(long ms) {
        pinnedUntil = Motion.now() + ms;
        LADDER.forget();
        open = false;
        closedAt = 0;
    }

    private static boolean wanted() {
        return !broken && CrownConfig.tabList.get() && CrownState.known() && !LoadingScreen.isShowing();
    }

    private static void frame(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || !wanted()) {
            open = false;
            closedAt = 0;
            return;
        }
        long now = Motion.now();
        boolean hold = mc.options.keyPlayerList.isDown() || now < pinnedUntil;
        if (hold && !open) {
            openedAt = now;
            LADDER.opened(now);
        } else if (!hold && open) {
            closedAt = now;
        }
        open = hold;
        if (!visible()) return;
        try {
            LADDER.render(g, new Wipe(now, openedAt, open ? -1 : closedAt));
        } catch (RuntimeException e) {
            // Give the game its own list back rather than failing every frame of an event.
            broken = true;
            Reference.LOGGER.error("The player list failed and was switched off", e);
        }
    }
}
