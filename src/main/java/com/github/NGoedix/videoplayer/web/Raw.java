package com.github.NGoedix.videoplayer.web;

import com.github.NGoedix.videoplayer.state.Teams;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The website's own tables, parsed. Everything derived from them is worked out in {@link Standings} and {@link League}. */
final class Raw {

    record Player(String id, String name, UUID uuid, boolean community) {
        /** For an id the player table does not have (yet); a server-made id carries the uuid. */
        static Player missing(String id) {
            return new Player(id, "Unknown player", id.startsWith("mc_") ? uuidOf(id.substring(3)) : null, true);
        }
    }

    /** @param roster colour id to player ids; {@code rows} how many result rows the website has for the event */
    record Event(EventInfo info, Map<String, List<String>> roster, int rows) {
        /** The same event as if it were still to come. */
        Event unplayed() {
            EventInfo i = info;
            return new Event(new EventInfo(i.id(), i.name(), i.date(), i.dateText(), i.season(), i.canon(), i.mini(), i.theme(), i.games(),
                    null, false, i.tracksKills()), roster, 0);
        }
    }

    record Kd(int kills, int deaths) {
        static final Kd NONE = new Kd(0, 0);
    }

    /** @param games game id to player id to coins; {@code totals} the event totals that win over the sum of the games */
    record Results(Map<String, Map<String, Integer>> games, Map<String, Kd> kd, Map<String, Integer> totals) {
        static final Results NONE = new Results(Map.of(), Map.of(), Map.of());
    }

    private static final Map<String, Map<String, String>> SEASONAL = Map.of(
            "halloween", Map.of("red", "Red Ravens", "orange", "Orange Oozes", "yellow", "Mustard Mummies",
                    "lime", "Lime Liches", "green", "Green Goblins", "cyan", "Cyan Centipedes", "aqua", "Aqua Abominations",
                    "blue", "Blue Banshees", "purple", "Violet Vampires", "pink", "Fuchsia Frankensteins"),
            "christmas", Map.of("red", "Red Reindeer", "orange", "Ginger Breadmen", "yellow", "Yellow Yetis",
                    "lime", "Mint Mistletoes", "green", "Emerald Elves", "cyan", "Teal Turkeys", "aqua", "Cerulean Candy Canes",
                    "blue", "Sapphire Santas", "purple", "Purple Penguins", "pink", "Pink Presents"));

    private Raw() {}

    /** "" for a theme without its own team names, which is how the website treats one too. */
    static String theme(String theme) {
        return SEASONAL.containsKey(theme) ? theme : "";
    }

    static String teamName(String theme, String team) {
        String name = SEASONAL.getOrDefault(theme, Map.of()).get(team);
        return name != null ? name : Teams.look(team).name();
    }

    /** The website's "blue-bats" as the mod's "blue". */
    static String colour(String team) {
        int dash = team.indexOf('-');
        return dash > 0 ? team.substring(0, dash) : team;
    }

    /** Reads both ways the website writes a uuid; null when it is neither. */
    static UUID uuidOf(String text) {
        String hex = text == null ? "" : text.replace("-", "").trim();
        if (!hex.matches("[0-9a-fA-F]{32}")) return null;
        return new UUID(Long.parseUnsignedLong(hex.substring(0, 16), 16), Long.parseUnsignedLong(hex.substring(16), 16));
    }
}
