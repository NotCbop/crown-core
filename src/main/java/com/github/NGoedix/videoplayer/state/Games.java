package com.github.NGoedix.videoplayer.state;

import com.github.NGoedix.videoplayer.kit.Art;
import com.github.NGoedix.videoplayer.kit.Draw;
import com.github.NGoedix.videoplayer.kit.Ink;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Every Crown game: its short id (what the server uses), its name, and its icon, logo and colour from the event's pack. */
public final class Games {

    public enum Kind { MOVEMENT, PVP, TEAM, FINALE }

    /**
     * @param file  name of the logo and icon in the pack ({@code _fonts/<file>}, {@code _fonts/game_icons/game_<file>})
     * @param strip name of the pack's checkered colour strip ({@code games/<strip>_anim}), "" when it has none
     * @param rgb   the game's colour, the lighter one of that strip
     */
    public record Game(String id, String name, String file, String strip, Kind kind, int rgb) {
        /** The 16x16 icon, sharp in a cell of any size. */
        public void drawIcon(GuiGraphics g, float x, float y, float cell, float alpha) {
            Art.crisp(g, "_fonts/game_icons/game_" + file, x, y, 16, cell, Ink.a(alpha, Ink.WHITE));
        }

        /**
         * The game's lettered logo, centred in a box of 124:76. The picture is 170x118 with empty margins; the widest
         * drawings reach a little over the box.
         */
        public void drawLogo(GuiGraphics g, float x, float y, float w, float h, float alpha) {
            float sx = w / 124f, sy = h / 76f;
            Art.crisp(g, Art.pack("_fonts/" + file), x - 10 * sx, y - 7 * sy, 13, 19, 146, 82, 170, 118, 146 * sx, 82 * sy, Ink.a(alpha, Ink.WHITE));
        }

        /** The game's own checker pattern in its two tones, 1 texel = 1 GUI pixel; {@code scroll} moves it along. */
        public void drawChecker(GuiGraphics g, int x, int y, int w, int h, float scroll, float alpha) {
            if (strip.isEmpty()) {
                Draw.rect(g, x, y, w, h, Ink.a(alpha, rgb), Ink.a(alpha, Ink.dark(rgb, 0.15f)));
            } else {
                Draw.tile(g, Art.pack("games/" + strip + "_anim"), 32, 32, 8, x, y, w, h, scroll, scroll, Ink.a(alpha, Ink.WHITE));
            }
        }
    }

    public static final List<Game> ALL = new ArrayList<>();
    private static final Map<String, Game> BY_ID = new HashMap<>();

    static {
        add(new Game("ar", "Ace Race", "ace_race", "ace_race", Kind.MOVEMENT, 0x1BA226));
        add(new Game("bb", "Battle Box", "battle_box", "battle_box", Kind.PVP, 0xFC7C14));
        add(new Game("bbf", "Bingo But Fast", "bingo_but_fast", "bingo", Kind.TEAM, 0x1266C5), "bingo");
        add(new Game("bm", "Build Mart", "build_mart", "build_mart", Kind.TEAM, 0x00B372));
        add(new Game("gr", "Grid Runners", "grid_runners", "grid_runners", Kind.TEAM, 0xDE6BFF));
        add(new Game("hitw", "Hole in the Wall", "hole_in_the_wall", "hitw", Kind.MOVEMENT, 0x803AB1));
        add(new Game("md", "Meltdown", "meltdown", "meltdown", Kind.PVP, 0xFF5400));
        add(new Game("pkt", "Parkour Tag", "parkour_tag", "parkour_tag", Kind.MOVEMENT, 0x8883F5));
        add(new Game("pkw", "Parkour Warrior", "parkour_warrior", "parkour_warrior", Kind.MOVEMENT, 0x00A3CC));
        add(new Game("skb", "Sky Battle", "sky_battle", "sky_battle", Kind.PVP, 0x14D7FB), "sb");
        add(new Game("sg", "Survival Games", "survival_games", "survival_games", Kind.PVP, 0xB71D1D));
        add(new Game("sot", "Sands of Time", "sands_of_time", "sands_of_time", Kind.TEAM, 0xFF30A0));
        add(new Game("tgttos", "TGTTOSAWAF", "tgttos", "tgttos", Kind.MOVEMENT, 0x703521), "tgttosawaf");
        add(new Game("rsr", "Rocket Spleef Rush", "rocket_spleef", "rocket_spleef_rush", Kind.PVP, 0xFE708E), "rs", "rocket_spleef_rush");
        add(new Game("rrr", "Railroad Rush", "railroad_rush", "railroad_rush", Kind.TEAM, 0xAF5E00), "rr");
        add(new Game("db", "Dodgebolt", "dodgebolt", "", Kind.FINALE, 0xB7304B), "dodge_bolt");
    }

    private Games() {}

    private static void add(Game game, String... aliases) {
        ALL.add(game);
        BY_ID.put(game.id(), game);
        BY_ID.put(game.file(), game);
        for (String a : aliases) BY_ID.put(a, game);
    }

    /** By id, alias or full name ("skb", "sky_battle", "Sky Battle"); null when unknown. */
    public static Game of(String id) {
        if (id == null) return null;
        String key = id.trim().toLowerCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        Game game = BY_ID.get(key);
        if (game != null || key.isEmpty()) return game;
        for (Game g : ALL) if (g.name().equalsIgnoreCase(id.trim())) return g;
        return null;
    }

    public static String name(String id) {
        Game game = of(id);
        return game == null ? (id == null ? "" : id) : game.name();
    }
}
