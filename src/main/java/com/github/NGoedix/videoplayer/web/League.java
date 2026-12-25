package com.github.NGoedix.videoplayer.web;

import com.github.NGoedix.videoplayer.state.Games;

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

/**
 * Careers over many events: all main events, or all minis for players who never were in a main one. The two never mix.
 * Follows the website's rules step by step (Bar Score included), because players compare the two.
 */
final class League {

    /** How many results of a game count as its all-time best. */
    private static final int TOP = 10;

    /** A player's Bar Score so far: a mean in which later events of a season weigh more. */
    private static final class Bar {
        double sum, weight;

        double score() {
            return sum / weight;
        }
    }

    private static final class Career {
        int events, counted, coins, kills, deaths, wins, bestPlace, mostCoins;
        double carrySum;
        int carryEvents;
        boolean tracksKills;
    }

    private record Result(String player, int coins) {}

    private final boolean mini;
    private final Map<String, Raw.Player> people;
    /** Played events of this league, oldest first. */
    private final List<Standings> played = new ArrayList<>();
    private final Map<String, Career> careers = new LinkedHashMap<>();
    /** The most coins of anyone in one event. */
    private final int mostCoins;
    private final Map<String, Bar> bars = new LinkedHashMap<>();
    /** Everyone's average per game, to tell a strong game from one that simply pays more. */
    private final Map<String, Double> usual = new HashMap<>();
    /** Per game, in the mod's order, who has one of its best results. */
    private final Map<String, Set<String>> best = new LinkedHashMap<>();
    private final List<Double> scores;

    League(boolean mini, Collection<Raw.Event> events, Map<String, Raw.Results> results, Map<String, Raw.Player> people) {
        this.mini = mini;
        this.people = people;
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
        mostCoins = careers.values().stream().mapToInt(c -> c.mostCoins).max().orElse(0);
        games();
        if (!mini) barScores();
        scores = bars.values().stream().map(Bar::score).toList();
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
        if (!mini) c.mostCoins = Math.max(c.mostCoins, coins);
    }

    /** What a game usually pays, and who did best in it. */
    private void games() {
        Map<String, List<Result>> all = new HashMap<>();
        for (Standings s : played) {
            if (!counts(s)) continue;
            s.games().forEach((game, coins) -> coins.forEach((p, c) -> all.computeIfAbsent(game, g -> new ArrayList<>()).add(new Result(p, c))));
        }
        for (Games.Game game : Games.ALL) {
            List<Result> results = all.get(game.id());
            if (results == null) continue;
            usual.put(game.id(), results.stream().mapToInt(Result::coins).average().orElse(0));
            // Of equal results the older one stays ahead, it was there first.
            results.sort(Collections.reverseOrder(Comparator.comparingInt(Result::coins)));
            Set<String> top = new HashSet<>();
            for (Result r : results.subList(0, Math.min(TOP, results.size()))) if (r.coins() > 0) top.add(r.player());
            best.put(game.id(), top);
        }
    }

    private String recordGame(String id) {
        // Minis have no records of their own.
        if (!mini) for (Map.Entry<String, Set<String>> game : best.entrySet()) if (game.getValue().contains(id)) return game.getKey();
        return "";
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
        for (Standings s : played.reversed()) {
            if (!s.has(id)) continue;
            String team = s.team(id);
            Raw.Kd kd = s.kd(id);
            history.add(new PlayerProfile.HistoryEntry(s.info, team, team.isEmpty() ? "" : Raw.teamName(s.info.theme(), team),
                    s.coins(id), s.place(id), s.field.size(), kd.kills(), kd.deaths(), s.teamPlace(team), s.champion(id)));
        }
        Bar bar = bars.get(id);
        double score = bar == null ? 0 : bar.score();
        return new PlayerProfile(id, person.uuid(), person.name(), mini, c.events, c.bestPlace, c.wins, c.coins,
                c.counted == 0 ? 0 : c.coins / (double) c.counted, c.kills, c.deaths,
                c.deaths == 0 ? c.kills : c.kills / (double) c.deaths, c.tracksKills, c.carryEvents == 0 ? 0 : c.carrySum / c.carryEvents,
                c.mostCoins > 0 && c.mostCoins == mostCoins, recordGame(id), games(id), List.copyOf(history),
                score, bar == null ? Tier.UNRANKED : Tier.of(score), bar == null ? 0 : Standings.place(score, scores), scores.size());
    }

    private List<PlayerProfile.GameAverage> games(String id) {
        Map<String, int[]> sums = new HashMap<>();
        for (Standings s : played) {
            if (!counts(s) || !s.has(id)) continue;
            s.perGame(id).forEach((game, coins) -> {
                int[] sum = sums.computeIfAbsent(game, g -> new int[]{0, 0, -1});
                sum[0] += coins;
                sum[1]++;
                sum[2] = Math.max(sum[2], coins);
            });
        }
        List<PlayerProfile.GameAverage> out = new ArrayList<>();
        sums.forEach((game, sum) -> {
            double average = sum[0] / (double) sum[1], typical = usual.getOrDefault(game, 0.0);
            out.add(new PlayerProfile.GameAverage(game, sum[1], average, typical > 0 ? average / typical : 0, sum[2]));
        });
        out.sort(Comparator.comparingDouble(PlayerProfile.GameAverage::strength).reversed().thenComparing(PlayerProfile.GameAverage::game));
        return List.copyOf(out);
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
}
