package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.records.PersonalBests;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Random;

/**
 * Dodgebolt, the final: the court from above with everybody where they stand, the arrows, and the ice as it shrinks,
 * under the winged bar of the event's own duel banner. See {@link DodgeboltDuel} for the keys.
 */
public final class DodgeboltHud extends GameHud {

    public DodgeboltHud() {
        super("db");
    }

    @Override
    public List<HudPiece> pieces() {
        Scenes.add("hud.db.play", "Dodgebolt HUD, on the court", DodgeboltDemo::play);
        Scenes.add("hud.db.end", "Dodgebolt HUD, the last shot", DodgeboltDemo::end);
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onGame(GameData was, GameData now) {
                keepRecord(was, now);
            }
        });
        return List.of(new DodgeboltPiece(this));
    }

    /** Your hits are final once a team has its third round; joining after that is no news. */
    private void keepRecord(GameData was, GameData now) {
        if (Demo.active() || !game.equals(was.id()) || !game.equals(now.id())) return;
        if (DodgeboltDuel.of(was).part() == DodgeboltDuel.Part.WON || DodgeboltDuel.of(now).part() != DodgeboltDuel.Part.WON) return;
        int hits = now.me().i("h", 0);
        if (hits > 0) PersonalBests.report(game, "hits", "Most hits in a final", hits, false);
    }

    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        DodgeboltDemo.fill(g, players);
    }
}
