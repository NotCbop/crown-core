package com.github.NGoedix.videoplayer.events;

import com.github.NGoedix.videoplayer.web.EventInfo;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The website writes "Crown Championship 13: Christmas Carnage" and "Crown Championship | Mini 41"; pages want the parts. */
final class EventText {

    private static final Pattern NUMBER = Pattern.compile("(?:Championship|Mini|CC|#)\\s*#?(\\d{1,3})", Pattern.CASE_INSENSITIVE);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    /** By day, and by number for two on the same day. */
    static final Comparator<EventInfo> OLDEST_FIRST = Comparator.comparing((EventInfo e) -> e.date() == null ? LocalDate.EPOCH : e.date())
            .thenComparingInt(e -> number(e).isEmpty() ? 0 : Integer.parseInt(number(e)));

    private EventText() {}

    /** "13", or "" when the event has none. */
    static String number(EventInfo e) {
        Matcher m = NUMBER.matcher(e.name());
        return m.find() ? m.group(1) : "";
    }

    /** The part worth writing big: the event's own title when it has one, else its series and number. */
    static String title(EventInfo e) {
        String name = plain(e.name());
        int colon = name.indexOf(": ");
        return colon > 0 ? name.substring(colon + 2) : name;
    }

    /** What the title leaves out: which event it was and when. */
    static String subtitle(EventInfo e) {
        String name = plain(e.name());
        int colon = name.indexOf(": ");
        String text = colon > 0 ? name.substring(0, colon) + ", " + e.dateText() : e.dateText();
        return e.mini() || e.canon() || !e.played() ? text : text + ", an exhibition";
    }

    /** For a line in a list: "Event 13", "Mini 41". */
    static String shortName(EventInfo e) {
        String n = number(e);
        return n.isEmpty() ? title(e) : (e.mini() ? "Mini " : "Event ") + n;
    }

    static String day(EventInfo e) {
        return e.date() == null ? "" : DAY.format(e.date());
    }

    /** The string of pennants an event hangs on: its season, or for minis the month. */
    static String group(EventInfo e) {
        if (!e.season().isEmpty()) return e.season();
        return e.date() == null ? "Undated" : MONTH.format(e.date());
    }

    /** Three heads that say Halloween or Christmas without pointing at one team. */
    static List<String> mascots(String theme) {
        return "christmas".equals(theme) ? List.of("green", "red", "purple") : List.of("purple", "orange", "lime");
    }

    private static String plain(String name) {
        int bar = name.indexOf('|');
        return bar < 0 ? name : name.substring(bar + 1).trim();
    }
}
