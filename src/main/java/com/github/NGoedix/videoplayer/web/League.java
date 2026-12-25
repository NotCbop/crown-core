package com.github.NGoedix.videoplayer.web;

import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToIntFunction;

/**
 * Careers over many events: all main events, or all minis for players who never were in a main one. The two never mix.
 * Follows the website's rules step by step (Bar Score included), because players compare the two.
 */
final class League {

    private static final int TOP = 10;

    /** A player's Bar Score so far: a mean in which later events of a season weigh more. */
    private static final class Bar {
        double sum, weight;

        double score() {
            return sum / weight;
        }
    }

    /** What the Bar Score of one event is made of, before the strength of the field. */
    record BarEvent(double average, double spread, double closeness, double field) {}

    private static final class Career {
        int events, counted, gamesPlayed, coins, kills, deaths, wins, bestPlace;
        int mostCoins, mostKills, mostDeaths;
        double carrySum;
        int carryEvents;
        boolean tracksKills;
    }

    private final boolean mini;
    private final Map<String, Raw.Player> people;
    private final Map<String, List<PlayerProfile.Badge>> customBadges;
    /** Played events of this league, oldest first. */
    private final List<Standings> played = new ArrayList<>();
    private final Map<String, Career> careers = new LinkedHashMap<>();
    private final Career most = new Career();
    private final Map<String, Bar> bars = new LinkedHashMap<>();
    private final Map<String, BarEvent> barEvents = new HashMap<>();
    /** Everyone's average per game, to tell a strong game from one that simply pays more. */
    private final Map<String, Double> usual = new HashMap<>();
    private final List<Double> scores;
    private final List<Double> boardScores;

    League(boolean mini, Collection<Raw.Event> events, Map<String, Raw.Results> results, Map<String, Raw.Player> people,
           Map<String, List<PlayerProfile.Badge>> customBadges) {
        this.mini = mini;
        this.people = people;
        this.customBadges = customBadges;
        for (Raw.Event e : events) {
            if (e.info().mini() == mini && e.info().played()) {
                played.add(new Standings(e, results.getOrDefault(e.info().id(), Raw.Results.NONE)));
            }
        }
        played.sort(Comparator.comparing(s -> s.info.date() == null ? LocalDate.EPOCH : s.info.date()));
        Set<String> mainPlayers = mainPlayers(events);
        for (Standings s : played) {
            for (String p : new LinkedHashSet<>(s.field)) {
                if (mainPlayers.contains(p) != mini && s.has(p)) add(careers.computeIfAbsent(p, x -> new Career()), s, p);
            }
        }
        for (Career c : careers.values()) {
            most.events = Math.max(most.events, c.events);
            most.coins = Math.max(most.coins, c.coins);
            most.kills = Math.max(most.kills, c.kills);
            most.deaths = Math.max(most.deaths, c.deaths);
            most.mostCoins = Math.max(most.mostCoins, c.mostCoins);
            most.mostKills = Math.max(most.mostKills, c.mostKills);
            most.mostDeaths = Math.max(most.mostDeaths, c.mostDeaths);
        }
        usualScores();
        if (!mini) barScores();
        scores = bars.values().stream().map(Bar::score).toList();
        boardScores = bars.entrySet().stream().filter(b -> !person(b.getKey()).community()).map(b -> b.getValue().score()).toList();
    }

    /** Whoever was on a main roster once is judged by main events for good, also after leaving the roster. */
    static Set<String> mainPlayers(Collection<Raw.Event> events) {
        Set<String> out = new HashSet<>();
        for (Raw.Event e : events) if (!e.info().mini()) e.roster().values().forEach(out::addAll);
        return out;
    }

    private boolean counts(Standings s) {
        return mini || s.info.canon();
    }

    private Raw.Player person(String id) {
        return people.getOrDefault(id, Raw.Player.missing(id));
    }

