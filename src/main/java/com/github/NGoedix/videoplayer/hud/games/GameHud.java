package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Random;

/**
 * The HUD made for one game: one or two {@link HudPiece}s that only this game shows. The keys it reads from
 * {@link GameData} are the ones its plugin collector ({@code com.crown.state.games.<Same name>Collector}) sends.
 */
public abstract class GameHud {

    /** Server id of the game, e.g. "skb". */
    public final String game;

    protected GameHud(String game) {
        this.game = game;
    }

    public abstract List<HudPiece> pieces();

    /**
     * Fills in believable demo values. {@code g} takes the whole-game keys, {@code teams}/{@code players} one object
     * per team id / player uuid (already present, just add keys). {@code t} is seconds since the demo began, so values
     * can move.
     */
    public abstract void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t);

    /** A piece that shows while this game is on and its data has arrived. */
    public abstract class Piece extends HudPiece {
        private GameData last = GameData.EMPTY;

        protected Piece(String id, String title) {
            super("game." + GameHud.this.game + "." + id, title);
        }

        @Override
        public String game() {
            return game;
        }

        @Override
        public boolean wanted() {
            CrownState.Phase phase = CrownState.phase();
            return CrownConfig.gameHud.get() && game.equals(CrownState.event().game()) && game.equals(CrownState.game().id())
                    && phase.inGame() && phase != CrownState.Phase.RESULTS;
        }

        /** This game's data. When it is already gone while the piece slides out, the last there was. */
        protected GameData data() {
            if (game.equals(CrownState.game().id())) last = CrownState.game();
            return last;
        }

        /** Game panels live in the free corner above the hotbar's right side. */
        @Override
        public float defaultX() {
            return 1f;
        }

        @Override
        public float defaultY() {
            return 1f;
        }
    }
}
