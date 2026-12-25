package com.github.NGoedix.videoplayer.web;

import com.github.NGoedix.videoplayer.state.Teams;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A small made-up archive (three events and one still to come, forty invented players) that goes through the same maths as
 * the real one. The same every time, so screenshots can be compared.
 */
public final class SampleArchive {

    private static final String[] NAMES = {
            "BriskOtter", "Maplewick", "NovaTrail", "CopperFinch", "Tidewell", "PixelHarbor", "QuietLynx", "Emberlane",
            "JunoFable", "RiverStitch", "MossyKeel", "CinderPop", "AtlasPine", "VelvetMoth", "OakAndIvy", "ZephyrBean",
            "LanternFox", "SaltyHeron", "PebbleJay", "Marrowind", "DuskSparrow", "FigNewtonian", "GlassRobin", "HollowReed",
            "IndigoCrab", "JollyBadger", "KiteString", "LemonQuartz", "MistyWren", "NimbusCat", "OrchidWolf", "PaperComet",
            "QuartzToad", "RustyAcorn", "SilverNewt", "ThistleBee", "UmberGoose", "VioletYeti", "WillowDrake", "YarrowElk"};
    /** What a typical player earns in each game. */
    private static final Map<String, Integer> TYPICAL = Map.ofEntries(Map.entry("ar", 210), Map.entry("bb", 260), Map.entry("bbf", 240),
            Map.entry("bm", 300), Map.entry("gr", 280), Map.entry("hitw", 230), Map.entry("md", 290), Map.entry("pkt", 250),
            Map.entry("pkw", 270), Map.entry("sg", 310), Map.entry("skb", 320), Map.entry("tgttos", 220));
    private static final Set<String> FIGHTS = Set.of("bb", "md", "sg", "skb");

    private static final Map<String, Raw.Player> PEOPLE = new LinkedHashMap<>();
    private static final List<Raw.Event> EVENTS = new ArrayList<>();
    private static final Map<String, Raw.Results> RESULTS = new HashMap<>();

    static {
        for (String name : NAMES) {
            String id = "sample-" + name;
            PEOPLE.put(id, new Raw.Player(id, name, UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8)), false));
        }
        event("sample-1", "Crown Championship 1", LocalDate.of(2026, 9, 5), "", 3, "ar", "bb", "sg", "tgttos", "pkw", "skb", "bm", "md");
        event("sample-2", "Crown Championship 2: Spooktacular", LocalDate.of(2026, 10, 24), "halloween", 3, "skb", "gr", "ar", "pkt", "bb", "hitw", "bbf", "sg");
        event("sample-3", "Crown Championship 3: Christmas Carnage", LocalDate.of(2026, 12, 19), "christmas", 3, "ar", "bm", "md", "skb", "bb", "hitw", "gr", "pkt");
        event("sample-4", "Crown Championship 4", LocalDate.of(2027, 1, 30), "", 0);
    }

    private static final League LEAGUE = new League(false, EVENTS, RESULTS, PEOPLE, Map.of());
    private static final List<EventInfo> LIST = EVENTS.reversed().stream().map(Raw.Event::info).toList();
    private static final List<PlayerProfile> BOARD = LEAGUE.leaderboard();
    private static final GameRecords RECORDS = LEAGUE.records();
    private static final Map<String, EventDetail> DETAILS = new HashMap<>();
    private static final Map<String, PlayerProfile> PROFILES = new ConcurrentHashMap<>();

    static {
        for (Raw.Event e : EVENTS) {
            String id = e.info().id();
            DETAILS.put(id, new Standings(e, RESULTS.getOrDefault(id, Raw.Results.NONE)).detail(PEOPLE));
        }
    }

    private SampleArchive() {}

    public static List<EventInfo> events() {
        return LIST;
    }

    /** Null for an id it does not have. */
    public static EventDetail event(String id) {
        return id == null ? null : DETAILS.get(id);
    }

    /** A sample player, or for anyone else a good one's career under the asked name, so "my profile" has something in it. */
    public static PlayerProfile profile(UUID uuid, String name) {
        return PROFILES.computeIfAbsent(uuid + "/" + name, key -> {
            String id = League.find(PEOPLE, Set.of(), uuid, name);
            if (!id.isEmpty()) return LEAGUE.profile(id);
            PlayerProfile p = BOARD.get(2);
            return new PlayerProfile(p.playerId(), uuid, name == null ? p.name() : name, p.mini(), p.community(), p.events(), p.counted(),
                    p.gamesPlayed(), p.bestPlace(), p.wins(), p.coins(), p.average(), p.kills(), p.deaths(), p.kd(), p.tracksKills(),
                    p.carry(), p.games(), p.history(), p.teams(), p.barScore(), p.tier(), p.rank(), p.rankOf(), p.boardRank(),
                    p.badges(), p.customBadges());
        });
    }

    public static List<PlayerProfile> leaderboard() {
        return BOARD;
    }

    public static GameRecords records() {
        return RECORDS;
    }

    /** @param winnerRounds rounds the champions won in the final; 0 leaves the event unplayed */
    private static void event(String id, String name, LocalDate date, String theme, int winnerRounds, String... games) {
        Random random = new Random(id.hashCode());
        List<String> order = new ArrayList<>(PEOPLE.keySet());
        Collections.shuffle(order, random);
        Map<String, List<String>> roster = new LinkedHashMap<>();
        for (Teams.Look team : Teams.all()) {
            int from = (team.number() - 1) * 4;
            roster.put(team.id(), List.copyOf(order.subList(from, from + 4)));
        }
        Map<String, Map<String, Integer>> scores = new LinkedHashMap<>();
        Map<String, Raw.Kd> kd = new HashMap<>();
        for (String game : games) {
            Map<String, Integer> all = new HashMap<>();
            for (String p : order) {
                double coins = TYPICAL.get(game) * skill(p, game) * (0.75 + 0.5 * random.nextDouble());
                all.put(p, (int) Math.round(coins / 5) * 5);
                if (!FIGHTS.contains(game)) continue;
                Raw.Kd old = kd.getOrDefault(p, Raw.Kd.NONE);
                kd.put(p, new Raw.Kd(old.kills() + (int) (random.nextDouble() * 4.5 * skill(p, game)), old.deaths() + 1 + random.nextInt(3)));
            }
            scores.put(game, all);
        }
        boolean played = winnerRounds > 0;
        int rows = scores.size() * order.size() + kd.size();
        Raw.Event draft = new Raw.Event(info(id, name, date, theme, games, null, played), roster, rows);
        Raw.Results results = new Raw.Results(scores, kd, Map.of());
        Dodgebolt last = null;
        if (played) {
            List<TeamResult> best = new Standings(draft, results).detail(PEOPLE).teams();
            TeamResult a = best.get(0), b = best.get(1);
            last = new Dodgebolt(a.teamId(), a.name(), winnerRounds, b.teamId(), b.name(), random.nextInt(winnerRounds));
            RESULTS.put(id, results);
        }
        EVENTS.add(new Raw.Event(info(id, name, date, theme, games, last, played), roster, rows));
    }

    private static EventInfo info(String id, String name, LocalDate date, String theme, String[] games, Dodgebolt last, boolean played) {
        return new EventInfo(id, name, date, Source.dateText(date), "Season 1", true, false, theme, List.of(games), last, played, true);
    }

    /** Between 0.5 and 1.6, steady for a player with a leaning per game. */
    private static double skill(String player, String game) {
        return 0.55 + 0.75 * new Random(player.hashCode() * 31L).nextDouble() + 0.3 * new Random((player + game).hashCode() * 17L).nextDouble();
    }
}
