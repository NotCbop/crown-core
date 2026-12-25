package com.github.NGoedix.videoplayer.web;

import java.util.List;
import java.util.Map;

/**
 * One team's event. Coins are the sum of its players' coins, as on the website (not the multiplied score of the event).
 *
 * @param teamId  colour id, "blue"
 * @param name    the name in that event, seasonal ones included
 * @param players best first
 */
public record TeamResult(String teamId, String name, int rgb, int coins, int place, int kills, int deaths,
                         Map<String, Integer> perGame, List<PlayerResult> players) {
}
