package com.github.NGoedix.videoplayer.loading;

import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.Games;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import java.util.concurrent.ThreadLocalRandom;

/**
 * The title card between the hub and a game, asked for by the plugin ({@code loadscreen;<seconds>;<title>;<subtitle>;<game>}
 * on {@code crown:play}, {@code loadscreen off} ends it early). This class keeps the time and the video behind it
 * ({@link LoadingClips}); {@link TitleCard} draws the composition.
 *
 * <p>The strip at the bottom fills over the given time, then the screen fades out by itself, so a lost "off" can never
 * trap anybody behind it.</p>
 */
@Environment(EnvType.CLIENT)
public final class LoadingScreen {

    private static final int FADE_IN_MS = 350;
    private static final int FADE_OUT_MS = 500;
    private static final int HOLD_AFTER_FULL_MS = 350;
    private static final int DEMO_MS = 14_000;
    /** Clip folders named differently from the pack's file for the game. */
    private static final String FINALE_CLIPS = "dodge_bolt";

    private static TitleCard card;
    private static long startMs;
    private static int durationMs;
    private static long hideStartMs;
    private static boolean clipsActive;
    /** A demo put it up, not the server. */
    private static boolean pretend;

    private LoadingScreen() {}

    public static void register() {
        // Registered after every other HUD layer (see ClientHandler), so this covers them.
        HudRenderCallback.EVENT.register((g, delta) -> render(g));
        CrownState.onLeave(LoadingScreen::finish);
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onClear() {
                endDemo();
            }
        });
        LastResults.register();
        for (Games.Game game : Games.ALL) {
            Scenes.add("loading." + game.id(), "Loading screen, " + game.name(), () -> demo(game.id(), true));
        }
        Scenes.add("loading.first", "Loading screen before anyone has coins", () -> {
            Demo.start("ar");
            Demo.roster().forEach(m -> m.coins = 0);
            Demo.push();
            show("", "", "ar", DEMO_MS);
            pretend = true;
        });
        Scenes.add("loading.unknown", "Loading screen for something else", () -> demo("", true));
        Scenes.add("loading.empty", "Loading screen without event data", () -> demo("skb", false));
    }

    private static void demo(String game, boolean event) {
        if (event) Demo.start(game);
        else Demo.stop();
        LastResults.pretend(game, 3);
        show(game.isEmpty() ? "Opening ceremony" : "", "", game, DEMO_MS);
        pretend = true;
    }

    /** Takes a pretend one away at once, for the next scene. One from the server stays. */
    public static void endDemo() {
        if (pretend) finish();
    }

    public static boolean isShowing() {
        return card != null;
    }

    /**
     * Starts (or restarts) the screen. A blank title means the game's own name; an unknown game shows the crown. The
     * game's bundled clips, or the {@code hub} ones, play in grey behind it. Client thread only.
     */
    public static void show(String title, String subtitle, String gameId, int millis) {
        Games.Game game = Games.of(gameId);
        String folder = game == null ? "hub" : game.kind() == Games.Kind.FINALE ? FINALE_CLIPS : game.file();
        clipsActive = LoadingClips.start(folder);
        pretend = false;
        durationMs = Math.max(1000, millis);
        startMs = Motion.now();
        hideStartMs = 0L;
        card = new TitleCard(game, title == null ? "" : title.trim(), subtitle == null ? "" : subtitle.trim(),
                startMs, ThreadLocalRandom.current().nextInt(1000));
    }

    /** Ends it early with the usual fade. Safe to call when nothing is showing. */
    public static void hide() {
        if (card != null && hideStartMs == 0L) hideStartMs = Motion.now();
    }

    private static void finish() {
        card = null;
        pretend = false;
        if (clipsActive) LoadingClips.stop();
        clipsActive = false;
    }

    private static void render(GuiGraphics g) {
        if (card == null) return;
        long now = Motion.now(), elapsed = now - startMs;
        if (hideStartMs == 0L && elapsed >= durationMs + HOLD_AFTER_FULL_MS) hideStartMs = startMs + durationMs + HOLD_AFTER_FULL_MS;

        float alpha = fadeIn(elapsed), leaving = 0f;
        if (hideStartMs != 0L) {
            leaving = (now - hideStartMs) / (float) FADE_OUT_MS;
            if (leaving >= 1f) {
                finish();
                return;
            }
            // It may be dismissed while still fading in: never get brighter than it was.
            alpha = Math.min(fadeIn(hideStartMs - startMs), 1f - Motion.smooth(leaving));
        }
        if (alpha <= 0.01f) return;

        Draw.resetClips();
        int w = g.guiWidth(), h = g.guiHeight();
        int rgb = card.colour();
        Draw.rect(g, 0, 0, w, h, Ink.a(alpha, Ink.mix(Ink.NIGHT, Ink.dark(rgb, 0.45f), 0.6f)), Ink.a(alpha, Ink.INK));
        if (clipsActive && LoadingClips.render(g, w, h, alpha, now)) {
            Draw.rect(g, 0, 0, w, h, Ink.a(alpha * 0.10f, Ink.INK), Ink.a(alpha * 0.28f, Ink.INK));
        }

        // Laid out in "stage" units of whole screen pixels, so it fills the screen the same way at every GUI scale.
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        int unit = stageUnit((int) Math.round(w * guiScale), (int) Math.round(h * guiScale), (int) Math.round(guiScale));
        float k = (float) (unit / guiScale);
        g.pose().pushMatrix();
        g.pose().scale(k, k);
        card.draw(g, (int) Math.ceil(w / k), (int) Math.ceil(h / k), now, elapsed / (float) durationMs, leaving, alpha);
        g.pose().popMatrix();
    }

    /**
     * Screen pixels per stage unit. The player's GUI scale is used when it gives the card a sensible size, a bigger or
     * smaller one otherwise: a title card made of tiny lettering is no title card.
     */
    private static int stageUnit(int pixelsW, int pixelsH, int guiScale) {
        int most = Math.max(1, Math.min(pixelsW / 420, pixelsH / 236));
        int least = Math.max(1, Math.min(most, Math.round(pixelsH / 340f)));
        return Math.clamp(guiScale, least, most);
    }

    private static float fadeIn(long elapsed) {
        return Motion.smooth(Ink.clamp01(elapsed / (float) FADE_IN_MS));
    }
}
