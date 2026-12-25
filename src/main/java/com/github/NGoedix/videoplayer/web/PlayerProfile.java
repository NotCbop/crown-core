package com.github.NGoedix.videoplayer.web;

import java.util.List;
import java.util.UUID;

/**
 * A player's career. Someone who was ever on a main event's roster is judged by main events alone, anyone else by minis
 * ({@link #mini}). Exhibition events add to {@code events} and the history, never to coins, places or kills.
 *
 * @param playerId     website id, "" for a player the website does not know ({@link #known})
 * @param mini         the numbers come from mini events
 * @param community    not on the website's player roster: left out of the leaderboard
 * @param events       events played; {@code counted} without exhibitions
 * @param bestPlace    best place by coins in one event, 0 when there is none
 * @param wins         events won in the final (Dodgebolt); finals that were not recorded can't be counted
 * @param average      coins per counted event
 * @param tracksKills  false when no event of theirs recorded kills: hide kills, deaths and kd
 * @param carry        average share of the team's coins, 0-100
 * @param games        per game, strongest first
 * @param history      newest first
 * @param teams        teams played for, most recent first
 * @param barScore     shown with one decimal; meaningless when {@code tier} is UNRANKED
 * @param rank         Bar Score rank among {@code rankOf} players, as on the website's profile page; 0 when unranked
 * @param boardRank    rank in {@code Archive.leaderboard()}, which leaves community players out; 0 for those
 * @param badges       earned automatically, best first
 * @param customBadges written by hand on the website: free text nobody checks, so think before showing it
 */
public record PlayerProfile(String playerId, UUID uuid, String name, boolean mini, boolean community,
                            int events, int counted, int gamesPlayed, int bestPlace, int wins, int coins, double average,
                            int kills, int deaths, double kd, boolean tracksKills, double carry,
                            List<GameAverage> games, List<HistoryEntry> history, List<PastTeam> teams,
                            double barScore, Tier tier, int rank, int rankOf, int boardRank,
                            List<Badge> badges, List<Badge> customBadges) {

    /**
     * @param average  coins per time played
     * @param strength average against everyone's average in this game; 1 = typical, 2 = twice as many
     * @param best     most coins in one event, in {@code bestEvent}
     */
    public record GameAverage(String game, int played, double average, double strength, int best, EventInfo bestEvent) {}

    /**
     * @param team      colour id, "" without a team; {@code teamName} is the event's own name for it
     * @param of        how many players took part
     * @param teamPlace 0 without a team
     * @param champion  their team won the final
     */
    public record HistoryEntry(EventInfo event, String team, String teamName, int teamRgb, int coins, int place, int of,
                               int kills, int deaths, int teamPlace, boolean champion) {}

    /** @param name the classic name; {@code events} how many they played for it */
    public record PastTeam(String teamId, String name, int rgb, int events) {}

    /** @param id a stable key for an icon: top_earner, most_kills, most_deaths, veteran, event_mvp, event_killer, glass_cannon, first_place, podium, custom */
    public record Badge(String id, String label, String text, int rgb) {}

    /** False for somebody who never played: every number is 0 and every list empty. */
    public boolean known() {
        return !playerId.isEmpty();
    }

    /** The game they are strongest at compared to everyone else, null without one. */
    public GameAverage bestGame() {
        return games.isEmpty() ? null : games.getFirst();
    }

    /** The counted event with the most coins, null without one. */
    public HistoryEntry bestEvent() {
        HistoryEntry best = null;
        for (HistoryEntry h : history) {
            if ((mini || h.event().canon()) && (best == null || h.coins() > best.coins())) best = h;
        }
        return best;
    }

    static PlayerProfile unknown(UUID uuid, String name) {
        return new PlayerProfile("", uuid, name == null ? "" : name, false, true, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, 0,
                List.of(), List.of(), List.of(), 0, Tier.UNRANKED, 0, 0, 0, List.of(), List.of());
    }
}
