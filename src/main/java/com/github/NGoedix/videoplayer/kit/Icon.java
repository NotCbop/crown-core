package com.github.NGoedix.videoplayer.kit;

import net.minecraft.client.gui.GuiGraphics;

import java.util.Map;

import static java.util.Map.entry;

/** Small 16x16 pictures by meaning ("coin", "clock"), all from the event's pack through {@link Art}. */
public final class Icon {

    private static final Map<String, String> PACK = Map.ofEntries(
            entry("bow", "_fonts/game_icons/game_dodgebolt"),
            entry("check", "_fonts/accept"),
            entry("clock", "_fonts/time"),
            entry("coin", "_fonts/coin"),
            entry("crown", "_fonts/crown"),
            entry("crown_points", "_fonts/winner"),
            entry("dome", "_fonts/dome"),
            entry("flag", "_fonts/finish_flag"),
            entry("home", "_fonts/home"),
            entry("kills", "_fonts/kills"),
            entry("map", "island_interface/social/session/map_standard"),
            entry("medal", "_fonts/medals"),
            entry("medal_gold", "_fonts/parkour_warrior/medal_gold"),
            entry("medal_silver", "_fonts/parkour_warrior/medal_silver"),
            entry("medal_bronze", "_fonts/parkour_warrior/medal_bronze"),
            entry("person", "_fonts/player"),
            entry("search", "island_interface/social/session/browser"),
            entry("star", "_fonts/star"),
            entry("unknown", "_fonts/unknown"));

    private Icon() {}

    /** In a 9x9 cell; sits on a line of text when drawn at the text's y - 1. */
    public static void draw(GuiGraphics g, String name, float x, float y, float alpha) {
        sized(g, name, x, y, 9f, alpha);
    }

    /** At its natural 16x16. */
    public static void large(GuiGraphics g, String name, float x, float y, float alpha) {
        sized(g, name, x, y, 16f, alpha);
    }

    /** In any square cell; stays sharp by snapping to whole texels. */
    public static void sized(GuiGraphics g, String name, float x, float y, float cell, float alpha) {
        Art.crisp(g, PACK.get(name), x, y, 16, cell, Ink.a(alpha, Ink.WHITE));
    }
}
