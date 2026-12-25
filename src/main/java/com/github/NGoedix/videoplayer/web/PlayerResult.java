package com.github.NGoedix.videoplayer.web;

import java.util.Map;
import java.util.UUID;

/**
 * One player's event.
 *
 * @param uuid    null when the website has none
 * @param team    colour id, "" for someone without a team (minis)
 * @param place   by coins among everyone in the event, shared on ties; 0 when the event was not played
 * @param perGame mod game id to coins; only games the player has a result in
 */
public record PlayerResult(String playerId, UUID uuid, String name, String team, int coins, int place, int kills, int deaths,
                           Map<String, Integer> perGame) {
}
