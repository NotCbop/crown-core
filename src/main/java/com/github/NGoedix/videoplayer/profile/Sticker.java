package com.github.NGoedix.videoplayer.profile;

import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.web.PlayerProfile.GameAverage;
import com.github.NGoedix.videoplayer.web.PlayerProfile.HistoryEntry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

/**
 * One achievement and the sticker of the pack that stands for it.
 *
 * @param art  file under {@code stickers/icon}, or a whole path for the one game without a sticker; {@code w x h} texels
 * @param rule how to get it, one sentence without a full stop
 */
record Sticker(String id, String name, String art, int w, int h, String rule, Function<Career, Progress> progress) {

    /** @param note where it happened, "" when there is nothing to say */
    record Progress(int have, int need, String note) {
        boolean done() {
            return have >= need;
        }
    }

    static final List<Sticker> RESULTS = List.of(
            once("top_ten", "Cloud nine", "reach_for_the_sky", 36, 20, "Finish an event in the top ten", h -> h.place() <= 10),
            once("podium", "Podium", "ace_of_diamonds", 34, 50, "Be one of the best three players of an event", h -> h.place() <= 3),
            once("top_team", "Top team", "ace_of_hearts", 34, 50, "Be on the team with the most coins", h -> h.teamPlace() == 1),
            once("first", "Number one", "ace_of_spades", 34, 50, "Be the best player of an event", h -> h.place() == 1),
            new Sticker("full_deck", "Full deck", "full_deck", 58, 60, "Collect all three aces", Sticker::aces),
            once("finalist", "Finalist", "dodger", 20, 20, "Play in the Dodgebolt final", Career::finalist),
            once("champion", "Champion", "dynamighty", 36, 33, "Win the Dodgebolt final", HistoryEntry::champion),
            count("on_fire", "On fire", "therminator", 16, 18, "Finish in the top ten three times in a row", 3, c -> c.topTenRun),
            count("blast_off", "Blast off", "blast_off", 20, 20, "Climb 15 places from one event to the next", 15, c -> c.climb));

    static final List<Sticker> FIGHTS = List.of(
            best("kills_5", "Take five", "sniper", 20, 20, "Get 5 kills in one event", 5, HistoryEntry::kills),
            best("kills_10", "Ten down", "swordsman", 34, 37, "Get 10 kills in one event", 10, HistoryEntry::kills),
            count("kills_50", "Heavyweight", "boxer", 18, 20, "Get 50 kills over your career", 50, c -> c.profile.kills()),
            new Sticker("danger", "Dangerous", "soft_verge", 20, 19, "Have 20 kills or more, and more kills than deaths", Sticker::danger),
            best("bait", "Bait", "bait", 36, 20, "Fall 15 times in one event and still finish it", 15, HistoryEntry::deaths),
            best("coins_3000", "Party time", "sky_high", 20, 20, "Earn 3,000 coins in one event", 3000, HistoryEntry::coins),
            count("coins_10000", "Treasure", "pirate", 23, 20, "Earn 10,000 coins over your career", 10_000, c -> c.profile.coins()),
            count("carry", "Heavy lifter", "weightlifting", 36, 20, "Bring in 30% of your team's coins on average", 30,
                    c -> (int) Math.round(c.profile.carry())),
            count("mvp", "Too cool", "daredevil", 20, 20, "Hold the record for coins in one event", 1, c -> c.has("event_mvp") ? 1 : 0));

    static final List<Sticker> LIFE = List.of(
            count("events_1", "First steps", "movement_player", 20, 20, "Play your first event", 1, c -> c.profile.events()),
            count("events_5", "Regular", "hardcore", 36, 36, "Play 5 events", 5, c -> c.profile.events()),
            count("events_10", "Veteran", "world_traveller", 36, 33, "Play 10 events", 10, c -> c.profile.events()),
            count("same_team", "Loyal", "bffs", 36, 36, "Play for the same team twice", 2, c -> c.sameTeam),
            count("teams_5", "Zoo keeper", "best_pet_owner", 20, 20, "Play for 5 different teams", 5, c -> c.teams),
            new Sticker("record", "Big catch", "the_catch", 52, 36, "Reach the all-time top ten of any game",
                    c -> new Progress(c.recordGame.isEmpty() ? 0 : 1, 1, c.recordGame.isEmpty() ? "" : "Among the best in " + Games.name(c.recordGame))));

