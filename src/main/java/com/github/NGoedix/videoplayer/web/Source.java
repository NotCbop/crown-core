package com.github.NGoedix.videoplayer.web;

import com.github.NGoedix.videoplayer.state.Games;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The website's tables with their ages: memory first, then disk, then the network. One {@link Pass} is one screen's worth
 * of reading. It falls back to old data when the website can't be reached and remembers that it did.
 */
final class Source {

    private static final long SOON = Duration.ofMinutes(10).toMillis();
    private static final long DAY = Duration.ofDays(1).toMillis();
    /** A finished event only changes when staff correct it. A changed number of rows is noticed earlier than this. */
    private static final long FINISHED = Duration.ofDays(7).toMillis();
    /** Keeps the list of ids in one address short enough for any server. */
    private static final int BATCH = 24;
    private static final DateTimeFormatter LONG_DATE = DateTimeFormatter.ofPattern("MMMM d, uuuu", Locale.ENGLISH);

    private record Held(long saved, Object value) {
        /** A clock that was set back must not keep something for ever. */
        boolean younger(long age) {
            long is = System.currentTimeMillis() - saved;
            return is >= 0 && is < age;
        }
    }

    private interface Parser<T> {
        T parse(JsonElement data);
    }

    /** Nothing saved yet, on a pass that may not use the network. */
    static final class Missing extends RuntimeException {
        Missing() {
            super(null, null, false, false);
        }
    }

    private final Site site;
    private final DiskCache disk;
    private final Map<String, Held> memory = new ConcurrentHashMap<>();

    Source(Site site, DiskCache disk) {
        this.site = site;
        this.disk = disk;
    }

    /**
     * @param network false reads only what is already here, however old; {@link Missing} when that is not enough
     * @param covered leave out what the website already knows about the event being played
     */
    Pass pass(boolean network, boolean covered) {
        return new Pass(network, covered);
    }

    final class Pass {
        private final boolean network;
        private final boolean covered;
        private final Map<String, Long> read = new TreeMap<>();
        private boolean stale;
        private SiteException trouble;

        private Pass(boolean network, boolean covered) {
            this.network = network;
            this.covered = covered;
        }

        /** Something that was read is due for a refresh. */
        boolean stale() {
            return stale;
        }

        /** Why old data had to do, null when everything is current. */
        SiteException trouble() {
            return trouble;
        }

        /** Which copies this pass really used: the other thread may replace one while this pass is still reading. */
        String stamp() {
            return covered + read.toString();
        }

        List<Raw.Event> events() throws SiteException {
            List<Raw.Event> all = table("events", SOON, "events?select=id,name,date,season,canon,mini,track_kd,theme,games,dodgebolt,roster,"
                    + "stats(count),event_level_stats(count)&order=id", Source::parseEvents);
            if (!covered) return all;
            LocalDate since = LocalDate.now().minusDays(1);
            return all.stream().map(e -> e.info().date() == null || e.info().date().isBefore(since) ? e : e.unplayed()).toList();
        }

        /** @param needed ids that must resolve: a player made during the last event is worth an early refresh */
        Map<String, Raw.Player> players(Set<String> needed) throws SiteException {
            Held held = held("players", Source::parsePlayers);
            boolean complete = held != null && ((Map<?, ?>) held.value()).keySet().containsAll(needed);
            return table("players", complete ? DAY : SOON, "players?select=id,name,uuid,public&order=id", Source::parsePlayers);
        }

        Map<String, List<PlayerProfile.Badge>> customBadges() throws SiteException {
            return table("badges", DAY, "config?key=like.playerBadges_*&select=key,value&order=key", Source::parseBadges);
        }

