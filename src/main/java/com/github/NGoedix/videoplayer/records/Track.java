package com.github.NGoedix.videoplayer.records;

import java.util.ArrayList;
import java.util.List;

/** One measure of one game: the best of it, the best before that, and the last {@value #KEEP} results. */
public final class Track {

    public static final int KEEP = 20;

    public enum Outcome {
        /** Not better than what this game already had. */
        NOTHING,
        /** Kept, but no reason to celebrate. */
        STORED,
        /** An older best was beaten. */
        BEST
    }

    public final String measure;
    public final Kind kind;
    private String label;
    private Mark best;
    private Mark before;
    private final List<Mark> runs = new ArrayList<>();

    Track(String measure, String label, Kind kind) {
        this.measure = measure;
        this.label = label;
        this.kind = kind;
    }

    /** From the file. */
    static Track restore(String measure, String label, Kind kind, Mark best, Mark before, List<Mark> runs) {
        Track t = new Track(measure, label, kind);
        t.best = best;
        t.before = before;
        t.runs.addAll(runs);
        return t;
    }

    public String label() {
        return label;
    }

    public Mark best() {
        return best;
    }

    /** The best before the game that set the current one, or null. */
    public Mark before() {
        return before;
    }

    /** Oldest first. */
    public List<Mark> runs() {
        return runs;
    }

    /** The kept results without the best one, best first and newer before older. */
    List<Mark> behind() {
        List<Mark> rest = new ArrayList<>(runs.reversed());
        rest.remove(best);
        rest.sort((a, b) -> a.value() == b.value() ? 0 : kind.better(a.value(), b.value()) ? -1 : 1);
        return rest;
    }

    /**
     * Files a result. Within one game only the better value stays, so a lap time may be handed in after every lap.
     *
     * @param since results of the same game older than this belong to an earlier playing of it
     */
    Outcome put(Mark m, String newLabel, long since) {
        label = newLabel;
        Mark same = null;
        for (Mark r : runs) if (r.run().equals(m.run()) && r.at() >= since) same = r;
        if (same != null) {
            if (!kind.better(m.value(), same.value())) return Outcome.NOTHING;
            runs.set(runs.indexOf(same), m);
        } else {
            runs.add(m);
            if (runs.size() > KEEP) runs.removeFirst();
        }
        if (best == null) {
            best = m;
            return Outcome.STORED;
        }
        if (!kind.better(m.value(), best.value())) return Outcome.STORED;
        if (same == null || !best.equals(same)) before = best;
        best = m;
        // Going from none to one is a start, not a record.
        return before == null || (kind == Kind.COUNT && before.value() == 0) ? Outcome.STORED : Outcome.BEST;
    }
}
