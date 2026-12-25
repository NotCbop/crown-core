package com.github.NGoedix.videoplayer.web;

import java.util.List;
import java.util.UUID;

/**
 * A player's career. Someone who was ever on a main event's roster is judged by main events alone, anyone else by minis
 * ({@link #mini}). Exhibition events add to {@code events} and the history, never to coins, places or kills.
 *
 * @param playerId    website id, "" for a player the website does not know ({@link #known})
 * @param mini        the numbers come from mini events
 * @param events      events played, exhibitions included
 * @param bestPlace   best place by coins in one event, 0 when there is none
 * @param wins        events won in the final (Dodgebolt); finals that were not recorded can't be counted
 * @param average     coins per event that counts
 * @param tracksKills false when no event of theirs recorded kills: hide kills, deaths and kd
 * @param carry       average share of the team's coins, 0-100
 * @param coinRecord  nobody earned more coins in one event
 * @param recordGame  the first game they are on the all-time top ten of, "" without one
 * @param games       per game, strongest first
 * @param history     newest first
 * @param barScore    shown with one decimal; meaningless when {@code tier} is UNRANKED
 * @param rank        Bar Score rank among {@code rankOf} players, as on the website's profile page; 0 when unranked
 */
public record PlayerProfile(String playerId, UUID uuid, String name, boolean mini, int events, int bestPlace, int wins, int coins,
                            double average, int kills, int deaths, double kd, boolean tracksKills, double carry, boolean coinRecord,
                            String recordGame, List<GameAverage> games, List<HistoryEntry> history,
                            double barScore, Tier tier, int rank, int rankOf) {

    /**
     * @param average  coins per time played
     * @param strength average against everyone's average in this game; 1 = typical, 2 = twice as many
     * @param best     most coins in one event
     */
    public record GameAverage(String game, int played, double average, double strength, int best) {}

    /**
     * @param team      colour id, "" without a team; {@code teamName} is the event's own name for it
     * @param of        how many players took part
     * @param teamPlace 0 without a team
     * @param champion  their team won the final
     */
    public record HistoryEntry(EventInfo event, String team, String teamName, int coins, int place, int of,
                               int kills, int deaths, int teamPlace, boolean champion) {}

    /** False for somebody who never played: every number is 0 and every list empty. */
    public boolean known() {
        return !playerId.isEmpty();
    }

    /** The game they are strongest at compared to everyone else, null without one. */
    public GameAverage bestGame() {
        return games.isEmpty() ? null : games.getFirst();
    }

    static PlayerProfile unknown(UUID uuid, String name) {
        return new PlayerProfile("", uuid, name == null ? "" : name, false, 0, 0, 0, 0, 0, 0, 0, 0, false, 0, false, "",
                List.of(), List.of(), 0, Tier.UNRANKED, 0, 0);
    }
}
