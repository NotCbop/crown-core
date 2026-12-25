package com.github.NGoedix.videoplayer.records;

import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.CrownState.Phase;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Games;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Reads the results every game has in common from {@link CrownState}. The server keeps whole-game totals, so rejoining
 * loses nothing; only the time alive needs you to have seen the round start. Nothing counts until the game reaches its
 * results, so a game the host throws away leaves no trace.
 */
final class RecordCollector implements CrownState.Listener {

    private static final Set<String> KILL_GAMES = Set.of("bb", "skb", "sg", "md", "rsr");
    /** Games where the last one alive wins the round. */
    private static final Set<String> SURVIVAL_GAMES = Set.of("skb", "sg", "hitw", "rsr", "md");
    /** These pay their coins while the results are being read out, one team after the other. */
    private static final Set<String> LATE_PAYERS = Set.of("bbf", "bm", "pkw");

    private static final long SETTLED = 5_000, SETTLED_LATE = 42_000;
    /** After leaving a game: time for the server's own numbers to arrive. */
    private static final long AFTERWARDS = 3_000;
    private static final long SAME_GAME = 2 * 3_600_000L;

    private static final RecordCollector IT = new RecordCollector();

    private String run = "";
    private long runSince;
    /** The event as it last was; when the server is left, the state itself is already gone. */
    private CrownState.Event last;

    private long roundStart;
    private long longestAlive;
    private boolean markedKills;

    /** What the game being played would file if it ended now. */
    private final Tally tally = new Tally();
    private long commitAt;
    private long celebrateAt;
    /** Once per game: what trickles in later is only filed. */
    private boolean celebrated;

    private RecordCollector() {}

