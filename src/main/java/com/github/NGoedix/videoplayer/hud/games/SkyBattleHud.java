package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.records.PersonalBests;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Random;

/**
 * Sky Battle: the arena from the side with the border closing in on you and your team.
 *
 * <p>Keys. Game: {@code s} wait, live or break; {@code n} round; {@code x z r} middle and first radius of the border;
 * {@code u1 u2 d1 d2} ceiling and floor, first and last height; {@code o} wiped teams in order; {@code w} winner of
 * every finished round ("" when nobody won it). Player: {@code k} kills this round, {@code pl} place this round.
 */
public final class SkyBattleHud extends GameHud {

    private final SkyBattleDemo demo = new SkyBattleDemo();

    public SkyBattleHud() {
        super("skb");
    }

    @Override
    public List<HudPiece> pieces() {
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onGame(GameData was, GameData now) {
                if (game.equals(was.id()) && game.equals(now.id())) roundEnded(was, now);
            }
        });
        Scenes.add("hud.skb.overtime", "Sky Battle overtime", () -> demo.startAt(SkyBattleDemo.OVERTIME - 1.5f));
        Scenes.add("hud.skb.break", "Sky Battle between rounds", () -> demo.startAt(SkyBattleDemo.BREAK - 1f));
        Piece battlefield = new Piece("arena", "Sky Battle arena") {
            private final SkyBattlePanel panel = new SkyBattlePanel();

            @Override
            public int width() {
                return SkyBattlePanel.W;
            }

            @Override
            public int height() {
                return SkyBattlePanel.H;
            }

            /** In a narrow window the corner reaches over the hotbar: then the panel stands above it. */
            @Override
            public int bottomMargin() {
                return clearOfHotbar();
            }

            @Override
            public void render(GuiGraphics g, float alpha, long now) {
                panel.render(g, data(), alpha);
            }
        };
        return List.of(battlefield);
    }

    private void roundEnded(GameData was, GameData now) {
        List<String> winners = now.all().strings("w");
        if (Demo.active() || winners.size() <= was.all().strings("w").size()) return;
        int kills = now.me().i("k", 0);
        if (kills > 0) PersonalBests.report(game, "round_kills", "Most kills in a round", kills, false);
    }

    @Override
    public void demo(JsonObject g, JsonObject teams, JsonObject players, Random random, float t) {
        demo.fill(g, players, random, t);
    }
}