    /** Counted by this computer during play, so only its owner has them. */
    static final List<Sticker> DEEDS = List.of(
            count("wipe", "Slam dunk", "tactical_dunk", 19, 19, "Finish off a whole team with yours", 1, c -> c.deeds == null ? 0 : c.deeds.wipes()),
            count("clutch", "Ice cold", "soft_serve", 20, 36, "Win a round as the last one of your team", 1, c -> c.deeds == null ? 0 : c.deeds.clutches()),
            count("flawless", "High five", "team_building", 20, 20, "Win a round without losing anyone", 1, c -> c.deeds == null ? 0 : c.deeds.flawless()));

    /** One per game of the event, by game id. */
    static final Map<String, Sticker> GAMES = new LinkedHashMap<>();
    static final List<Sticker> ALL = new ArrayList<>();

    static {
        game("ar", "ace_race", 20, 20);
        game("bb", "battle_box", 18, 20);
        game("bbf", "bingo_but_fast", 18, 18);
        game("bm", "build_mart", 20, 20);
        game("gr", "grid_runners", 20, 20);
        game("hitw", "hole_in_the_wall", 20, 20);
        game("md", "meltdown", 18, 18);
        game("pkt", "parkour_tag", 20, 20);
        game("pkw", "parkour_warrior", 19, 19);
        GAMES.put("sg", specialist("sg", "_fonts/game_icons/game_survival_games", 16, 16));
        game("skb", "sky_battle", 18, 20);
        game("tgttos", "tgttos", 18, 20);
        ALL.addAll(RESULTS);
        ALL.addAll(FIGHTS);
        ALL.addAll(LIFE);
        ALL.addAll(DEEDS);
        ALL.addAll(GAMES.values());
    }

    String path() {
        return art.indexOf('/') < 0 ? "stickers/icon/" + art : art;
    }

    boolean has(Career c) {
        return progress.apply(c).done();
    }

    private static void game(String game, String art, int w, int h) {
        GAMES.put(game, specialist(game, art + "_player", w, h));
    }

    private static Sticker specialist(String game, String art, int w, int h) {
        return new Sticker("game_" + game, Games.name(game), art, w, h,
                "Play it twice and average 10% more coins than others do", c -> specialist(c.game(game)));
    }

    /** Half the way is playing it often enough, the other half the average. */
    private static Progress specialist(GameAverage a) {
        if (a == null) return new Progress(0, 2, "");
        int good = a.strength() >= 1.1 ? 1 : 0;
        return new Progress((a.played() >= 2 ? 1 : 0) + good, 2, "");
    }

    private static Sticker count(String id, String name, String art, int w, int h, String rule, int need, ToIntFunction<Career> have) {
        return new Sticker(id, name, art, w, h, rule, c -> new Progress(have.applyAsInt(c), need, ""));
    }

    private static Sticker once(String id, String name, String art, int w, int h, String rule, Predicate<HistoryEntry> match) {
        return new Sticker(id, name, art, w, h, rule, c -> {
            HistoryEntry when = c.first(match);
            return new Progress(when == null ? 0 : 1, 1, when == null ? "" : "In " + when.event().name());
        });
    }

    private static Sticker best(String id, String name, String art, int w, int h, String rule, int need, ToIntFunction<HistoryEntry> of) {
        return new Sticker(id, name, art, w, h, rule, c -> {
            HistoryEntry when = c.first(e -> of.applyAsInt(e) >= need);
            return new Progress(c.most(of), need, when == null ? "" : "In " + when.event().name());
        });
    }

    private static Progress aces(Career c) {
        int have = 0;
        for (Sticker s : RESULTS) if (s.art.startsWith("ace_of") && s.has(c)) have++;
        return new Progress(have, 3, "");
    }

    private static Progress danger(Career c) {
        int kills = c.profile.kills();
        boolean ahead = kills > c.profile.deaths();
        return new Progress(ahead ? kills : Math.min(kills, 19), 20, ahead && kills >= 20 ? Type.number(kills) + " kills so far" : "");
    }
}
