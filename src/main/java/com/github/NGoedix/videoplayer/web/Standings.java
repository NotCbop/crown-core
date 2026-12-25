package com.github.NGoedix.videoplayer.web;

import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** One event worked out: who scored what and who came where. The same rules as the website, so the numbers agree. */
final class Standings {

    final EventInfo info;
    /** Everyone who took part, in the website's order. */
    final List<String> field;
    /** Coins per team with players, in team order. */
    final Map<String, Integer> teamCoins = new LinkedHashMap<>();

    private final Raw.Event event;
    private final Raw.Results results;
    private final Map<String, Integer> coins = new HashMap<>();
    private final Map<String, Integer> places = new HashMap<>();
    private final Map<String, String> teams = new HashMap<>();

    Standings(Raw.Event event, Raw.Results results) {
        this.event = event;
        this.info = event.info();
        this.results = results;
        List<String> everyone = new ArrayList<>();
        event.roster().forEach((team, members) -> {
            everyone.addAll(members);
            boolean known = !Teams.look(team).id().isEmpty();
            for (String p : members) teams.putIfAbsent(p, known ? team : "");
        });
        if (info.mini()) {
            // Minis may have no rosters at all: whoever has a result took part.
            Set<String> all = new LinkedHashSet<>(everyone);
            results.games().values().forEach(g -> all.addAll(g.keySet()));
            all.addAll(results.kd().keySet());
            all.addAll(results.totals().keySet());
            everyone.clear();
            everyone.addAll(all);
        }
        field = List.copyOf(everyone);
        for (String p : field) coins.computeIfAbsent(p, this::count);
        List<Integer> all = field.stream().map(coins::get).toList();
        for (String p : field) places.put(p, info.played() ? place(coins.get(p), all) : 0);
        for (Teams.Look team : Teams.all()) {
            List<String> members = event.roster().get(team.id());
            if (members != null) teamCoins.put(team.id(), members.stream().mapToInt(coins::get).sum());
        }
    }

    /** Ties share the better place and the next one is skipped: 1, 1, 3. */
    static <N extends Comparable<N>> int place(N score, Collection<N> all) {
        int better = 0;
        for (N s : all) if (s.compareTo(score) > 0) better++;
        return 1 + better;
    }

    /** The event total the server sent wins over the sum of the games; the two can differ a little. */
    private int count(String player) {
        Integer total = results.totals().get(player);
        if (total != null) return total;
        int sum = 0;
        for (Map<String, Integer> game : results.games().values()) sum += game.getOrDefault(player, 0);
        return sum;
    }

    boolean has(String player) {
        if (!places.containsKey(player)) return false;
        if (!info.mini() || teams.containsKey(player) || results.totals().containsKey(player)) return true;
        Raw.Kd kd = kd(player);
        return kd.kills() != 0 || kd.deaths() != 0 || results.games().values().stream().anyMatch(g -> g.containsKey(player));
    }

    int coins(String player) {
        return coins.getOrDefault(player, 0);
    }

    int place(String player) {
        return places.getOrDefault(player, 0);
    }

    Raw.Kd kd(String player) {
        return results.kd().getOrDefault(player, Raw.Kd.NONE);
    }

    /** Colour id, "" without a team. */
    String team(String player) {
        return teams.getOrDefault(player, "");
    }

    int teamPlace(String team) {
        Integer mine = teamCoins.get(team);
        return mine == null || !info.played() ? 0 : place(mine, teamCoins.values());
    }

    boolean onRoster(String player) {
        return teams.containsKey(player);
    }

    boolean champion(String player) {
        String team = team(player);
        return info.dodgebolt() != null && !team.isEmpty() && team.equals(info.dodgebolt().winner());
    }

    /** The player's results by mod game id, in play order. Games this mod does not know are left out. */
    Map<String, Integer> perGame(String player) {
        Map<String, Integer> out = new LinkedHashMap<>();
        games().forEach((game, scores) -> {
            Integer c = scores.get(player);
            if (c != null) out.put(game, c);
        });
        return out;
    }

    int gamesPlayed(String player) {
        int n = 0;
        for (Map<String, Integer> g : results.games().values()) if (g.containsKey(player)) n++;
        return n;
    }

    /** Scores by mod game id: the listed games in play order, then any other the event has results for. */
    Map<String, Map<String, Integer>> games() {
        Map<String, Map<String, Integer>> known = new LinkedHashMap<>(), out = new LinkedHashMap<>();
        results.games().forEach((id, scores) -> {
            Games.Game game = Games.of(id);
            if (game != null) known.put(game.id(), scores);
        });
        for (String id : info.games()) if (known.containsKey(id)) out.put(id, known.get(id));
        known.forEach(out::putIfAbsent);
        return out;
    }

    EventDetail detail(Map<String, Raw.Player> people) {
        List<PlayerResult> players = new ArrayList<>();
        for (String id : new LinkedHashSet<>(field)) {
            Raw.Player p = people.getOrDefault(id, Raw.Player.missing(id));
            Raw.Kd kd = kd(id);
            players.add(new PlayerResult(id, p.uuid(), p.name(), team(id), coins(id), place(id), kd.kills(), kd.deaths(), perGame(id)));
        }
        players.sort(Comparator.comparingInt(PlayerResult::coins).reversed().thenComparing(PlayerResult::name, String.CASE_INSENSITIVE_ORDER));

        List<TeamResult> sides = new ArrayList<>();
        teamCoins.forEach((team, total) -> {
            List<PlayerResult> members = players.stream().filter(p -> p.team().equals(team)).toList();
            Map<String, Integer> perGame = new LinkedHashMap<>();
            games().forEach((game, scores) -> perGame.put(game, teamTotal(team, scores)));
            sides.add(new TeamResult(team, Raw.teamName(info.theme(), team), Teams.look(team).rgb(), total, teamPlace(team),
                    members.stream().mapToInt(PlayerResult::kills).sum(), members.stream().mapToInt(PlayerResult::deaths).sum(), perGame, members));
        });
        sides.sort(Comparator.comparingInt(TeamResult::coins).reversed());

        List<GameResult> games = new ArrayList<>();
        games().forEach((game, scores) -> games.add(gameResult(game, scores, sides, players)));
        return new EventDetail(info, List.copyOf(sides), List.copyOf(players), List.copyOf(games));
    }

    private int teamTotal(String team, Map<String, Integer> scores) {
        return event.roster().get(team).stream().mapToInt(p -> scores.getOrDefault(p, 0)).sum();
    }

    private static GameResult gameResult(String game, Map<String, Integer> scores, List<TeamResult> sides, List<PlayerResult> players) {
        List<Integer> teamScores = sides.stream().map(t -> t.perGame().get(game)).toList();
        List<GameResult.TeamScore> teams = new ArrayList<>();
        for (TeamResult t : sides) {
            int c = t.perGame().get(game);
            teams.add(new GameResult.TeamScore(t.teamId(), t.name(), t.rgb(), c, place(c, teamScores)));
        }
        teams.sort(Comparator.comparingInt(GameResult.TeamScore::place));
        List<GameResult.PlayerScore> list = new ArrayList<>();
        for (PlayerResult p : players) {
            Integer c = scores.get(p.playerId());
            if (c != null) list.add(new GameResult.PlayerScore(p.playerId(), p.uuid(), p.name(), p.team(), c, place(c, scores.values())));
        }
        list.sort(Comparator.comparingInt(GameResult.PlayerScore::place));
        return new GameResult(game, List.copyOf(teams), List.copyOf(list));
    }
}