        /** Results of the given events, missing ones fetched together. Events that were not played have none. */
        Map<String, Raw.Results> results(Collection<Raw.Event> events) throws SiteException {
            Map<String, Raw.Results> out = new HashMap<>();
            List<Raw.Event> due = new ArrayList<>();
            for (Raw.Event e : events) {
                if (!e.info().played()) continue;
                Held held = held(file(e), Source::parseResults);
                if (held == null) {
                    if (!network) throw new Missing();
                    due.add(e);
                    continue;
                }
                out.put(e.info().id(), (Raw.Results) held.value());
                read.put(file(e), held.saved());
                LocalDate date = e.info().date();
                boolean finished = date != null && date.isBefore(LocalDate.now().minusDays(1));
                if (!held.younger(finished && rows((Raw.Results) held.value()) == e.rows() ? FINISHED : SOON)) {
                    stale = true;
                    due.add(e);
                }
            }
            for (int i = 0; network && i < due.size(); i += BATCH) {
                List<Raw.Event> batch = due.subList(i, Math.min(due.size(), i + BATCH));
                try {
                    if (trouble != null) throw trouble;
                    fetchResults(batch, out);
                } catch (SiteException e) {
                    trouble = e;
                    for (Raw.Event event : batch) if (!out.containsKey(event.info().id())) throw e;
                }
            }
            return out;
        }

        private void fetchResults(List<Raw.Event> batch, Map<String, Raw.Results> out) throws SiteException {
            StringBuilder ids = new StringBuilder(), keys = new StringBuilder();
            Map<String, JsonObject> files = new LinkedHashMap<>();
            for (Raw.Event e : batch) {
                String id = e.info().id();
                ids.append(ids.isEmpty() ? "" : ",").append(quoted(id));
                keys.append(keys.isEmpty() ? "" : ",").append(quoted("playerCoins_" + id));
                JsonObject o = new JsonObject();
                for (String part : List.of("games", "kd", "coins")) o.add(part, new JsonObject());
                files.put(id, o);
            }
            JsonArray stats = site.rows("stats?event_id=in.(" + ids + ")&select=event_id,game_id,player_id,coins&order=event_id,game_id,player_id");
            JsonArray levels = site.rows("event_level_stats?event_id=in.(" + ids + ")&select=event_id,player_id,kills,deaths&order=event_id,player_id");
            JsonArray totals = site.rows("config?key=in.(" + keys + ")&select=key,value&order=key");
            Map<String, Raw.Results> parsed = new HashMap<>();
            try {
                for (JsonElement el : stats) {
                    JsonObject r = el.getAsJsonObject(), games = files.get(text(r, "event_id")).getAsJsonObject("games");
                    String game = text(r, "game_id");
                    if (!games.has(game)) games.add(game, new JsonObject());
                    games.getAsJsonObject(game).addProperty(text(r, "player_id"), number(r, "coins"));
                }
                for (JsonElement el : levels) {
                    JsonObject r = el.getAsJsonObject();
                    JsonArray kd = new JsonArray();
                    kd.add(number(r, "kills"));
                    kd.add(number(r, "deaths"));
                    files.get(text(r, "event_id")).getAsJsonObject("kd").add(text(r, "player_id"), kd);
                }
                for (JsonElement el : totals) {
                    JsonObject r = el.getAsJsonObject();
                    JsonElement map = embedded(text(r, "value"));
                    if (map != null && map.isJsonObject()) files.get(text(r, "key").substring("playerCoins_".length())).add("coins", map);
                }
                files.forEach((id, o) -> parsed.put(id, parseResults(o)));
            } catch (RuntimeException e) {
                throw new SiteException(SiteException.CHANGED);
            }
            long now = System.currentTimeMillis();
            files.forEach((id, o) -> {
                disk.write("event-" + id, now, o);
                memory.put("event-" + id, new Held(now, parsed.get(id)));
                read.put("event-" + id, now);
            });
            out.putAll(parsed);
        }

        @SuppressWarnings("unchecked")
        private <T> T table(String name, long maxAge, String query, Parser<T> parser) throws SiteException {
            Held held = held(name, parser);
            if (held == null || !held.younger(maxAge)) {
                if (held != null) stale = true;
                else if (!network) throw new Missing();
                if (network) held = fetch(name, query, parser, held);
            }
            read.put(name, held.saved());
            return (T) held.value();
        }