    private void add(Career c, Standings s, String p) {
        c.events++;
        c.gamesPlayed += s.gamesPlayed(p);
        if (!counts(s)) return;
        Raw.Kd kd = s.kd(p);
        int coins = s.coins(p), place = s.place(p);
        c.counted++;
        c.coins += coins;
        c.kills += kd.kills();
        c.deaths += kd.deaths();
        c.tracksKills |= s.info.tracksKills();
        if (c.bestPlace == 0 || place < c.bestPlace) c.bestPlace = place;
        if (s.champion(p)) c.wins++;
        int team = s.teamCoins.getOrDefault(s.team(p), 0);
        if (team > 0) {
            c.carrySum += coins * 100.0 / team;
            c.carryEvents++;
        }
        if (mini) return;
        c.mostCoins = Math.max(c.mostCoins, coins);
        if (s.info.tracksKills()) {
            c.mostKills = Math.max(c.mostKills, kd.kills());
            c.mostDeaths = Math.max(c.mostDeaths, kd.deaths());
        }
    }

    private void usualScores() {
        Map<String, int[]> sums = new HashMap<>();
        for (Standings s : played) {
            if (!counts(s)) continue;
            s.games().forEach((game, all) -> {
                int[] sum = sums.computeIfAbsent(game, g -> new int[2]);
                all.values().forEach(c -> {
                    sum[0] += c;
                    sum[1]++;
                });
            });
        }
        sums.forEach((game, sum) -> usual.put(game, sum[0] / (double) sum[1]));
    }

    private void barScores() {
        Map<String, Integer> seasons = new HashMap<>();
        for (Standings s : played) {
            if (!s.info.canon()) continue;
            double weight = 1 + 0.2 * (seasons.merge(s.info.season(), 1, Integer::sum) - 1);
            if (s.field.isEmpty()) continue;
            double field = s.field.stream().map(bars::get).filter(b -> b != null).mapToDouble(Bar::score).average().orElse(50);
            double average = s.field.stream().mapToInt(s::coins).sum() / (double) s.field.size();
            double spread = spread(s.teamCoins.values());
            double closeness = spread < 0 ? 1 : Math.clamp(1 + (0.20 - spread) * 0.5, 0.85, 1.15);
            barEvents.put(s.info.id(), new BarEvent(average, spread, closeness, field));
            for (String p : s.field) {
                Bar bar = bars.computeIfAbsent(p, x -> new Bar());
                bar.sum += barRaw(s, p, average) * (field / 50) * closeness * weight;
                bar.weight += weight;
            }
        }
    }

    /** Three quarters coins against the event's average, one quarter share of the team's coins; 50 is typical in both. */
    private static double barRaw(Standings s, String p, double average) {
        int coins = s.coins(p), team = s.teamCoins.getOrDefault(s.team(p), 0);
        double alone = average > 0 ? coins / average * 50 : 0;
        double inTeam = team > 0 ? coins / (double) team * 200 : 0;
        return 0.75 * alone + 0.25 * inTeam;
    }

    /** Standard deviation over mean of the team totals, -1 when it says nothing (one team, or no coins). */
    private static double spread(Collection<Integer> teams) {
        double mean = teams.stream().mapToInt(Integer::intValue).average().orElse(0);
        if (teams.size() < 2 || mean <= 0) return -1;
        double squares = 0;
        for (int c : teams) squares += (c - mean) * (c - mean);
        return Math.sqrt(squares / teams.size()) / mean;
    }

    BarEvent barEvent(String event) {
        return barEvents.get(event);
    }

    /** One event's part of a Bar Score before the strength of the field and the closeness. */
    double barRaw(String event, String player) {
        for (Standings s : played) if (s.info.id().equals(event)) return barRaw(s, player, barEvents.get(event).average());
        return 0;
    }

