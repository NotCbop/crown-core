package com.github.NGoedix.videoplayer.records;

import com.github.NGoedix.videoplayer.kit.Type;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

/** How records are talked about. Measures that CrownCore collects itself have proper words, others use their label. */
final class Wording {

    static final String KILLS = "kills", TAGS = "tags", COINS = "coins", TEAM_PLACE = "team_place", PLACE = "place", ALIVE = "alive";

    private static final List<String> ORDER = List.of("lap", "course", "race", KILLS, TAGS, "walls", COINS, PLACE, TEAM_PLACE, ALIVE);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_YEAR = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    private Wording() {}

    static int rank(String measure) {
        // Per-map measures carry the map behind a dot: "lap.clouds2".
        int dot = measure.indexOf('.'), i = ORDER.indexOf(dot < 0 ? measure : measure.substring(0, dot));
        return i < 0 ? 5 : i;
    }

    /** The few words under a number on its plate. */
    static String caption(Track t) {
        long n = t.best().value();
        return switch (t.measure) {
            case KILLS -> n == 1 ? "kill" : "kills";
            case TAGS -> n == 1 ? "tag" : "tags";
            case COINS -> n == 1 ? "coin" : "coins";
            case PLACE -> "on your own";
            case TEAM_PLACE -> "with your team";
            case ALIVE -> "alive";
            default -> shortened(t.label());
        };
    }

    /** "Fastest lap on Clouds II" is clear as "lap on Clouds II" once a time stands above it; a lone "room" is not. */
    private static String shortened(String label) {
        for (String word : new String[]{"Most ", "Fastest ", "Longest "}) {
            if (label.startsWith(word) && label.indexOf(' ', word.length()) > 0) return label.substring(word.length());
        }
        return lower(label);
    }

    private static String lower(String s) {
        return s.isEmpty() ? "" : s.substring(0, 1).toLowerCase(Locale.ROOT) + s.substring(1);
    }

    /** The result on its own: "9 kills", "3rd with your team", "Fastest lap, 0:41.20". */
    static String phrase(Track t) {
        return phrase(t, t.label() + ", " + t.kind.words(t.best().value()));
    }

    /** The same inside a list, where a comma would be confusing. */
    static String inList(Track t) {
        return phrase(t, lower(t.label()) + " (" + t.kind.words(t.best().value()) + ")");
    }

    private static String phrase(Track t, String other) {
        return switch (t.measure) {
            case KILLS, TAGS, COINS, PLACE, TEAM_PLACE, ALIVE -> t.kind.words(t.best().value()) + " " + caption(t);
            default -> other;
        };
    }

    /** "today", "yesterday", "3 days ago", "12 December". */
    static String when(long at) {
        LocalDate day = day(at), today = LocalDate.now();
        long ago = ChronoUnit.DAYS.between(day, today);
        if (ago <= 0) return "today";
        if (ago == 1) return "yesterday";
        if (ago < 7) return ago + " days ago";
        return (day.getYear() == today.getYear() ? DAY : DAY_YEAR).format(day);
    }

    /** "Set yesterday on Dunes"; the map is left out when unknown. */
    static String setWhere(Mark m) {
        return "Set " + when(m.at()) + (m.map().isEmpty() ? "" : " on " + m.map());
    }

    static String records(int n) {
        return Type.count(n, "new best", "new bests");
    }

    private static LocalDate day(long at) {
        return LocalDate.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault());
    }
}
