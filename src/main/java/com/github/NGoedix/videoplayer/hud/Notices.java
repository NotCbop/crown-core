package com.github.NGoedix.videoplayer.hud;

import com.github.NGoedix.videoplayer.killfeed.KillFeedRenderer;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Sfx;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.loading.LoadingScreen;
import com.github.NGoedix.videoplayer.media.ServerMedia;
import com.github.NGoedix.videoplayer.moments.Moments;
import com.github.NGoedix.videoplayer.recap.Recap;
import com.github.NGoedix.videoplayer.scoreboard.BroadcastBoard;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;

import java.util.ArrayDeque;
import java.util.Deque;

/** Short messages that slide in at the top right for a few seconds: a replay was saved, a record fell, an update is out. */
public final class Notices {

    private static final int HEIGHT = 30, TOP = 8;
    private static final long STAY = 4600, IN = 420, OUT = 240;

    private record Notice(String icon, String title, String text) {}

    private static final Deque<Notice> QUEUE = new ArrayDeque<>();
    private static Notice current;
    private static long shownAt;
    private static long drawnAt;

    private Notices() {}

    public static void register() {
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) ->
                ScreenEvents.afterRender(screen).register((s, g, mx, my, d) -> render(g)));
    }

    /** @param icon a name from {@code kit.Icon}; both texts are one short line */
    public static void push(String icon, String title, String text) {
        Notice notice = new Notice(icon, title, text);
        Minecraft.getInstance().execute(() -> {
            if (notice.equals(current) || QUEUE.contains(notice)) return; // the same news twice in a row is noise
            QUEUE.addLast(notice);
            while (QUEUE.size() > 4) QUEUE.removeFirst();
        });
    }

    /** How far down the top right corner is taken (GUI px), 0 while nothing is there. The kill feed goes below it. */
    public static float bottom() {
        long now = Motion.now();
        boolean there = current != null && now - drawnAt < 300 && now - shownAt < IN + STAY;
        return there ? top() + (HEIGHT + 6) * Hud.fit() : 0f;
    }

    private static float top() {
        Minecraft mc = Minecraft.getInstance();
        float usual = TOP * Hud.fit();
        return mc.player == null || mc.screen != null && !(mc.screen instanceof ChatScreen) ? usual
                : Math.max(usual, KillFeedRenderer.belowEffects(mc.player) + 4);
    }

    /** Under a loading picture nobody would see it, and in the layout editors it would lie on what is being moved. */
    private static boolean hidden() {
        Minecraft mc = Minecraft.getInstance();
        return Hud.editing || BroadcastBoard.editing || mc.getOverlay() != null || mc.screen instanceof LevelLoadingScreen
                || mc.player != null && mc.getDebugOverlay().showDebugScreen();
    }

    /** One thing at a time asks for attention in the game. On a page the news is an answer to what was just pressed. */
    private static boolean busy(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null && !(mc.screen instanceof ChatScreen)) return false;
        return LoadingScreen.isShowing() || Recap.playing() || Moments.showing()
                || ServerMedia.covers(g.guiWidth() - 120, top(), 110, HEIGHT);
    }

    /** Called by the HUD when no screen is open, and after every screen. */
    static void render(GuiGraphics g) {
        if (hidden()) return;
        long now = Motion.now();
        // Time nobody could see it does not count.
        if (current != null && now - drawnAt > 300) shownAt += now - drawnAt;
        drawnAt = now;
        if (current != null && now - shownAt > IN + STAY + OUT) current = null;
        if (current == null) {
            if (QUEUE.isEmpty() || busy(g)) return;
            current = QUEUE.removeFirst();
            shownAt = now;
            Sfx.ui("update_available");
        }
        float in = Motion.out(Motion.progress(now, shownAt, 0, IN));
        float out = Motion.in(Motion.progress(now, shownAt, IN + STAY, OUT));
        float a = in * (1f - out);
        float s = Hud.fit();
        int room = (int) (g.guiWidth() / s) - 16 - 44;
        Component title = Type.fit(current.title(), Type.TITLE, room), text = Type.fit(current.text(), FontDescription.DEFAULT, room);
        int w = Math.max(Type.width(title), Type.width(text)) + 44;
        g.nextStratum();
        g.pose().pushMatrix();
        g.pose().scale(s, s);
        g.pose().translate(Hud.onScreenPixel(g.guiWidth() / s - w - 6) + (Motion.reduced() ? 0f : (1f - in + out) * 30f), top() / s);
        Kit.panel(g, 0, 0, w, HEIGHT, Ink.ROYAL, a);
        Kit.plate(g, -4, 4, 26, 22, a, Kit.DIAGONAL, -1f);
        Icon.large(g, current.icon(), 1, 7, a);
        Type.on(g, title, 29, 6, Ink.a(a, Ink.WHITE), Ink.ROYAL, Type.LEFT);
        Type.on(g, text, 29, 17, Ink.a(a, Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.LEFT);
        g.pose().popMatrix();
    }
}