        private Held fetch(String name, String query, Parser<?> parser, Held old) throws SiteException {
            try {
                if (trouble != null) throw trouble;
                JsonArray rows = site.rows(query);
                Object value;
                try {
                    value = parser.parse(rows);
                } catch (RuntimeException e) {
                    throw new SiteException(SiteException.CHANGED);
                }
                Held fresh = new Held(System.currentTimeMillis(), value);
                memory.put(name, fresh);
                disk.write(name, fresh.saved(), rows);
                return fresh;
            } catch (SiteException e) {
                trouble = e;
                if (old == null) throw e;
                return old;
            }
        }
    }

    private Held held(String name, Parser<?> parser) {
        Held held = memory.get(name);
        if (held != null) return held;
        DiskCache.Entry entry = disk.read(name);
        if (entry == null) return null;
        try {
            held = new Held(entry.saved(), parser.parse(entry.data()));
        } catch (RuntimeException e) {
            return null;
        }
        Held first = memory.putIfAbsent(name, held);
        return first != null ? first : held;
    }

    private static String file(Raw.Event e) {
        return "event-" + e.info().id();
    }

    private static int rows(Raw.Results r) {
        int n = r.kd().size();
        for (Map<String, Integer> game : r.games().values()) n += game.size();
        return n;
    }

    private static String quoted(String id) {
        return URLEncoder.encode('"' + id.replace("\\", "").replace("\"", "") + '"', StandardCharsets.UTF_8);
    }

    static List<Raw.Event> parseEvents(JsonElement data) {
        List<Raw.Event> out = new ArrayList<>();
        for (JsonElement el : data.getAsJsonArray()) {
            JsonObject o = el.getAsJsonObject();
            String theme = Raw.theme(text(o, "theme")), dateText = text(o, "date");
            LocalDate date = date(dateText);
            List<String> games = new ArrayList<>();
            if (o.get("games") instanceof JsonArray list) {
                for (JsonElement g : list) {
                    Games.Game game = Games.of(g.getAsString());
                    if (game != null && game.kind() != Games.Kind.FINALE && !games.contains(game.id())) games.add(game.id());
                }
            }
            Map<String, List<String>> roster = new LinkedHashMap<>();
            if (o.get("roster") instanceof JsonObject teams) {
                teams.entrySet().forEach(t -> {
                    if (!(t.getValue() instanceof JsonArray members)) return;
                    List<String> ids = new ArrayList<>();
                    members.forEach(m -> ids.add(m.getAsString()));
                    if (!ids.isEmpty()) roster.put(Raw.colour(t.getKey()), List.copyOf(ids));
                });
            }
            int rows = count(o, "stats") + count(o, "event_level_stats");
            boolean mini = flag(o, "mini", false);
            out.add(new Raw.Event(new EventInfo(text(o, "id"), text(o, "name"), date,
                    date == null ? dateText : dateText(date), text(o, "season"), !mini && flag(o, "canon", true), mini, theme,
                    List.copyOf(games), dodgebolt(o.get("dodgebolt"), theme), rows > 0, flag(o, "track_kd", true)), roster, rows));
        }
        return List.copyOf(out);
    }

    /** The website has both ISO dates and "January 2, 2026". */
    private static LocalDate date(String text) {
        for (DateTimeFormatter format : List.of(DateTimeFormatter.ISO_LOCAL_DATE, LONG_DATE)) {
            try {
                return LocalDate.parse(text.trim(), format);
            } catch (DateTimeParseException ignored) {
            }
        }
        return null;
    }

    static String dateText(LocalDate date) {
        return date.format(LONG_DATE);
    }

