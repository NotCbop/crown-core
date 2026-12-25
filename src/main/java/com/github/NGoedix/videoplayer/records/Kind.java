package com.github.NGoedix.videoplayer.records;

import com.github.NGoedix.videoplayer.kit.Type;

/** What a number means: which way is better and how it reads. */
public enum Kind {
    /** More is better: kills, coins. */
    COUNT,
    /** Milliseconds, less is better: laps, courses. */
    FASTEST,
    /** Milliseconds, more is better: time alive. */
    LONGEST,
    /** 1 is the best there is. */
    PLACE;

    public boolean better(long value, long than) {
        return this == FASTEST || this == PLACE ? value < than : value > than;
    }

    /** A place or a time of zero means nobody measured it. */
    public boolean valid(long value) {
        return this == COUNT ? value >= 0 : value > 0;
    }

    public String words(long value) {
        return switch (this) {
            case COUNT -> Type.number(value);
            case FASTEST -> Type.split(value);
            case LONGEST -> Type.clock(value / 1000 * 1000);
            case PLACE -> Type.ordinal((int) value);
        };
    }

    /** How a new best compares with the old one, e.g. "3 more than before". */
    public String gain(long now, long before) {
        long d = Math.abs(now - before);
        return switch (this) {
            case COUNT -> Type.number(d) + " more than before";
            case FASTEST -> seconds(d) + " faster than before";
            case LONGEST -> d < 1000 ? "just longer than before" : Type.clock(d / 1000 * 1000) + " longer than before";
            case PLACE -> "up from " + Type.ordinal((int) before);
        };
    }

    private static String seconds(long ms) {
        return String.format(java.util.Locale.ROOT, "%.2f s", Math.max(10, ms) / 1000.0);
    }
}
