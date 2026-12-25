package com.github.NGoedix.videoplayer.records;

import com.github.NGoedix.videoplayer.state.CrownState;

import java.util.Collection;

/** The latest totals of the game being played. Coins and places are left alone while the final's are secret. */
final class Tally {

    boolean seen;
    int kills;
    long coins;
    /** 0 until known. */
    int place;
    int teamPlace;

    void clear() {
        seen = false;
        kills = place = teamPlace = 0;
        coins = 0;
    }

    void players(CrownState.Player me, Collection<CrownState.Player> all, CrownState.Event e) {
        if (me.team().isEmpty()) return;
        seen = true;
        kills = Math.max(kills, me.kills());
        if (e.hold() || e.phase() != CrownState.Phase.RESULTS || me.game() <= 0) return;
        coins = me.game();
        if (all.size() < 2) return;
        place = 1;
        for (CrownState.Player p : all) if (p.game() > coins) place++;
    }

    void team(CrownState.Team mine, int teams, CrownState.Event e) {
        if (mine == null || teams < 2 || e.hold() || e.phase() != CrownState.Phase.RESULTS || mine.game() <= 0) return;
        teamPlace = mine.gamePlace();
    }
}
