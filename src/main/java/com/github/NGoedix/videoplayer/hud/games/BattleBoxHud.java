package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.records.PersonalBests;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Random;

/**
 * Battle Box: the duel you are in as two enamel halves meeting on a gold seam, and between rounds who is next.
 *
 * <p>Keys from the server: {@code g.ph} kit, glass, fight or end; {@code g.r} round; {@code g.open} the centre can be
 * captured. Per team {@code m} arena, {@code b} blocks in the centre, {@code e} match decided, {@code res} one letter
 * per round (W, L, D, or - for none), {@code road} the opponent's id per round ("bye" for a break, "?" while not announced). Per player
 * {@code m}: the arena somebody without a match is watching.
 */
public final class BattleBoxHud extends GameHud {

    public BattleBoxHud() {
        super("bb");
    }

    @Override
    public List<HudPiece> pieces() {
        CrownState.listen(new Records());
        Scenes.add("hud.bb.break", "Battle Box HUD, break round", () -> BattleBoxDemo.start(BattleBoxDemo.Mode.BREAK));
        Scenes.add("hud.bb.watch", "Battle Box HUD for spectators", () -> BattleBoxDemo.start(BattleBoxDemo.Mode.WATCH));
        return List.of(new Card());
    }

    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        BattleBoxDemo.fill(g, teams, players, t);
    }

    private final class Card extends Piece {
        private final BattleBoxCard card = new BattleBoxCard();
        /** The layout editor's pretend duel must not end up in the real card. */
        private final BattleBoxCard preview = new BattleBoxCard();

        Card() {
            super("duel", "Battle Box duel");
        }

        @Override
        public int width() {
            return BattleBoxCard.W;
        }

        @Override
        public int height() {
            return BattleBoxCard.H;
        }

        /** On a narrow screen the card reaches over the hotbar, so there it stands above the food bar. */
        @Override
        public int bottomMargin() {
            return clearOfHotbar();
        }

        @Override
        public boolean wanted() {
            return super.wanted() && card.ready();
        }

        @Override
        public void render(GuiGraphics g, float alpha, long now) {
            card.render(g, alpha, now);
        }

        @Override
        public void renderPreview(GuiGraphics g, float alpha, long now) {
            if (preview.ready()) preview.render(g, alpha, now);
        }
    }

    /** The rounds you won, once the game is over; kills and the flawless round come from the general features. */
    private static final class Records implements CrownState.Listener {

        /** The last match ends the game in the same moment, so this waits for the body that has its result. */
        @Override
        public void onGame(GameData was, GameData now) {
            boolean over = CrownState.phase() == CrownState.Phase.RESULTS && now.id().equals("bb") && was.id().equals("bb")
                    && now.all().s("ph", "").equals("end") && !was.all().s("ph", "").equals("end");
            CrownState.Player me = CrownState.me();
            if (!over || me == null) return;
            long won = now.team(me.team()).s("res", "").chars().filter(c -> c == 'W').count();
            PersonalBests.report("bb", "rounds", "Most rounds won", won, false);
        }
    }
}
