package com.github.NGoedix.videoplayer.web;

import java.time.LocalDate;
import java.util.List;

/**
 * One event as lists show it.
 *
 * @param date        null when the website's text is not a date
 * @param dateText    "November 21, 2026", or the website's own text when it is not a date
 * @param season      "Season 2"; "" on minis
 * @param canon       false = exhibition: it counts as played and for nothing else. Always false on minis
 * @param theme       "", "halloween" or "christmas"
 * @param games       mod game ids in play order, without Dodgebolt; each one resolves with {@code Games.of}
 * @param dodgebolt   the final, null when it was not recorded
 * @param played      false for an event that is still to come
 * @param tracksKills false when kills and deaths were not recorded (all of season 1): hide them
 */
public record EventInfo(String id, String name, LocalDate date, String dateText, String season, boolean canon, boolean mini,
                        String theme, List<String> games, Dodgebolt dodgebolt, boolean played, boolean tracksKills) {
}
