package com.github.NGoedix.videoplayer.state;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.kit.Ink;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.stream.StreamerMode;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The event as the server last described it: which game, who is on which team, coins, who is alive. Fed by
 * {@code state;<topic>;<json>} bodies on {@code crown:play} from the plugin's StateModule (or by {@link Demo}).
 * Read and written on the client thread only. Everything has a safe empty value, so callers never null-check lists.
 */
public final class CrownState {

    public enum Phase {
        /** Not told anything (other server, old plugin). */
        NONE, LOBBY, INTRO, DOME, VOTING, COUNTDOWN, LIVE, BREAK, RESULTS, DODGEBOLT, FINISHED;

        /** A game is on the server right now, whatever part of it. */
        public boolean inGame() {
            return this == COUNTDOWN || this == LIVE || this == BREAK || this == RESULTS || this == DODGEBOLT;
        }
    }

    public enum Status { ALIVE, OUT, DONE, SPECTATING, OFFLINE }

    /**
     * @param num  which game of the event this is, 1-based; {@code of} how many there are
     * @param hold true while the scores of the final game are being kept secret: show no coins, places or gaps
     */
    public record Event(String id, String name, Phase phase, String game, int num, int of, double mult, String map,
                        int round, int rounds, List<String> played, boolean hold) {
        static final Event NONE = new Event("", "", Phase.NONE, "", 0, 0, 1, "", 0, 0, List.of(), false);

        public Games.Game gameInfo() {
            return Games.of(game);
        }
    }

    /**
     * @param coins     event total, {@code game} coins in the game being played (already multiplied)
     * @param place     place by {@code coins}, shared on ties; {@code gamePlace} by {@code game}
     * @param icon      the team's glyph in the server pack's {@code mcc:icon} font, "" when unknown
     */
    public record Team(String id, int number, String name, int rgb, String icon, long coins, long game, int place, int gamePlace) {
        public int alive() {
            int n = 0;
            for (Player p : members(id)) if (p.status() == Status.ALIVE) n++;
            return n;
        }

        public List<Player> players() {
            return members(id);
        }
    }

    public record Player(UUID id, String name, String team, long coins, long game, int kills, int deaths, int assists, Status status) {
        public boolean isMe() {
            return id.equals(selfId()) || name.equalsIgnoreCase(Minecraft.getInstance().getUser().getName());
        }

        public Team teamInfo() {
            return CrownState.team(team);
        }

        /** The name to print, honouring streamer mode: "Lime 2" is the same person all evening. */
        public String shownName() {
            if (!CrownConfig.streamer.get() || !CrownConfig.streamerNames.get() || isMe()) return name;
            int n = 1;
            for (Player p : members(team)) {
                if (p.id().equals(id)) break;
                n++;
            }
            return (team.isEmpty() ? "Player" : Character.toUpperCase(team.charAt(0)) + team.substring(1)) + " " + n;
        }
    }

    /** Hearts of a player the server lets you see (your own team). {@code extra} is a per-game word such as "frozen". */
    public record Vital(float health, float max, float absorption, String extra, long at) {}

    /** The round clock. {@link #left()} runs on by itself between updates. */
    public record Timer(long leftMs, long totalMs, boolean running, String label, long at) {
        static final Timer NONE = new Timer(0, 0, false, "", 0);

        public long left() {
            return Math.max(0, running ? leftMs - (Util.getMillis() - at) : leftMs);
        }

        public float progress() {
            return totalMs <= 0 ? 0f : Ink.clamp01(1f - left() / (float) totalMs);
        }

        public boolean shown() {
            return this != NONE && (leftMs > 0 || running);
        }
    }

    /** Hooks for features; every method is optional. Called on the client thread after the new state is in place. */
    public interface Listener {
        default void onEvent(Event was, Event now) {}
        /** Coins or places changed. {@code was} is empty the first time. */
        default void onTeams(List<Team> was, List<Team> now) {}
        /** Somebody's status, coins or kills changed. */
        default void onPlayers(Map<UUID, Player> was, Map<UUID, Player> now) {}
        default void onGame(GameData was, GameData now) {}
        /** A one-off: "moment", "recap", "records", "media"... with its own JSON. */
        default void onShot(String topic, JsonObject data) {}
        /** Left the server: drop everything. */
        default void onClear() {}
    }

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    /** Topics that are the state itself; every other one is a one-off. */
    private static final Set<String> TOPICS = Set.of("event", "teams", "players", "vitals", "timer", "game", "own", "clear");
    /** Far more than an event has. Every frame walks these lists, so an endless one would stop the game. */
    private static final int MAX_TEAMS = 32, MAX_PLAYERS = 500, MAX_ROUNDS = 100;
    /** A demo is over for this many ticks before the real event is back, so that every feature sees it end. */
    private static final int BACK_AFTER_TICKS = 2;

