package com.github.NGoedix.videoplayer.web;

import java.util.List;

/**
 * A whole event. For one that is still to come the teams are its rosters, with no coins and place 0.
 *
 * @param teams   best first; empty for a mini without teams
 * @param players best first
 * @param games   in play order
 */
public record EventDetail(EventInfo event, List<TeamResult> teams, List<PlayerResult> players, List<GameResult> games) {

    /** The final, null when it was not recorded: then call {@code teams.getFirst()} the top team, not the champion. */
    public Dodgebolt dodgebolt() {
        return event.dodgebolt();
    }

    public TeamResult team(String teamId) {
        for (TeamResult t : teams) if (t.teamId().equals(teamId)) return t;
        return null;
    }

    public GameResult game(String gameId) {
        for (GameResult g : games) if (g.game().equals(gameId)) return g;
        return null;
    }
}
