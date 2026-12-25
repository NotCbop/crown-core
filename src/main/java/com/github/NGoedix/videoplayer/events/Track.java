package com.github.NGoedix.videoplayer.events;

import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Icon;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.kit.Kit;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.Games;
import net.minecraft.client.gui.GuiGraphics;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** The evening as a route: the pictures of its games on their own checker tiles, joined in the order they were played. */
final class Track {

    /**
     * @param game  a game id, or "" for a stop that is not a game
     * @param icon  the picture of a stop that is not a game
     * @param joined drawn as the next station after the one before; false leaves a gap
     */
    record Stop(String id, String game, String icon, String title, boolean joined) {
        static Stop game(String id) {
            return new Stop(id, id, "", Games.name(id), true);
        }
    }

    static final int HEIGHT = 24;
    private static final int TILE = 20;
    private static final int PITCH = 23;
    private static final int BREAK = 7;

    private final Map<String, Motion.Glide> grown = new HashMap<>();

    static int width(List<Stop> stops) {
        int w = TILE;
        for (int i = 1; i < stops.size(); i++) w += PITCH + (stops.get(i).joined() ? 0 : BREAK);
        return stops.isEmpty() ? 0 : w;
    }

    /**
     * @param selected ids of the stops that are lit: the view and the game can both be on
     * @param cards    name the stop under the pointer on a card, for pages without a line of text for it
     * @return the title of the stop under the pointer, or ""
     */
    String paint(GuiGraphics g, List<Stop> stops, int x, int y, List<String> selected, Consumer<String> choose, Hits hits, boolean cards, float alpha) {
        String near = "";
        int cx = x;
        for (int i = 0; i < stops.size(); i++) {
            Stop s = stops.get(i);
            if (i > 0) {
                cx += PITCH + (s.joined() ? 0 : BREAK);
                if (s.joined()) Draw.rect(g, cx - PITCH + TILE - 1, y + 10, PITCH - TILE + 2, 2, Ink.a(alpha, Ink.CREAM));
            }
            boolean on = selected.contains(s.id());
            boolean over = hits.add(cx - 1, y - 2, PITCH, TILE + 5, () -> choose.accept(s.id()),
                    () -> on || !cards ? null : new Hits.Tip(s.title(), Ink.GOLD, List.of()));
            if (over) near = s.title();
            float k = grown.computeIfAbsent(s.id(), id -> new Motion.Glide(260f, on ? 1f : 0f)).to(on ? 1f : over ? 0.4f : 0f);
            g.pose().pushMatrix();
            g.pose().translate(cx, y + (Motion.reduced() ? (on ? 2f : 0f) : k * 2f));
            tile(g, s, on, alpha);
            g.pose().popMatrix();
        }
        return near;
    }

    private static void tile(GuiGraphics g, Stop s, boolean on, float alpha) {
        Games.Game game = Games.of(s.game());
        int rgb = game != null ? game.rgb() : Ink.DEEP;
        if (on) {
            int line = Ink.a(alpha, Ink.GOLD_OUTLINE);
            Kit.cut(g, -2, -2, TILE + 4, TILE + 4, 2, Kit.DIAGONAL, line, line);
            Kit.cut(g, -1, -1, TILE + 2, TILE + 2, 2, Kit.DIAGONAL, Ink.a(alpha, Ink.GOLD_LIGHT), Ink.a(alpha, Ink.GOLD_WARM));
        } else {
            int line = Ink.a(alpha, Ink.dark(rgb, 0.68f));
            Kit.cut(g, 0, 0, TILE, TILE, 2, Kit.DIAGONAL, line, line);
        }
        if (game != null) {
            game.drawChecker(g, 1, 1, TILE - 2, TILE - 2, 0f, alpha);
            game.drawIcon(g, 2, 2, 16, alpha);
        } else {
            Draw.rect(g, 1, 1, TILE - 2, TILE - 2, Ink.a(alpha, on ? Ink.BRIGHT : Ink.light(Ink.ROYAL, 0.08f)), Ink.a(alpha, on ? Ink.ROYAL : Ink.DEEP));
            Icon.large(g, s.icon(), 2, 2, alpha);
        }
    }
}