    private static Event event = Event.NONE;
    private static List<Team> teams = List.of();
    /** The same teams in the server's order, for when their order would give the places away. */
    private static List<Team> teamsUnplaced = List.of();
    private static final Map<String, Team> TEAM_BY_ID = new HashMap<>();
    private static Map<UUID, Player> players = Map.of();
    private static final Map<UUID, Vital> VITALS = new HashMap<>();
    private static Timer timer = Timer.NONE;
    private static GameData game = GameData.EMPTY, own = GameData.EMPTY;
    private static boolean quiet;
    /** What the server said, kept up to date out of sight while pretend data is in place; null when there is none. */
    private static Snapshot real;
    private static int backIn;
    private static volatile boolean left;
    private static final List<Runnable> CLEANUPS = new ArrayList<>();

    private CrownState() {}

    public static void register() {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            left = true;
            client.execute(CrownState::leaveIfLeft);
        });
        // Leaving throws away the tasks still waiting, that one included, and a proxy changes servers without a disconnect.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> leave());
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            leaveIfLeft();
            if (backIn > 0 && --backIn == 0) bringBack();
        });
    }

    public static void listen(Listener listener) {
        LISTENERS.add(listener);
    }

    /**
     * Runs on the client thread after leaving a server or being passed on to another one. Use this instead of queueing
     * work in Fabric's DISCONNECT event: Minecraft throws its waiting tasks away when it leaves.
     */
    public static void onLeave(Runnable cleanup) {
        CLEANUPS.add(cleanup);
    }

    // ---- reading ----

    public static Event event() {
        return event;
    }

    public static Phase phase() {
        return event.phase();
    }

    /** True once the server has sent a state: the features that need one stay quiet until then. */
    public static boolean known() {
        return event.phase() != Phase.NONE;
    }

    /** Teams in order of event coins (server order while the scores must not be shown). */
    public static List<Team> teams() {
        return hideScores() ? teamsUnplaced : teams;
    }

    /** Teams in order of coins in the current game. */
    public static List<Team> teamsByGame() {
        List<Team> out = new ArrayList<>(teams());
        if (!hideScores()) out.sort(Comparator.comparingLong(Team::game).reversed());
        return out;
    }

    public static Team team(String id) {
        return id == null ? null : TEAM_BY_ID.get(id);
    }

    public static Map<UUID, Player> players() {
        return players;
    }

    public static Player player(UUID id) {
        return id == null ? null : players.get(id);
    }

    public static Player playerByName(String name) {
        for (Player p : players.values()) if (p.name().equalsIgnoreCase(name)) return p;
        return null;
    }

    public static List<Player> members(String team) {
        List<Player> out = new ArrayList<>();
        for (Player p : players.values()) if (p.team().equals(team)) out.add(p);
        return out;
    }

    public static Player me() {
        Player p = players.get(selfId());
        return p != null ? p : playerByName(Minecraft.getInstance().getUser().getName());
    }

    /** Your team, or null for spectators and staff. */
    public static Team myTeam() {
        Player p = me();
        return p == null ? null : team(p.team());
    }

    public static UUID selfId() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null ? mc.player.getUUID() : mc.getUser().getProfileId();
    }

    /** Somebody's hearts, or null where the server does not tell them. */
    public static Vital vital(UUID id) {
        Vital v = VITALS.get(id);
        return v != null && v.max() > 0f ? v : null;
    }

    /** The server's word for a teammate, such as "frozen" or "shopping"; also told in games without hearts. */
    public static String word(UUID id) {
        Vital v = VITALS.get(id);
        return v == null ? "" : v.extra();
    }

    public static Timer timer() {
        return timer;
    }

    public static GameData game() {
        return game;
    }

    /**
     * What the server tells one team only, in the same shape as {@link #game()}, which reaches everybody; spectators get
     * every team. Pretend data has it all in {@link #game()}.
     */
    public static GameData own() {
        return real != null || Demo.active() ? game : own;
    }

    /** Coins, places and gaps must not be shown: the final's scores are secret, or streamer mode covers them. */
    public static boolean hideScores() {
        return event.hold() || StreamerMode.scores();
    }

    public static int teamsAlive() {
        int n = 0;
        for (Team t : teams) if (t.alive() > 0) n++;
        return n;
    }

    // ---- writing ----

    /** One {@code state;<topic>;<json>} body from the server. While a demo runs the event goes on underneath, unseen. */
    public static void receive(String topic, String json) {
        if (real == null || !TOPICS.contains(topic)) {
            apply(topic, json);
            return;
        }
        Snapshot pretend = snapshot();
        restore(real);
        quietly(() -> apply(topic, json));
        Snapshot now = snapshot();
        restore(pretend);
        real = now;
    }

    /** The same body made up by a demo, shown in place of what the server says until {@link #clear()}. */
    public static void accept(String topic, String json) {
        if (TOPICS.contains(topic)) {
            if (real == null) real = snapshot();
            backIn = 0;
        }
        apply(topic, json);
    }

    /** Bad input is logged and ignored. */
    private static void apply(String topic, String json) {
        try {
            if (!topic.matches("[A-Za-z0-9_-]{1,32}")) return;
            JsonElement e = JsonParser.parseString(json);
            switch (topic) {
                case "event" -> setEvent(e.getAsJsonObject());
                case "teams" -> setTeams(e.getAsJsonArray());
                case "players" -> setPlayers(e.getAsJsonArray());
                case "vitals" -> setVitals(e.getAsJsonObject());
                case "timer" -> setTimer(e.getAsJsonObject());
                case "game" -> setGame(e.getAsJsonObject());
                case "own" -> own = gameData(e.getAsJsonObject());
                case "clear" -> forget();
                default -> {
                    JsonObject o = e.isJsonObject() ? e.getAsJsonObject() : new JsonObject();
                    for (Listener l : LISTENERS) safe(() -> l.onShot(topic, o));
                }
            }
        } catch (RuntimeException ex) {
            Reference.LOGGER.warn("Ignored a bad '" + topic + "' state from the server: " + ex);
        }
    }

    private static void setEvent(JsonObject o) {
        GameData.Bag b = new GameData.Bag(o);
        Phase phase;
        try {
            phase = Phase.valueOf(b.s("phase", "lobby").toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            phase = Phase.LOBBY;
        }
        Event was = event;
        event = new Event(b.s("id", ""), b.s("name", "Crown Championship"), phase, b.s("game", ""), count(b, "num"), count(b, "of"),
                b.d("mult", 1), b.s("map", ""), count(b, "round"), count(b, "rounds"), List.copyOf(b.strings("played")), b.b("hold", false));
        if (!event.game().equals(was.game())) VITALS.clear();
        for (Listener l : LISTENERS) safe(() -> l.onEvent(was, event));
    }

    private static int count(GameData.Bag b, String key) {
        return Math.clamp(b.i(key, 0), 0, MAX_ROUNDS);
    }

    private static void setTeams(JsonArray a) {
        List<Team> raw = new ArrayList<>();
        for (JsonElement e : a) {
            if (raw.size() == MAX_TEAMS) break;
            GameData.Bag b = new GameData.Bag(e.getAsJsonObject());
            String id = b.s("id", "");
            Teams.Look look = Teams.look(id);
            // The server's colours are pure chat colours; the pack's flag colours sit better on panels.
            raw.add(new Team(id, b.i("n", look.number()), b.s("name", look.name()), look.number() > 0 ? look.rgb() : b.i("rgb", look.rgb()),
                    b.s("icon", ""), b.l("coins", 0), b.l("game", 0), 0, 0));
        }
        List<Team> placed = new ArrayList<>();
        for (Team t : raw) {
            int place = 1, gamePlace = 1;
            for (Team o : raw) {
                if (o.coins() > t.coins()) place++;
                if (o.game() > t.game()) gamePlace++;
            }
            placed.add(new Team(t.id(), t.number(), t.name(), t.rgb(), t.icon(), t.coins(), t.game(), place, gamePlace));
        }
        teamsUnplaced = List.copyOf(placed);
        if (!event.hold()) placed.sort(Comparator.comparingLong(Team::coins).reversed().thenComparingInt(Team::number));
        List<Team> was = teams;
        teams = List.copyOf(placed);
        TEAM_BY_ID.clear();
        for (Team t : teams) TEAM_BY_ID.put(t.id(), t);
        for (Listener l : LISTENERS) safe(() -> l.onTeams(was, teams));
    }

    private static void setPlayers(JsonArray a) {
        Map<UUID, Player> now = new LinkedHashMap<>();
        for (JsonElement e : a) {
            if (now.size() == MAX_PLAYERS) break;
            GameData.Bag b = new GameData.Bag(e.getAsJsonObject());
            UUID id;
            try {
                id = UUID.fromString(b.s("u", ""));
            } catch (IllegalArgumentException x) {
                continue;
            }
            Status status = switch (b.s("s", "alive")) {
                case "out" -> Status.OUT;
                case "done" -> Status.DONE;
                case "spec" -> Status.SPECTATING;
                case "off" -> Status.OFFLINE;
                default -> Status.ALIVE;
            };
            now.put(id, new Player(id, b.s("n", "?"), b.s("t", ""), b.l("c", 0), b.l("g", 0), b.i("k", 0), b.i("d", 0), b.i("a", 0), status));
        }
        Map<UUID, Player> was = players;
        players = java.util.Collections.unmodifiableMap(now);
        for (Listener l : LISTENERS) safe(() -> l.onPlayers(was, players));
    }

    /**
     * {@code {"<uuid>":[health,max,absorption,"extra"]}}; players not mentioned keep their last value. A max of 0 means
     * hearts are off and only the word counts, none at all that there is no word either.
     */
    private static void setVitals(JsonObject o) {
        if (o.isEmpty()) VITALS.clear();
        long now = Util.getMillis();
        for (var e : o.entrySet()) {
            if (VITALS.size() >= MAX_PLAYERS) return;
            JsonArray v = e.getValue().getAsJsonArray();
            VITALS.put(UUID.fromString(e.getKey()), new Vital(hearts(v.get(0)), hearts(v.get(1)),
                    v.size() > 2 ? hearts(v.get(2)) : 0f, v.size() > 3 ? v.get(3).getAsString() : "", now));
        }
    }

    private static float hearts(JsonElement e) {
        float f = e.getAsFloat();
        return Float.isFinite(f) ? Math.clamp(f, 0f, 2048f) : 0f;
    }

    private static void setTimer(JsonObject o) {
        GameData.Bag b = new GameData.Bag(o);
        timer = b.has("left") ? new Timer(b.l("left", 0), b.l("total", 0), b.b("run", true), b.s("label", ""), Util.getMillis()) : Timer.NONE;
    }

    private static void setGame(JsonObject o) {
        GameData was = game;
        game = gameData(o);
        for (Listener l : LISTENERS) safe(() -> l.onGame(was, game));
    }

    private static GameData gameData(JsonObject o) {
        String id = new GameData.Bag(o).s("id", "");
        return id.isEmpty() ? GameData.EMPTY : new GameData(id, o);
    }

    /** Ends a demo: drops everything pretended, and a moment later what the server says is back. */
    public static void clear() {
        if (real == null) real = snapshot();
        forget();
        backIn = quiet ? 0 : BACK_AFTER_TICKS;
    }

    private static void bringBack() {
        if (real == null) return;
        restore(real);
        if (!known()) return;
        for (Listener l : LISTENERS) {
            safe(() -> l.onEvent(Event.NONE, event));
            safe(() -> l.onTeams(List.of(), teams));
            safe(() -> l.onPlayers(Map.of(), players));
            safe(() -> l.onGame(GameData.EMPTY, game));
        }
    }

    private static void leaveIfLeft() {
        if (left) leave();
    }

    private static void leave() {
        left = false;
        real = null;
        backIn = 0;
        forget();
        for (Runnable cleanup : CLEANUPS) safe(cleanup);
    }

    private static void forget() {
        event = Event.NONE;
        teams = List.of();
        teamsUnplaced = List.of();
        TEAM_BY_ID.clear();
        players = Map.of();
        VITALS.clear();
        timer = Timer.NONE;
        game = own = GameData.EMPTY;
        for (Listener l : LISTENERS) safe(l::onClear);
    }

    // ---- pretending ----

    /** Everything known at one moment. */
    public static final class Snapshot {
        private final Event event = CrownState.event;
        private final List<Team> teams = CrownState.teams;
        private final List<Team> teamsUnplaced = CrownState.teamsUnplaced;
        private final Map<String, Team> teamById = Map.copyOf(TEAM_BY_ID);
        private final Map<UUID, Player> players = CrownState.players;
        private final Map<UUID, Vital> vitals = Map.copyOf(VITALS);
        private final Timer timer = CrownState.timer;
        private final GameData game = CrownState.game;
        private final GameData own = CrownState.own;
        private final Snapshot real = CrownState.real;

        private Snapshot() {}
    }

    public static Snapshot snapshot() {
        return new Snapshot();
    }

    /** Puts a snapshot in place without telling anybody: for drawing pretend data and putting the real state back. */
    public static void restore(Snapshot s) {
        event = s.event;
        teams = s.teams;
        teamsUnplaced = s.teamsUnplaced;
        TEAM_BY_ID.clear();
        TEAM_BY_ID.putAll(s.teamById);
        players = s.players;
        VITALS.clear();
        VITALS.putAll(s.vitals);
        timer = s.timer;
        game = s.game;
        own = s.own;
        real = s.real;
    }

    /** Changes the state without the listeners hearing of it, so pretend data can't start a recap or a recording. */
    public static void quietly(Runnable changes) {
        boolean was = quiet;
        quiet = true;
        try {
            changes.run();
        } finally {
            quiet = was;
        }
    }

    /** One broken feature must never take the others (or the game) down with it. */
    private static void safe(Runnable r) {
        if (quiet) return;
        try {
            r.run();
        } catch (RuntimeException e) {
            Reference.LOGGER.error("A CrownCore feature failed on a state update", e);
        }
    }
}
