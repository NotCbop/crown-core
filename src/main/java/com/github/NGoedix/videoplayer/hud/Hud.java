package com.github.NGoedix.videoplayer.hud;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.loading.LoadingScreen;
import com.github.NGoedix.videoplayer.media.ServerMedia;
import com.github.NGoedix.videoplayer.recap.Recap;
import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.tab.TabBoard;
import com.mojang.blaze3d.platform.Window;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Draws every {@link HudPiece} at its place, with the shared entrance and exit. */
public final class Hud {

    private static final int EDGE = 4;
    private static final List<HudPiece> PIECES = new ArrayList<>();
    private static final Map<HudPiece, Motion.Glide> SHOWN = new HashMap<>();
    private static final Map<HudPiece, Boolean> BROKEN = new HashMap<>();
    /** Top of the game's own panel in the lower right corner (GUI px), as of the last frame. */
    private static float cornerTop = Float.MAX_VALUE;
    /** Set while the layout editor is open: it draws the pieces itself. */
    public static boolean editing;

    private Hud() {}

    public static void add(HudPiece piece) {
        PIECES.add(piece);
    }

    public static List<HudPiece> pieces() {
        return PIECES;
    }

    public static void register() {
        HudRenderCallback.EVENT.register((g, delta) -> render(g));
    }

    /** Scale a piece ends up with: its own times the overall HUD size, fitted to the screen. */
    public static float scale(HudPiece piece) {
        return HudLayout.of(piece).scale * CrownConfig.hudScale.get() / 100f * fit();
    }

    /**
     * Pieces are drawn for a screen 640 wide. On a larger GUI scale they would cover the game, so they step down there,
     * by whole screen pixels to keep the pixel art even.
     */
    public static float fit() {
        Window window = Minecraft.getInstance().getWindow();
        int gui = window.getGuiScale();
        int pixel = Math.min(gui, Math.max(2, window.getWidth() / 640));
        return (float) pixel / gui;
    }

    public static float left(HudPiece piece, int guiW) {
        return left(piece, piece.width(), guiW);
    }

    static float left(HudPiece piece, int width, int guiW) {
        return EDGE + HudLayout.of(piece).x * Math.max(0f, guiW - 2 * EDGE - width * scale(piece));
    }

    public static float top(HudPiece piece, int guiH) {
        return EDGE + HudLayout.of(piece).y * Math.max(0f, guiH - EDGE - piece.bottomMargin() - piece.height() * scale(piece));
    }

    /** The anchors that put the piece's top left corner at {@code left, top}. */
    public static void moveTo(HudPiece piece, float left, float top, int guiW, int guiH) {
        HudLayout.Place p = HudLayout.of(piece);
        float roomX = guiW - 2 * EDGE - piece.width() * scale(piece);
        if (roomX > 0.5f) p.x = Math.max(0f, Math.min(1f, (left - EDGE) / roomX));
        // The margin depends on where the piece is now: beside the hotbar or over it.
        float roomY = guiH - EDGE - piece.bottomMargin() - piece.height() * scale(piece);
        if (roomY > 0.5f) p.y = Math.max(0f, Math.min(1f, (top - EDGE) / roomY));
    }

    private static void render(GuiGraphics g) {
        Draw.resetClips();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || editing) return;
        boolean list = TabBoard.covering() > 0.5f;
        boolean covered = !CrownConfig.hud.get() || LoadingScreen.isShowing() || ReplayPlayer.active() || list
                || mc.getDebugOverlay().showDebugScreen();
        long now = Motion.now();
        cornerTop = Float.MAX_VALUE;
        for (HudPiece piece : PIECES) {
            if (BROKEN.containsKey(piece)) continue;
            try {
                boolean want = !covered && HudLayout.of(piece).on && piece.wanted() && !stepsAside(piece, g);
                Motion.Glide glide = SHOWN.computeIfAbsent(piece, k -> new Motion.Glide(420f, 0f));
                float p = glide.fade(want ? 1f : 0f);
                if (p <= 0.02f) continue;
                draw(g, piece, p, now, false);
                if (want && piece.game() != null && HudLayout.of(piece).x > 0.9f && HudLayout.of(piece).y > 0.9f) {
                    cornerTop = Math.min(cornerTop, top(piece, g.guiHeight()));
                }
            } catch (RuntimeException e) {
                // Switch one broken piece off for the session instead of crashing somebody's event.
                BROKEN.put(piece, true);
                Reference.LOGGER.error("HUD piece '" + piece.id + "' failed and was switched off", e);
            }
        }
        // Over the pieces, and not used up behind the loading screen or the player list where nobody could read them.
        if (mc.screen == null && !LoadingScreen.isShowing() && !list) Notices.render(g);
    }

    /**
     * The results band needs the whole screen for itself until it has folded away, and a picture from the event whatever
     * lies under it.
     */
    private static boolean stepsAside(HudPiece piece, GuiGraphics g) {
        if (Recap.playing() && !piece.id.startsWith("recap")) return true;
        float s = scale(piece), x = left(piece, g.guiWidth()), y = top(piece, g.guiHeight());
        return ServerMedia.covers(x, y, piece.width() * s, piece.height() * s) || underOpenChat(x, y + piece.height() * s, g.guiHeight());
    }

    /** The opened chat is twice as tall and would lie over whatever is at the left; nobody can read both. */
    private static boolean underOpenChat(float x, float bottom, int guiH) {
        Minecraft mc = Minecraft.getInstance();
        if (!(mc.screen instanceof ChatScreen)) return false;
        int chatBottom = guiH - 40;
        return x < ChatComponent.getWidth(mc.options.chatWidth().get()) + 8
                && bottom > chatBottom - ChatComponent.getHeight(mc.options.chatHeightFocused().get());
    }

    /** Where the lower right corner is taken from downwards; the scoreboard stays above it. */
    public static float cornerTop() {
        return cornerTop;
    }

    /** An anchor in the free room lands anywhere; resting between two screen pixels makes lines and letters uneven. */
    public static float onScreenPixel(float gui) {
        float px = Minecraft.getInstance().getWindow().getGuiScale();
        return Math.round(gui * px) / px;
    }

    /** Draws one piece at its place. {@code p} is how far it has arrived. */
    public static void draw(GuiGraphics g, HudPiece piece, float p, long now, boolean preview) {
        float s = scale(piece);
        float x = onScreenPixel(left(piece, g.guiWidth())), y = onScreenPixel(top(piece, g.guiHeight()));
        HudLayout.Place place = HudLayout.of(piece);
        float slide = Motion.reduced() ? 0f : (1f - p) * 14f;
        // in from the nearest side edge, or from above/below for centred pieces
        if (place.x < 0.34f) x -= slide;
        else if (place.x > 0.66f) x += slide;
        else y += place.y < 0.5f ? -slide : slide;
        // Minecraft compares every element with those already drawn in its stratum: each piece gets its own, so they don't add up.
        g.nextStratum();
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(s, s);
        try {
            if (preview) piece.renderPreview(g, p, now);
            else piece.render(g, p, now);
        } finally {
            g.pose().popMatrix();
        }
    }
}
