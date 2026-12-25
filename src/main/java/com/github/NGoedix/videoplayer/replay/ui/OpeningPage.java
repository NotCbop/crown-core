package com.github.NGoedix.videoplayer.replay.ui;

import com.github.NGoedix.videoplayer.kit.CrownScreen;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader;
import com.github.NGoedix.videoplayer.replay.play.ReplayPlayer;
import com.github.NGoedix.videoplayer.state.Games;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * What is on screen while a replay is put together: the game's own colours and logo, and a strip of film that fills up.
 * Painted over whichever screen the game shows meanwhile, because joining the replay's world goes through several.
 */
final class OpeningPage {

    private static final int FRAMES = 14;
    /** The replay picked from the list, null when something else opened one. */
    private static ReplayHeader header;
    private static final Motion.Glide SHOWN = new Motion.Glide(300f, 0f);

    private OpeningPage() {}

    static void register() {
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> ScreenEvents.afterRender(screen).register((s, g, mx, my, d) -> {
            if (ReplayPlayer.opening()) paint(g, s.width, s.height);
        }));
    }

    static void about(ReplayHeader h) {
        header = h;
        SHOWN.snap(0f);
    }

    private static void paint(GuiGraphics g, int w, int h) {
        Draw.resetClips();
        g.nextStratum();
        CrownScreen.page(g, w, h, 1f);
        Games.Game game = header == null ? null : Games.of(header.game);
        int band = Math.min(96, h * 2 / 5), top = h / 2 - band / 2 - 18;
        float scroll = Motion.reduced() ? 0f : (Motion.now() % 640_000L) / 100f;
        g.fill(0, top - 2, w, top + band + 2, Ink.solid(Ink.dark(game == null ? Ink.ROYAL : game.rgb(), 0.72f)));
        Pieces.checker(g, game, 0, top, w, band, 0, Kit.NONE, scroll, 1f);
        if (game != null) game.drawLogo(g, w / 2f - 124, top + band / 2f - 76, 248, 152, 1f);
        else Icon.sized(g, "film", w / 2f - 24, top + band / 2f - 24, 48, 1f);

        int y = top + band + 16, frame = Math.min(16, (w - 40) / FRAMES), x = (w - FRAMES * frame) / 2;
        film(g, x, y, frame, SHOWN.to(ReplayPlayer.loading()));
        String what = header == null ? "" : Words.name(header);
        if (!what.isEmpty()) Type.on(g, Type.title(what), w / 2f, y + 24, Ink.solid(Ink.CREAM), Ink.ROYAL, Type.CENTER);
        Type.on(g, Type.body(ReplayPlayer.loadingText()), w / 2f, y + (what.isEmpty() ? 26 : 38), Ink.solid(Ink.quietOn(Ink.ROYAL)), Ink.ROYAL, Type.CENTER);
        if (h > 230) Type.on(g, Type.body("Esc to go back"), 14, h - 14, Ink.solid(Ink.quietOn(Ink.ROYAL)), Ink.DEEP, Type.LEFT);
    }

    private static void film(GuiGraphics g, int x, int y, int frame, float share) {
        int w = FRAMES * frame, dark = Ink.solid(0x0A1536);
        Kit.cut(g, x - 3, y - 4, w + 6, 20, 2, Kit.DIAGONAL, dark, dark);
        for (int i = 0; i < FRAMES; i++) {
            int fx = x + i * frame;
            g.fill(fx + 1, y, fx + frame - 1, y + 12, Ink.solid(Ink.DEEP));
            float fill = Ink.clamp01(share * FRAMES - i);
            if (fill > 0f) Draw.rect(g, fx + 1, y, (frame - 2) * fill, 12, Ink.solid(Ink.GOLD_LIGHT), Ink.solid(Ink.GOLD_WARM));
            for (int hole = 0; hole < 2; hole++) {
                int hx = fx + 2 + hole * frame / 2;
                g.fill(hx, y - 3, hx + 3, y - 1, Ink.solid(Ink.quietOn(Ink.ROYAL)));
                g.fill(hx, y + 13, hx + 3, y + 15, Ink.solid(Ink.quietOn(Ink.ROYAL)));
            }
        }
    }

    /** Forgets what was opened once it plays, so the next one from elsewhere does not wear its colours. */
    static void done() {
        if (!ReplayPlayer.opening() && Minecraft.getInstance().screen instanceof ReplayDesk) header = null;
    }
}
