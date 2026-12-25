package com.github.NGoedix.videoplayer.replay.ui;

import com.github.NGoedix.videoplayer.kit.Type;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Actor;
import com.github.NGoedix.videoplayer.replay.format.ReplayHeader.Mark;
import com.github.NGoedix.videoplayer.stream.StreamerMode;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/** How dates, lengths and events of a replay are said. */
final class Words {

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT);
    private static final DateTimeFormatter WEEKDAY = DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH);
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH);
    private static final DateTimeFormatter DAY_AND_YEAR = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    private Words() {}

    /** "Today, 21:40", "Yesterday, 21:40", "Saturday, 21:40", "14 October, 21:40". */
    static String when(long epochMillis) {
        if (epochMillis <= 0) return "Some time ago";
        ZonedDateTime at = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault());
        LocalDate today = LocalDate.now(), day = at.toLocalDate();
        long ago = ChronoUnit.DAYS.between(day, today);
        String said = ago == 0 ? "Today" : ago == 1 ? "Yesterday" : ago > 1 && ago < 7 ? WEEKDAY.format(day)
                : day.getYear() == today.getYear() ? DAY.format(day) : DAY_AND_YEAR.format(day);
        return said + ", " + CLOCK.format(at);
    }

    /** A moment of a replay, "1:02"; the second that is running, not rounded. */
    static String time(double seconds) {
        int s = (int) Math.max(0, seconds + 1e-6);
        return s / 60 + ":" + String.format(Locale.ROOT, "%02d", s % 60);
    }

    /** What the replay is called in a sentence: "Sky Battle on Sample Isle". */
    static String name(ReplayHeader h) {
        String title = h.shownTitle().isBlank() ? "This replay" : h.shownTitle();
        return h.map.isBlank() || !h.title.isBlank() ? title : title + " on " + h.map;
    }

    /** "Crown Championship, game 3 of 8". */
    static String event(ReplayHeader h) {
        String game = h.number <= 0 ? "" : "game " + h.number + (h.of >= h.number ? " of " + h.of : "");
        if (h.event.isBlank()) return game.isEmpty() ? "" : Character.toUpperCase(game.charAt(0)) + game.substring(1);
        return game.isEmpty() ? h.event : h.event + ", " + game;
    }

    /** "Marlow eliminated by Kestrel9". */
    static String mark(ReplayHeader h, Mark m) {
        Actor about = h.actor(m.actor()), other = h.actor(m.other());
        String who = about == null ? "" : StreamerMode.shown(about.name());
        return switch (m.kind()) {
            case Mark.KILL, Mark.OUT -> about == null ? (m.text().isBlank() ? "Somebody is out" : m.text())
                    : other == null || other == about ? who + " is out" : who + " eliminated by " + StreamerMode.shown(other.name());
            case Mark.START -> "The game starts";
            case Mark.END -> "The game ends";
            default -> about == null ? m.text() : m.text().contains(about.name()) ? m.text().replace(about.name(), who) : who + ": " + m.text();
        };
    }

    /** "0.25x", "4x". */
    static String speed(float s) {
        return (s == Math.round(s) ? String.valueOf(Math.round(s)) : String.valueOf(Math.round(s * 100) / 100f)) + "x";
    }

    static String size(long bytes) {
        long mb = Math.round(bytes / 1048576.0);
        return mb < 1 ? "under 1 MB" : Type.number(mb) + " MB";
    }
}
