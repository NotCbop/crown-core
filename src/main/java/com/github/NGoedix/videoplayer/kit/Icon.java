package com.github.NGoedix.videoplayer.kit;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Small pictures by meaning ("coin", "skull", "clock"), all taken from the event's pack through {@link Art} (hearts and
 * ping bars from Minecraft itself). Names are listed in the static block; add one there rather than drawing anything.
 */
public final class Icon {

    private static final Map<String, String> PACK = new HashMap<>();
    private static final Map<String, Identifier> VANILLA = new HashMap<>();

    static {
        // fighting
        put("skull", "_fonts/skull");
        put("kills", "_fonts/kills");
        put("swords", "_fonts/kills");
        put("assists", "_fonts/assists");
        put("bow", "_fonts/game_icons/game_dodgebolt");
        put("shield", "shield");
        put("target", "_fonts/circle_full");
        put("ring", "_fonts/circle_empty");
        put("hunter", "_fonts/tagger");
        put("runner", "_fonts/trail_small");
        put("flame", "island_interface/settings/enable_quick_tp");
        put("bomb", "fire_bomb");
        // prizes
        put("coin", "_fonts/coin");
        put("coins", "_fonts/emojis/coins");
        put("star", "_fonts/star");
        put("medal_gold", "_fonts/parkour_warrior/medal_gold");
        put("medal_silver", "_fonts/parkour_warrior/medal_silver");
        put("medal_bronze", "_fonts/parkour_warrior/medal_bronze");
        put("medal", "_fonts/medals");
        put("crown", "_fonts/crown");
        put("crown_points", "_fonts/winner");
        put("trophy", "_fonts/emojis/trophy");
        put("cup", "_fonts/championscore");
        put("gem", "_fonts/gem");
        put("diamond", "_fonts/score_point");
        put("diamond_green", "_fonts/parkour_warrior/point_full");
        put("diamond_empty", "_fonts/parkour_warrior/point_empty");
        put("ticket", "island_interface/misc/ticket");
        put("badges", "_fonts/badges");
        put("clover", "lucky_dip");
        // rules, places and things
        put("clock", "_fonts/time");
        put("hourglass", "_fonts/game_icons/game_sands_of_time");
        put("flag", "_fonts/finish_flag");
        put("flag_empty", "_fonts/empty_flag");
        put("border", "island_interface/settings/show_screen_effects");
        put("ice", "_fonts/game_icons/game_meltdown");
        put("snowflake", "_fonts/game_icons/game_meltdown");
        put("boot", "_fonts/game_icons/game_ace_race");
        put("speed", "island_interface/settings/flight_speed");
        put("wall", "_fonts/game_icons/game_hole_in_the_wall");
        put("castle", "_fonts/castle");
        put("chest", "_fonts/infinibag");
        put("crate", "island_interface/social/session/settings/crate_items");
        put("vault", "locked_safe");
        put("tomb", "_fonts/sot_tomb");
        put("exit", "_fonts/sot_exit");
        put("door", "_fonts/sot_exit");
        put("rocket", "_fonts/rocket");
        put("cart", "_fonts/game_icons/game_build_mart");
        put("egg", "_fonts/chicken");
        put("chicken", "_fonts/game_icons/game_tgttos");
        put("hammer", "_fonts/builds_icon");
        put("frog", "_fonts/frog_gold");
        put("home", "_fonts/home");
        put("dome", "_fonts/dome");
        put("elytra", "_fonts/elytra");
        put("water", "_fonts/wetness");
        put("map", "island_interface/social/session/map_standard");
        // people and media
        put("person", "_fonts/player");
        put("people", "island_interface/social/session/settings/max_players");
        put("teams", "island_interface/social/session/settings/teaming_mode");
        put("activity", "island_interface/settings/activity");
        put("spectator", "_fonts/team/spectator");
        put("freecam", "island_interface/misc/freecam");
        put("camera", "island_interface/settings/show_camera_paths");
        put("film", "island_interface/settings/show_camera_paths");
        put("eye", "island_interface/social/session/make_private");
        put("eye_off", "island_interface/social/session/make_public");
        put("fov", "island_interface/settings/entity_distance");
        put("streamer", "_fonts/emojis/sunglasses");
        put("music", "_fonts/emojis/music_note");
        put("sound", "_fonts/emojis/music_note");
        put("chat", "island_interface/settings/chat_bubble_blue");
        put("nametag", "island_interface/settings/show_nametags");
        put("thumbs_up", "_fonts/emojis/thumbs_up");
        put("thumbs_down", "_fonts/emojis/thumbs_down");
        // interface
        put("gear", "island_interface/misc/settings");
        put("tools", "_fonts/tools");
        put("monitor", "island_interface/settings/show_ui");
        put("wardrobe", "_fonts/wardrobe");
        put("list", "_fonts/quest_log");
        put("search", "island_interface/social/session/browser");
        put("filter", "island_interface/generic/filter");
        put("sort", "island_interface/generic/sort");
        put("refresh", "island_interface/generic/refresh");
        put("reset", "island_interface/generic/reload");
        put("back", "island_interface/generic/back");
        put("close", "island_interface/generic/exit");
        put("info", "_fonts/info_blue");
        put("help", "_fonts/unknown");
        put("lock", "island_interface/generic/locked_red");
        put("website", "island_interface/misc/website");
        put("link", "island_interface/misc/website");
        put("play", "island_interface/misc/play");
        put("compass", "_fonts/navigator_small");
        put("pack", "_fonts/chroma_pack_small");
        put("disconnect", "_fonts/disconnect");
        put("offline", "_fonts/offline");
        put("ready_check", "island_interface/social/session/ready_check");
        put("arrow_left", "island_interface/generic/sticker_previous");
        put("arrow_right", "island_interface/generic/sticker_next");
        put("up", "_fonts/split_up");
        put("down", "_fonts/split_down");
        put("check", "_fonts/accept");
        put("cross", "_fonts/cancel");
        put("plus", "_fonts/plus_small");
        put("trash", "island_interface/generic/cancel");
        put("warning", "_fonts/warning_yellow");
        put("warning_red", "_fonts/warning_red");
        put("warning_blue", "_fonts/warning_blue");
        put("warning_orange", "_fonts/warning_orange");
        for (int i = 1; i <= 5; i++) VANILLA.put("ping_" + i, Identifier.withDefaultNamespace("icon/ping_" + i));
        VANILLA.put("ping_0", Identifier.withDefaultNamespace("icon/ping_unknown"));
        VANILLA.put("heart_empty", Identifier.withDefaultNamespace("hud/heart/container"));
        VANILLA.put("heart", Identifier.withDefaultNamespace("hud/heart/full"));
        VANILLA.put("heart_half", Identifier.withDefaultNamespace("hud/heart/half"));
        VANILLA.put("heart_gold", Identifier.withDefaultNamespace("hud/heart/absorbing_full"));
        VANILLA.put("heart_frozen", Identifier.withDefaultNamespace("hud/heart/frozen_full"));
    }

