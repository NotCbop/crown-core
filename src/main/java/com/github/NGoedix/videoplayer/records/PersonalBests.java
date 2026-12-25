package com.github.NGoedix.videoplayer.records;

import com.github.NGoedix.videoplayer.client.Pages;
import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.moments.Moments;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Your own records, kept on this computer. Game HUDs hand in what only they know (laps, walls); {@link RecordCollector}
 * adds kills, coins, places and time alive for every game. Client thread only.
 */
public final class PersonalBests {

    private static ShelfFile file;
    private static UUID account;
    private static Shelf shelf;
    private static boolean unsaved;
    /** Stands in while a demo runs, so pretend results never reach the file. */
    private static Shelf pretend;

    private static final BestMark MARK = new BestMark();
    private static final List<Track> NEWS = new ArrayList<>();

    private PersonalBests() {}

    public static void register() {
        Hud.add(MARK);
        RecordCollector.register();
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
            flush();
            if (file != null) file.finish();
        });
        Pages.add("records", "My records", "Your best numbers in every game.", "star", true,
                parent -> new RecordsScreen(parent, shelf()));
        RecordScenes.register();
    }

    /** The stored best for one measure of a game, e.g. {@code best("ar", "lap")} in milliseconds; -1 when there is none. */
    public static long best(String game, String measure) {
        Track t = shelf().track(game, measure);
        return t == null ? -1L : t.best().value();
    }

    /**
     * Hand in a finished value; a new best is stored and celebrated.
     *
     * @param label what the player reads, e.g. "Fastest lap"
     * @param time  true for milliseconds where less is better, false for counts where more is better
     */
    public static void report(String game, String measure, String label, long value, boolean time) {
        report(game, measure, label, value, time ? Kind.FASTEST : Kind.COUNT);
    }

    /** The same for places and for times where longer is better. */
    public static void report(String game, String measure, String label, long value, Kind kind) {
        CrownState.Event e = CrownState.event();
        Mark mark = new Mark(value, System.currentTimeMillis(), e.name(), e.map(), RecordCollector.run(game));
        if (store(game, measure, label, kind, mark, RecordCollector.runSince()) == Track.Outcome.BEST
                && e.phase() != CrownState.Phase.RESULTS && !Demo.active()) {
            mark(shelf().track(game, measure));
        }
    }

    /** Files a value without the note on screen. */
    static Track.Outcome store(String game, String measure, String label, Kind kind, Mark mark, long since) {
        if (!kind.valid(mark.value())) return Track.Outcome.NOTHING;
        Shelf s = shelf();
        Track.Outcome outcome = s.put(game, measure, label, kind, mark, since);
        if (outcome == Track.Outcome.NOTHING) return outcome;
        if (outcome == Track.Outcome.BEST) {
            Track t = s.track(game, measure);
            NEWS.remove(t);
            NEWS.add(t);
        }
        save(s);
        return outcome;
    }

    /** The small note while a game is still on. */
    static void mark(Track t) {
        if (CrownConfig.personalBests.get() && !covered(t)) MARK.show(Wording.phrase(t));
    }

    /** The same for a value that is still climbing, such as kills in a running game. */
    static void mark(String words) {
        if (CrownConfig.personalBests.get()) MARK.show(words);
    }

    /** One moment for everything the finished game brought. */
    static void celebrate() {
        List<Track> news = new ArrayList<>(NEWS);
        NEWS.clear();
        news.removeIf(PersonalBests::covered);
        if (news.isEmpty() || !CrownConfig.personalBests.get()) return;
        news.sort(Comparator.comparingInt(t -> Wording.rank(t.measure)));
        Track first = news.getFirst();
        if (news.size() == 1) {
            String gain = first.before() == null ? "" : ", " + first.kind.gain(first.best().value(), first.before().value());
            Moments.show("personal_best", "New personal best", Wording.phrase(first) + gain, CrownState.myTeam());
        } else {
            Moments.show("personal_best", Wording.records(news.size()), list(news), CrownState.myTeam());
        }
    }

    /** "9 kills, 412 coins and 2nd with your team"; from the fourth on only their number. */
    private static String list(List<Track> news) {
        int named = news.size() > 3 ? 2 : news.size();
        StringBuilder out = new StringBuilder(Wording.phrase(news.getFirst()));
        for (int i = 1; i < named; i++) {
            out.append(i == news.size() - 1 ? " and " : ", ").append(Wording.inList(news.get(i)));
        }
        if (named < news.size()) out.append(" and ").append(news.size() - named).append(" more");
        return out.toString();
    }

    static void dropNews() {
        NEWS.clear();
    }

    /** Coins and places of the event being streamed or held secret give away the standings. */
    static boolean covered(Track t) {
        if (!CrownState.hideScores()) return false;
        boolean score = t.kind == Kind.PLACE || t.measure.equals(Wording.COINS);
        return score && System.currentTimeMillis() - t.best().at() < 12 * 3_600_000L;
    }

    // ---- where it is kept ----

    static Shelf shelf() {
        if (Demo.active()) {
            if (pretend == null) pretend = SampleShelf.create();
            return pretend;
        }
        pretend = null;
        UUID me = Minecraft.getInstance().getUser().getProfileId();
        if (shelf == null || !me.equals(account)) {
            if (file == null) file = new ShelfFile();
            flush();
            account = me;
            shelf = file.load(me);
        }
        return shelf;
    }

    /** Only the account's own shelf is ever written; a finished game files many values and is written once. */
    static void save(Shelf s) {
        if (s == shelf) unsaved = true;
    }

    /** Every tick. */
    static void flush() {
        if (!unsaved) return;
        unsaved = false;
        file.save(account, shelf);
    }
}