    /** Season 1 kept the winner of every round, newer events the two scores. A final without a score was not recorded. */
    private static Dodgebolt dodgebolt(JsonElement el, String theme) {
        if (!(el instanceof JsonObject o)) return null;
        String first = text(o, "finalist1"), second = text(o, "finalist2");
        if (first.isEmpty() || second.isEmpty()) return null;
        int a = number(o, "wins1"), b = number(o, "wins2");
        if ((!present(o, "wins1") || !present(o, "wins2")) && o.get("rounds") instanceof JsonArray rounds) {
            a = b = 0;
            for (JsonElement r : rounds) {
                if (first.equals(r.getAsString())) a++;
                else if (second.equals(r.getAsString())) b++;
            }
        }
        if (a == 0 && b == 0) return null;
        String x = Raw.colour(first), y = Raw.colour(second);
        return new Dodgebolt(x, Raw.teamName(theme, x), a, y, Raw.teamName(theme, y), b);
    }

    static Map<String, Raw.Player> parsePlayers(JsonElement data) {
        Map<String, Raw.Player> out = new LinkedHashMap<>();
        for (JsonElement el : data.getAsJsonArray()) {
            JsonObject o = el.getAsJsonObject();
            String id = text(o, "id");
            out.put(id, new Raw.Player(id, text(o, "name"), Raw.uuidOf(text(o, "uuid")), flag(o, "public", false)));
        }
        return out;
    }

    static Map<String, List<PlayerProfile.Badge>> parseBadges(JsonElement data) {
        Map<String, List<PlayerProfile.Badge>> out = new HashMap<>();
        for (JsonElement el : data.getAsJsonArray()) {
            JsonObject o = el.getAsJsonObject();
            if (!(embedded(text(o, "value")) instanceof JsonArray list)) continue;
            List<PlayerProfile.Badge> badges = new ArrayList<>();
            for (JsonElement b : list) {
                if (!(b instanceof JsonObject badge)) continue;
                String label = text(badge, "label"), colour = text(badge, "color");
                badges.add(new PlayerProfile.Badge("custom", label.isEmpty() ? "Badge" : label, text(badge, "desc"),
                        colour.matches("#[0-9a-fA-F]{6}") ? Integer.parseInt(colour.substring(1), 16) : 0xF59E0B));
            }
            out.put(text(o, "key").replaceFirst("^playerBadges_", ""), List.copyOf(badges));
        }
        return out;
    }

    static Raw.Results parseResults(JsonElement data) {
        JsonObject o = data.getAsJsonObject();
        Map<String, Map<String, Integer>> games = new LinkedHashMap<>();
        o.getAsJsonObject("games").entrySet().forEach(g -> games.put(g.getKey(), numbers(g.getValue().getAsJsonObject())));
        Map<String, Raw.Kd> kd = new HashMap<>();
        o.getAsJsonObject("kd").entrySet().forEach(p -> {
            JsonArray pair = p.getValue().getAsJsonArray();
            kd.put(p.getKey(), new Raw.Kd(pair.get(0).getAsInt(), pair.get(1).getAsInt()));
        });
        return new Raw.Results(games, kd, numbers(o.getAsJsonObject("coins")));
    }

    private static Map<String, Integer> numbers(JsonObject o) {
        Map<String, Integer> out = new HashMap<>();
        for (String key : o.keySet()) if (present(o, key)) out.put(key, number(o, key));
        return out;
    }

    /** Json that the website stores as text; null when it is broken. */
    private static JsonElement embedded(String text) {
        try {
            return JsonParser.parseString(text);
        } catch (JsonParseException e) {
            return null;
        }
    }

    private static boolean present(JsonObject o, String key) {
        return o.has(key) && !o.get(key).isJsonNull();
    }

    private static String text(JsonObject o, String key) {
        return present(o, key) ? o.get(key).getAsString() : "";
    }

    private static int number(JsonObject o, String key) {
        return present(o, key) ? (int) Math.round(o.get(key).getAsDouble()) : 0;
    }

    private static boolean flag(JsonObject o, String key, boolean otherwise) {
        return present(o, key) ? o.get(key).getAsBoolean() : otherwise;
    }

    /** An embedded count comes as {@code [{"count": 320}]}. */
    private static int count(JsonObject o, String key) {
        return o.get(key) instanceof JsonArray list && !list.isEmpty() ? number(list.get(0).getAsJsonObject(), "count") : 0;
    }
}
