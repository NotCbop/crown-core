package com.github.NGoedix.videoplayer.web;

import java.util.List;
import java.util.UUID;

/** One game of one event: every team and every player with a result in it, best first. */
public record GameResult(String game, List<TeamScore> teams, List<PlayerScore> players) {

    public record TeamScore(String teamId, String name, int rgb, int coins, int place) {}

    public record PlayerScore(String playerId, UUID uuid, String name, String team, int coins, int place) {}
}