    /** By uuid, else by name; "" when nobody matches. A name that belongs to another uuid is only an old name of theirs. */
    static String find(Map<String, Raw.Player> people, Set<String> mainPlayers, UUID uuid, String name) {
        String found = "";
        for (Raw.Player p : people.values()) {
            if (uuid == null || !uuid.equals(p.uuid())) continue;
            if (found.isEmpty() || mainPlayers.contains(p.id())) found = p.id();
        }
        if (!found.isEmpty() || name == null) return found;
        for (Raw.Player p : people.values()) {
            if (uuid != null && p.uuid() != null) continue;
            if (p.name().equalsIgnoreCase(name) && (found.isEmpty() || mainPlayers.contains(p.id()))) found = p.id();
        }
        return found;
    }

    PlayerProfile profile(String id) {
        Raw.Player person = person(id);
        Career c = careers.getOrDefault(id, new Career());
        List<PlayerProfile.HistoryEntry> history = new ArrayList<>();
        Map<String, Integer> teams = new LinkedHashMap<>();
        for (Standings s : played.reversed()) {
            if (!s.has(id)) continue;
            String team = s.team(id);
            Raw.Kd kd = s.kd(id);
            history.add(new PlayerProfile.HistoryEntry(s.info, team, team.isEmpty() ? "" : Raw.teamName(s.info.theme(), team),
                    Teams.look(team).rgb(), s.coins(id), s.place(id), s.field.size(), kd.kills(), kd.deaths(), s.teamPlace(team), s.champion(id)));
            if (!team.isEmpty()) teams.merge(team, 1, Integer::sum);
        }
        List<PlayerProfile.PastTeam> past = new ArrayList<>();
        teams.forEach((team, n) -> past.add(new PlayerProfile.PastTeam(team, Teams.look(team).name(), Teams.look(team).rgb(), n)));

        Bar bar = bars.get(id);
        double score = bar == null ? 0 : bar.score();
        return new PlayerProfile(id, person.uuid(), person.name(), mini, person.community(), c.events, c.counted, c.gamesPlayed,
                c.bestPlace, c.wins, c.coins, c.counted == 0 ? 0 : c.coins / (double) c.counted, c.kills, c.deaths,
                c.deaths == 0 ? c.kills : c.kills / (double) c.deaths, c.tracksKills, c.carryEvents == 0 ? 0 : c.carrySum / c.carryEvents,
                games(id), List.copyOf(history), List.copyOf(past), score, bar == null ? Tier.UNRANKED : Tier.of(score),
                bar == null ? 0 : Standings.place(score, scores), scores.size(),
                bar == null || person.community() ? 0 : Standings.place(score, boardScores), badges(c), customBadges.getOrDefault(id, List.of()));
    }

    private List<PlayerProfile.GameAverage> games(String id) {
        Map<String, int[]> sums = new HashMap<>();
        Map<String, EventInfo> best = new HashMap<>();
        for (Standings s : played) {
            if (!counts(s) || !s.has(id)) continue;
            s.perGame(id).forEach((game, coins) -> {
                int[] sum = sums.computeIfAbsent(game, g -> new int[]{0, 0, -1});
                sum[0] += coins;
                sum[1]++;
                if (coins > sum[2]) {
                    sum[2] = coins;
                    best.put(game, s.info);
                }
            });
        }
        List<PlayerProfile.GameAverage> out = new ArrayList<>();
        sums.forEach((game, sum) -> {
            double average = sum[0] / (double) sum[1], typical = usual.getOrDefault(game, 0.0);
            out.add(new PlayerProfile.GameAverage(game, sum[1], average, typical > 0 ? average / typical : 0, sum[2], best.get(game)));
        });
        out.sort(Comparator.comparingDouble(PlayerProfile.GameAverage::strength).reversed().thenComparing(PlayerProfile.GameAverage::game));
        return List.copyOf(out);
    }

