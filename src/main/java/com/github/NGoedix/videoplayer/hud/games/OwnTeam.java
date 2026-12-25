package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;

/** {@link CrownState#own()} of one game, or what the layout editor pretends. */
final class OwnTeam {

    private OwnTeam() {}

    static GameData data(String game) {
        GameData now = Hud.editing ? CrownState.game() : CrownState.own();
        return now.id().equals(game) ? now : GameData.EMPTY;
    }
}