    static void register() {
        CrownState.listen(IT);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> IT.tick());
    }

    /** Names the game being played, so its results are filed once however often they are handed in. */
    static String run(String game) {
        CrownState.Event e = CrownState.event();
        return game.equals(e.game()) ? key(e.id(), e.num(), game) : key(e.id(), 0, game);
    }

    static long runSince() {
        return IT.runSince > 0 ? IT.runSince : System.currentTimeMillis() - SAME_GAME;
    }

    private static String key(String event, int num, String game) {
        return event + "#" + num + "#" + game;
    }

    // ---- following the game ----

    @Override
    public void onEvent(CrownState.Event was, CrownState.Event now) {
        if (Demo.active()) return;
        last = now;
        if (!now.game().equals(was.game()) || now.num() != was.num()) {
            leave(was);
            enter(was, now);
        }
        boolean live = now.phase() == Phase.LIVE;
        boolean newRound = live && was.phase() == Phase.LIVE && was.round() != now.round();
        if (was.phase() == Phase.LIVE && (!live || newRound)) endRound();
        // Joining in the middle of a round says nothing about when it began.
        if (live && was.phase() != Phase.NONE && (was.phase() != Phase.LIVE || newRound)) roundStart = Motion.now();
        if (now.phase() == Phase.RESULTS && was.phase() != Phase.RESULTS) {
            commitAt = Motion.now() + (LATE_PAYERS.contains(now.game()) ? SETTLED_LATE : SETTLED);
            // The server only sends what changes: the last coins may have come before the results did.
            count(now);
        }
    }

    private void enter(CrownState.Event was, CrownState.Event now) {
        run = now.game().isEmpty() ? "" : key(now.id(), now.num(), now.game());
        runSince = was.phase() == Phase.NONE ? 0 : System.currentTimeMillis();
        tally.clear();
        roundStart = longestAlive = 0;
        markedKills = false;
        commitAt = 0;
        if (now.game().isEmpty()) return;
        celebrateAt = 0;
        celebrated = false;
        PersonalBests.dropNews();
    }

    /** The results are over: file the last word on coins and places, then celebrate what has not been yet. */
    private void leave(CrownState.Event was) {
        if (was.phase() == Phase.RESULTS) commit(was);
        if (!was.game().isEmpty() && !celebrated) celebrateAt = Motion.now() + AFTERWARDS;
    }

    private void endRound() {
        if (roundStart > 0) longestAlive = Math.max(longestAlive, Motion.now() - roundStart);
        roundStart = 0;
    }

    @Override
    public void onPlayers(Map<UUID, CrownState.Player> was, Map<UUID, CrownState.Player> now) {
        if (Demo.active()) return;
        CrownState.Player me = CrownState.me();
        CrownState.Event e = CrownState.event();
        if (me == null || e.game().isEmpty()) return;
        if (roundStart > 0 && me.status() != CrownState.Status.ALIVE) endRound();
        count(e);
        if (e.phase() == Phase.LIVE && KILL_GAMES.contains(e.game()) && !markedKills) markKills(e.game(), me.kills());
    }

    @Override
    public void onTeams(List<CrownState.Team> was, List<CrownState.Team> now) {
        if (!Demo.active()) tally.team(CrownState.myTeam(), now.size(), CrownState.event());
    }

    private void count(CrownState.Event e) {
        CrownState.Player me = CrownState.me();
        if (me == null) return;
        tally.players(me, CrownState.players().values(), e);
        tally.team(CrownState.myTeam(), CrownState.teams().size(), e);
    }

    /** Beating your best is worth a glance while it happens; it is only filed once the game is over. */
    private void markKills(String game, int kills) {
        Track best = PersonalBests.shelf().track(game, Wording.KILLS);
        if (best == null || best.best().run().equals(run) || best.best().value() <= 0 || kills <= best.best().value()) return;
        markedKills = true;
        PersonalBests.mark(Type.count(kills, "kill", "kills"));
    }

    private void tick() {
        long now = Motion.now();
        if (commitAt > 0 && now >= commitAt) {
            commitAt = 0;
            commit(CrownState.event());
            if (!CrownState.event().hold()) celebrateAt = now + 500;
        }
        if (celebrateAt > 0 && now >= celebrateAt && !Demo.active()) {
            celebrateAt = 0;
            celebrated = true;
            PersonalBests.celebrate();
        }
        PersonalBests.flush();
    }

    /** Leaving while the results are read out must not cost the game. */
    @Override
    public void onClear() {
        if (last != null && last.phase() == Phase.RESULTS) commit(last);
        last = null;
        run = "";
        runSince = roundStart = longestAlive = commitAt = celebrateAt = 0;
        tally.clear();
        PersonalBests.dropNews();
    }

    // ---- filing ----

    private void commit(CrownState.Event e) {
        String game = e.game();
        if (Games.of(game) == null || !tally.seen || Demo.active()) return;
        if (KILL_GAMES.contains(game)) file(e, Wording.KILLS, "Most kills", tally.kills, Kind.COUNT);
        if (game.equals("pkt")) file(e, Wording.TAGS, "Most tags", tally.kills, Kind.COUNT);
        if (SURVIVAL_GAMES.contains(game) && longestAlive >= 1000) {
            file(e, Wording.ALIVE, "Longest time alive", longestAlive, Kind.LONGEST);
        }
        if (tally.coins > 0) {
            file(e, Wording.COINS, "Most coins", tally.coins, Kind.COUNT);
            file(e, Wording.PLACE, "Best place", tally.place, Kind.PLACE);
        }
        if (tally.teamPlace > 0) file(e, Wording.TEAM_PLACE, "Best team place", tally.teamPlace, Kind.PLACE);
    }

    private void file(CrownState.Event e, String measure, String label, long value, Kind kind) {
        PersonalBests.store(e.game(), measure, label, kind,
                new Mark(value, System.currentTimeMillis(), e.name(), e.map(), run), runSince());
    }

    /**
     * {@code records}: what the server remembers about you, {@code {"skb":{"num":3,"coins":312}}}. It fills in the
     * final game, whose coins stay secret until it is over, and games you finished without the mod.
     */
    @Override
    public void onShot(String topic, JsonObject data) {
        if (Demo.active()) return;
        if (topic.equals("records")) {
            for (Map.Entry<String, JsonElement> game : data.entrySet()) {
                if (game.getValue() instanceof JsonObject o) remembered(game.getKey(), new GameData.Bag(o));
            }
        } else if (topic.equals("recap") && !data.has("hold") && !CrownState.event().hold()) {
            recap(new GameData.Bag(data));
        }
    }

    private void remembered(String game, GameData.Bag b) {
        CrownState.Event e = CrownState.event();
        String key = key(e.id(), b.i("num", 0), game);
        fromServer(game, key, Wording.COINS, "Most coins", b.l("coins", 0), Kind.COUNT, "");
    }

    /** The recap knows the places of a game whose results you missed or could not be shown. */
    private void recap(GameData.Bag b) {
        String game = b.s("game", "");
        CrownState.Player me = CrownState.me();
        if (game.isEmpty() || me == null) return;
        String key = key(CrownState.event().id(), b.i("num", 0), game), map = b.s("map", "");
        for (GameData.Bag p : b.bags("players")) {
            if (!p.s("u", "").equals(me.id().toString())) continue;
            if (p.l("g", 0) > 0) fromServer(game, key, Wording.PLACE, "Best place", p.l("place", 0), Kind.PLACE, map);
        }
        // The top level is about your own team in this game.
        if (b.l("coins", 0) > 0) fromServer(game, key, Wording.TEAM_PLACE, "Best team place", b.l("place", 0), Kind.PLACE, map);
    }

    private void fromServer(String game, String key, String measure, String label, long value, Kind kind, String map) {
        // Only real games: a server must not be able to fill the records file with names of its own.
        if (value <= 0 || Games.of(game) == null) return;
        long now = System.currentTimeMillis();
        // Without an event id the key is the same every evening, so only a recent result can be the same game.
        long since = CrownState.event().id().isEmpty() ? now - SAME_GAME : 0;
        PersonalBests.store(game, measure, label, kind, new Mark(value, now, CrownState.event().name(), map, key), since);
    }
}