    private Icon() {}

    private static void put(String name, String path) {
        PACK.put(name, path);
    }

    /** The pack path behind a name, for drawing it at another size with {@link Art#crisp}. */
    public static String path(String name) {
        return PACK.getOrDefault(name, "_fonts/unknown");
    }

    /** In a 9x9 cell, sits on a line of text when drawn at the text's y - 1. */
    public static void draw(GuiGraphics g, String name, float x, float y, float alpha) {
        tinted(g, name, x, y, Ink.a(alpha, Ink.WHITE));
    }

    /** 9x9 multiplied by a colour, e.g. dimmed for something that is over. */
    public static void tinted(GuiGraphics g, String name, float x, float y, int argb) {
        Identifier vanilla = VANILLA.get(name);
        if (vanilla != null) {
            Draw.sprite(g, vanilla, x, y, name.startsWith("ping") ? 10 : 9, name.startsWith("ping") ? 8 : 9, argb);
        } else {
            Art.crisp(g, path(name), x, y, 16, 9f, argb);
        }
    }

    /** At its natural 16x16. */
    public static void large(GuiGraphics g, String name, float x, float y, float alpha) {
        Art.crisp(g, path(name), x, y, 16, 16f, Ink.a(alpha, Ink.WHITE));
    }

    /** Any square cell; stays sharp by snapping to whole texels. */
    public static void sized(GuiGraphics g, String name, float x, float y, float cell, float alpha) {
        Art.crisp(g, path(name), x, y, 16, cell, Ink.a(alpha, Ink.WHITE));
    }

    /** 16x16 medal for the first three places; the ordinal in warm white for the rest. */
    public static void place(GuiGraphics g, int place, float x, float y, float alpha, int surface) {
        if (place >= 1 && place <= 3) {
            large(g, place == 1 ? "medal_gold" : place == 2 ? "medal_silver" : "medal_bronze", x, y, alpha);
        } else if (place > 0) {
            Type.on(g, Type.title(Type.ordinal(place)), x + 8, y + 4, Ink.a(alpha, Ink.CREAM), surface, Type.CENTER);
        }
    }
}
