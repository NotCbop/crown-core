package com.github.NGoedix.videoplayer.recap;

import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData.Bag;
import com.github.NGoedix.videoplayer.state.Games;
import com.github.NGoedix.videoplayer.state.Teams;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The results of one game as the server summed them up. Names and colours of the teams are taken along, because the
 * page can be opened long after the event has moved on.
 *
 * @param hold  the server keeps the scores secret; teams and players are empty
 * @param quiet file it away without playing the sequence
 * @param me    null for spectators and staff
 */
record RecapData(String game, int num, int of, double mult, String map, boolean hold, boolean quiet,
                 List<TeamLine> teams, List<PlayerLine> players, Mine me) {

    /**
     * @param coins this game's, {@code total} the event's with them
     * @param was   place in the event before this game, 0 when nobody had coins yet
     */
    record TeamLine(String id, String name, int rgb, CrownState.Team team, long coins, long total, int place, int was) {
        long before() {
            return total - coins;
        }

        void emblem(GuiGraphics g, float x, float y, float cell, float alpha) {
            if (team != null) Teams.emblem(g, team, x, y, cell, false, alpha);
            else Teams.emblem(g, id, "", x, y, cell, false, alpha);
        }
    }

    record PlayerLine(UUID id, String name, String team, long coins, int kills, int deaths, int assists, int place) {
        boolean isMe() {
            return id.equals(CrownState.selfId());
        }

        /** Honours streamer mode, also for people who are no longer on the server. */
        String shownName() {
            CrownState.Player known = CrownState.player(id);
            if (known != null) return known.shownName();
            return CrownConfig.streamer.get() && CrownConfig.streamerNames.get() && !isMe() ? "Player" : name;
        }
    }

    /**
     * @param finish   place in which you finished or fell, 0 when the game has no such thing
     * @param survived rounds you lived through out of {@code played}; -1 when that means nothing here
     * @param rounds   how each round went: "1st", "W", "L", "D", "" for one you sat out
     * @param best     measures that are new personal bests: "kills", "coins"
     */
    record Mine(String team, long coins, int kills, int deaths, int assists, int place, int finish, int survived, int played,
                List<String> rounds, int tasks, long timeMs, Set<String> best) {}

    static RecapData parse(JsonObject json) {
        Bag b = new Bag(json);
        String game = b.s("game", "");
        boolean live = game.equals(CrownState.event().game());
        List<TeamLine> teams = new ArrayList<>();
        for (Bag t : b.bags("teams")) {
            String id = t.s("id", "");
            CrownState.Team known = CrownState.team(id);
            Teams.Look look = Teams.look(id);
            teams.add(new TeamLine(id, known != null ? known.name() : look.name(), known != null ? known.rgb() : look.rgb(), known,
                    t.l("coins", 0), t.l("total", 0), t.i("place", 0), t.i("was", 0)));
        }
        List<PlayerLine> players = new ArrayList<>();
        for (Bag p : b.bags("players")) {
            UUID id = uuid(p.s("u", ""));
            if (id == null) continue;
            CrownState.Player seen = live ? CrownState.player(id) : null;
            players.add(new PlayerLine(id, p.s("n", "?"), p.s("t", ""), p.l("g", 0), most(p.i("k", 0), seen == null ? 0 : seen.kills()),
                    most(p.i("d", 0), seen == null ? 0 : seen.deaths()), most(p.i("a", 0), seen == null ? 0 : seen.assists()), p.i("place", 0)));
        }
        return new RecapData(game, b.i("num", 0), b.i("of", 0), b.d("mult", 1), b.s("map", ""), b.b("hold", false), b.b("quiet", false),
                List.copyOf(teams), List.copyOf(players), b.has("me") ? mine(b.bag("me"), live ? CrownState.me() : null) : null);
    }

    /** The live feed knows some counts the summary does not (assists); what is known in either place counts. */
    private static Mine mine(Bag me, CrownState.Player seen) {
        return new Mine(me.s("t", seen == null ? "" : seen.team()), me.l("coins", 0), most(me.i("k", 0), seen == null ? 0 : seen.kills()),
                most(me.i("d", 0), seen == null ? 0 : seen.deaths()), most(me.i("a", 0), seen == null ? 0 : seen.assists()), me.i("place", 0),
                me.i("finish", 0), me.i("survived", -1), me.i("played", 0), List.copyOf(me.strings("rounds")), me.i("tasks", -1),
                me.l("time", 0), Set.copyOf(me.strings("best")));
    }

    RecapData withBests(Set<String> best) {
        Mine m = new Mine(me.team, me.coins, me.kills, me.deaths, me.assists, me.place, me.finish, me.survived, me.played, me.rounds,
                me.tasks, me.timeMs, Set.copyOf(best));
        return new RecapData(game, num, of, mult, map, hold, quiet, teams, players, m);
    }

    private static int most(int a, int b) {
        return Math.max(a, b);
    }

    private static UUID uuid(String s) {
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ---- reading ----

    /** Coins and places may not be shown: secret final, or streamer mode covers them until the event is over. */
    boolean covered() {
        return hold || teams.isEmpty() || StreamerMode.scores();
    }

    Games.Game info() {
        return Games.of(game);
    }

    String gameName() {
        return Games.name(game);
    }

    TeamLine team(String id) {
        for (TeamLine t : teams) if (t.id().equals(id)) return t;
        return null;
    }

    TeamLine myTeam() {
        return me == null ? null : team(me.team());
    }

    /** Place in this game, shared on ties. */
    int gamePlace(TeamLine of) {
        int place = 1;
        for (TeamLine t : teams) if (t.coins() > of.coins()) place++;
        return place;
    }

    TeamLine winner() {
        TeamLine best = null;
        for (TeamLine t : teams) if (best == null || t.coins() > best.coins()) best = t;
        return best;
    }

    /** The team's players, best first (the server sends them sorted). */
    List<PlayerLine> members(String team) {
        List<PlayerLine> out = new ArrayList<>();
        for (PlayerLine p : players) if (p.team().equals(team)) out.add(p);
        return out;
    }

    /** "2x coins", as on the loading screen; empty for the plain first game. */
    String multiplier() {
        if (mult <= 1.001) return "";
        return (mult == Math.rint(mult) ? String.valueOf((int) mult) : String.valueOf(mult)) + "x coins";
    }
}
