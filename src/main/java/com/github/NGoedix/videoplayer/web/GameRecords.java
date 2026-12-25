package com.github.NGoedix.videoplayer.web;

import java.util.List;
import java.util.UUID;

/**
 * All-time bests of canon main events, best first in every list.
 *
 * @param games   per game the best single results (up to 10); games nobody scored in are left out
 * @param players most coins by one player in one event (up to 10)
 * @param teams   most coins by one team in one event (up to 10), summed from its players
 */
public record GameRecords(List<GameTop> games, List<PlayerRecord> players, List<TeamRecord> teams) {

    public record GameTop(String game, List<PlayerRecord> top) {
        public PlayerRecord best() {
            return top.getFirst();
        }
    }

    public record PlayerRecord(String playerId, UUID uuid, String name, String team, EventInfo event, int coins) {}

    public record TeamRecord(String teamId, String name, int rgb, EventInfo event, int coins) {}

    public PlayerRecord best(String game) {
        for (GameTop g : games) if (g.game().equals(game)) return g.best();
        return null;
    }
}
