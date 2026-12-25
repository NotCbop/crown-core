package com.github.NGoedix.videoplayer.web;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Past events, players and records from the Crown website.
 *
 * <p>Two ways to ask. A screen that draws every frame calls a {@code peek...} method each frame: it returns at once with
 * the last known value and keeps it current by itself. The others return a future with the newest data that can be had
 * (saved data when the website can't be reached). Futures finish on a background thread, so go back with
 * {@code thenAcceptAsync(..., Minecraft.getInstance())}; when one fails, {@link #message} is the text to show.
 *
 * <p>While the scores of the event being played must not be shown ({@link #covered}), its results are left out of every
 * answer: somebody may have put them on the website already.
 */
public final class Archive {

    /** Answer everything from {@link SampleArchive}, without the network. */
    public static volatile boolean demo;

    /** How long an answer is good before the sources' own ages are looked at again. */
    private static final long FRESH_MS = 10 * 60_000;
    /** A screen that keeps peeking tries again this long after a failure. */
    private static final long RETRY_MS = 30_000;

    private interface Maker<T> {
        T make(Source.Pass pass) throws SiteException;
    }

    /** One question and its last answer. */
    private static final class Slot<T> {
        private final Maker<T> maker;
        private T value;
        private String error = "";
        private long checked;
        private CompletableFuture<T> running;
        /** What the value and the running question were asked with; a change makes both useless. */
        private boolean covered;

        Slot(Maker<T> maker) {
            this.maker = maker;
        }

        synchronized CompletableFuture<T> get() {
            follow();
            if (running == null && value != null && error.isEmpty() && age() < FRESH_MS) return CompletableFuture.completedFuture(value);
            return start().copy();
        }

        synchronized Loaded<T> peek() {
            follow();
            if (running == null && (checked == 0 || age() >= (error.isEmpty() ? FRESH_MS : RETRY_MS))) start();
            return new Loaded<>(value, running != null, error);
        }

        private void follow() {
            boolean now = Archive.covered();
            if (now == covered) return;
            covered = now;
            value = null;
            error = "";
            checked = 0;
            CompletableFuture<T> old = running;
            running = null;
            // Whoever waits for the old question gets the answer to the new one.
            if (old != null) start().whenComplete((v, x) -> {
                if (x == null) old.complete(v);
                else old.completeExceptionally(x);
            });
        }

        private long age() {
            return System.nanoTime() / 1_000_000 - checked;
        }

        private CompletableFuture<T> start() {
            if (running == null) {
                CompletableFuture<T> question = running = new CompletableFuture<>();
                boolean with = covered;
                SAVED.execute(() -> fromSaved(question, with));
            }
            return running;
        }

        /** What is on disk is shown at once; the network is only asked when some of it is old or missing. */
        private void fromSaved(CompletableFuture<T> question, boolean with) {
            try {
                Source.Pass pass = source().pass(false, with);
                T saved = maker.make(pass);
                if (!pass.stale()) {
                    finish(question, saved, "");
                    return;
                }
                synchronized (this) {
                    if (value == null && running == question) value = saved;
                }
            } catch (Source.Missing | SiteException e) {
                // Nothing usable saved: the network pass decides.
            } catch (RuntimeException e) {
                Reference.LOGGER.warn("Saved website data could not be used", e);
            }
            NETWORK.execute(() -> fromSite(question, with));
        }

        private void fromSite(CompletableFuture<T> question, boolean with) {
            try {
                Source.Pass pass = source().pass(true, with);
                T fresh = maker.make(pass);
                finish(question, fresh, pass.trouble() == null ? "" : pass.trouble().getMessage());
            } catch (SiteException e) {
                fail(question, e);
            } catch (RuntimeException e) {
                Reference.LOGGER.warn("Website data could not be read", e);
                fail(question, new SiteException(SiteException.CHANGED));
            }
        }

        private void finish(CompletableFuture<T> question, T fresh, String trouble) {
            synchronized (this) {
                if (running != question) return;
                value = fresh;
                error = trouble;
                end();
            }
            question.complete(fresh);
        }

        private void fail(CompletableFuture<T> question, SiteException why) {
            T old;
            synchronized (this) {
                if (running != question) return;
                error = why.getMessage();
                old = value;
                end();
            }
            if (old != null) question.complete(old);
            else question.completeExceptionally(why);
        }

        private void end() {
            checked = Math.max(1, System.nanoTime() / 1_000_000);
            running = null;
        }
    }

    /** A worked-out league and what it was made from. */
    private record Memo(String stamp, League league) {}

    /** Saved data has its own thread, so a slow website never holds up what is already here. */
    private static final ExecutorService SAVED = thread("Crown archive");
    private static final ExecutorService NETWORK = thread("Crown website");

    private static final Slot<List<EventInfo>> EVENTS = new Slot<>(pass -> pass.events().stream().map(Raw.Event::info)
            .sorted(Comparator.comparing((EventInfo e) -> e.date() == null ? LocalDate.EPOCH : e.date()).reversed()).toList());
    private static final Slot<List<PlayerProfile>> LEADERBOARD = new Slot<>(pass -> league(pass, false).leaderboard());
    private static final Slot<GameRecords> RECORDS = new Slot<>(pass -> league(pass, false).records());
    private static final Map<String, Slot<EventDetail>> DETAILS = new ConcurrentHashMap<>();
    private static final Map<String, Slot<PlayerProfile>> PROFILES = new ConcurrentHashMap<>();
    private static final Map<Boolean, Memo> LEAGUES = new ConcurrentHashMap<>();

    private static Source source;

    private Archive() {}

    /** On an event whose scores are secret, or covered by streamer mode until it is over. Client thread. */
    private static boolean covered() {
        return CrownState.known() && !Demo.active() && CrownState.hideScores();
    }

    /** Every event, minis and ones still to come included, newest first. */
    public static CompletableFuture<List<EventInfo>> events() {
        return demo ? CompletableFuture.completedFuture(SampleArchive.events()) : EVENTS.get();
    }

    public static CompletableFuture<EventDetail> event(String id) {
        if (!demo) return detail(id).get();
        EventDetail sample = SampleArchive.event(id);
        return sample != null ? CompletableFuture.completedFuture(sample)
                : CompletableFuture.failedFuture(new SiteException(SiteException.NO_EVENT));
    }

    /** By uuid, else by name; either may be null. Somebody who never played gets an empty profile ({@code known()} false). */
    public static CompletableFuture<PlayerProfile> profile(UUID uuid, String name) {
        return demo ? CompletableFuture.completedFuture(SampleArchive.profile(uuid, name)) : player(uuid, name).get();
    }

    /** Everyone on the website's player roster who played a main event, best Bar Score first. */
    public static CompletableFuture<List<PlayerProfile>> leaderboard() {
        return demo ? CompletableFuture.completedFuture(SampleArchive.leaderboard()) : LEADERBOARD.get();
    }

    public static CompletableFuture<GameRecords> records() {
        return demo ? CompletableFuture.completedFuture(SampleArchive.records()) : RECORDS.get();
    }

    public static Loaded<List<EventInfo>> peekEvents() {
        return demo ? new Loaded<>(SampleArchive.events(), false, "") : EVENTS.peek();
    }

    public static Loaded<EventDetail> peekEvent(String id) {
        if (!demo) return detail(id).peek();
        EventDetail sample = SampleArchive.event(id);
        return new Loaded<>(sample, false, sample == null ? SiteException.NO_EVENT : "");
    }

    public static Loaded<PlayerProfile> peekProfile(UUID uuid, String name) {
        return demo ? new Loaded<>(SampleArchive.profile(uuid, name), false, "") : player(uuid, name).peek();
    }

    public static Loaded<List<PlayerProfile>> peekLeaderboard() {
        return demo ? new Loaded<>(SampleArchive.leaderboard(), false, "") : LEADERBOARD.peek();
    }

    public static Loaded<GameRecords> peekRecords() {
        return demo ? new Loaded<>(SampleArchive.records(), false, "") : RECORDS.peek();
    }

    /** The short sentence to show for a failed future. */
    public static String message(Throwable failure) {
        Throwable t = failure;
        while (t instanceof CompletionException && t.getCause() != null) t = t.getCause();
        return t instanceof SiteException ? t.getMessage() : SiteException.OFFLINE;
    }

    /** Where to read and save instead of the real website and the game's folder; only before the first question. */
    static synchronized void use(Path cache, Site site) {
        source = new Source(site, new DiskCache(cache));
    }

    private static synchronized Source source() {
        if (source == null) use(FabricLoader.getInstance().getGameDir().resolve("crown").resolve("cache"), new Site(Site.HOME));
        return source;
    }

    private static Slot<EventDetail> detail(String id) {
        return DETAILS.computeIfAbsent(id == null ? "" : id, key -> new Slot<>(pass -> {
            for (Raw.Event e : pass.events()) {
                if (!e.info().id().equals(key)) continue;
                Raw.Results results = pass.results(List.of(e)).getOrDefault(key, Raw.Results.NONE);
                Standings standings = new Standings(e, results);
                return standings.detail(pass.players(new HashSet<>(standings.field)));
            }
            throw new SiteException(SiteException.NO_EVENT);
        }));
    }

    private static Slot<PlayerProfile> player(UUID uuid, String name) {
        String key = uuid != null ? uuid.toString() : name == null ? "" : name.toLowerCase(Locale.ROOT);
        return PROFILES.computeIfAbsent(key, k -> new Slot<>(pass -> {
            Set<String> main = League.mainPlayers(pass.events());
            String id = League.find(pass.players(main), main, uuid, name);
            // Somebody new since the players were saved: asking for an id nobody has gets a table older than some minutes again.
            if (id.isEmpty()) id = League.find(pass.players(Set.of("")), main, uuid, name);
            if (id.isEmpty()) return PlayerProfile.unknown(uuid, name);
            return league(pass, !main.contains(id)).profile(id);
        }));
    }

    /** All minis are only read for somebody who never played a main event, they are most of the website's data. */
    private static League league(Source.Pass pass, boolean mini) throws SiteException {
        List<Raw.Event> events = pass.events(), wanted = new ArrayList<>();
        for (Raw.Event e : events) if (e.info().mini() == mini) wanted.add(e);
        Map<String, Raw.Results> results = pass.results(wanted);
        Map<String, Raw.Player> people = pass.players(League.mainPlayers(events));
        Map<String, List<PlayerProfile.Badge>> badges = pass.customBadges();
        Memo memo = LEAGUES.get(mini);
        if (memo != null && memo.stamp().equals(pass.stamp())) return memo.league();
        League league = new League(mini, events, results, people, badges);
        LEAGUES.put(mini, new Memo(pass.stamp(), league));
        return league;
    }

    private static ExecutorService thread(String name) {
        return Executors.newSingleThreadExecutor(work -> {
            Thread t = new Thread(work, name);
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
    }
}