    private List<PlayerProfile.Badge> badges(Career c) {
        List<PlayerProfile.Badge> out = new ArrayList<>();
        badge(out, c.coins > 0 && c.coins == most.coins, "top_earner", "Top earner", "Most coins of all time", 0xF59E0B);
        badge(out, c.kills > 0 && c.kills == most.kills, "most_kills", "Most kills", "Most kills of all time", 0xEF4444);
        badge(out, c.deaths > 0 && c.deaths == most.deaths, "most_deaths", "Most deaths", "Most deaths of all time", 0x94A3B8);
        badge(out, c.events > 1 && c.events == most.events, "veteran", "Veteran", "Played the most events", 0x8B5CF6);
        badge(out, c.mostCoins > 0 && c.mostCoins == most.mostCoins, "event_mvp", "Event MVP", "Most coins in one event", 0xFBBF24);
        badge(out, c.mostKills > 0 && c.mostKills == most.mostKills, "event_killer", "Event killer", "Most kills in one event", 0xDC2626);
        badge(out, c.mostDeaths > 0 && c.mostDeaths == most.mostDeaths, "glass_cannon", "Glass cannon", "Most deaths in one event", 0xF43F5E);
        badge(out, c.bestPlace == 1, "first_place", "First place", "Most coins of everyone in an event", 0xF59E0B);
        badge(out, c.bestPlace == 2 || c.bestPlace == 3, "podium", "Podium", "Top 3 in an event", 0xD97706);
        return List.copyOf(out);
    }

    private static void badge(List<PlayerProfile.Badge> out, boolean earned, String id, String label, String text, int rgb) {
        if (earned) out.add(new PlayerProfile.Badge(id, label, text, rgb));
    }

    /** Roster players who played, best Bar Score first, then those without one by name. */
    List<PlayerProfile> leaderboard() {
        List<PlayerProfile> out = new ArrayList<>();
        for (String id : careers.keySet()) if (!person(id).community()) out.add(profile(id));
        out.sort(Comparator.comparing((PlayerProfile p) -> p.tier() == Tier.UNRANKED)
                .thenComparing(Comparator.comparingDouble(PlayerProfile::barScore).reversed())
                .thenComparing(p -> p.name().toLowerCase(Locale.ROOT)));
        return List.copyOf(out);
    }

    GameRecords records() {
        Map<String, List<GameRecords.PlayerRecord>> games = new HashMap<>();
        List<GameRecords.PlayerRecord> players = new ArrayList<>();
        List<GameRecords.TeamRecord> teams = new ArrayList<>();
        for (Standings s : played) {
            if (!counts(s)) continue;
            s.games().forEach((game, all) -> all.forEach((id, coins) -> {
                if (coins > 0) games.computeIfAbsent(game, g -> new ArrayList<>()).add(record(s, id, coins));
            }));
            for (String id : s.field) if (s.coins(id) > 0) players.add(record(s, id, s.coins(id)));
            s.teamCoins.forEach((team, coins) -> {
                if (coins > 0) teams.add(new GameRecords.TeamRecord(team, Raw.teamName(s.info.theme(), team), Teams.look(team).rgb(), s.info, coins));
            });
        }
        List<GameRecords.GameTop> tops = new ArrayList<>();
        for (Games.Game game : Games.ALL) {
            if (games.containsKey(game.id())) tops.add(new GameRecords.GameTop(game.id(), top(games.get(game.id()), GameRecords.PlayerRecord::coins)));
        }
        return new GameRecords(List.copyOf(tops), top(players, GameRecords.PlayerRecord::coins), top(teams, GameRecords.TeamRecord::coins));
    }

    private GameRecords.PlayerRecord record(Standings s, String id, int coins) {
        Raw.Player p = person(id);
        return new GameRecords.PlayerRecord(id, p.uuid(), p.name(), s.team(id), s.info, coins);
    }

    /** Best first; of equal results the older one stays ahead, it was there first. */
    private static <T> List<T> top(List<T> all, ToIntFunction<T> coins) {
        List<T> sorted = new ArrayList<>(all);
        sorted.sort(Collections.reverseOrder(Comparator.comparingInt(coins)));
        return List.copyOf(sorted.subList(0, Math.min(TOP, sorted.size())));
    }
}
