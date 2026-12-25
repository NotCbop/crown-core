package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.hud.HudPiece;
import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.Games;

import java.util.List;

/** All the game HUDs, and one demo scene for each. */
public final class GameHuds {

    public static final List<GameHud> ALL = List.of(
            new AceRaceHud(),
            new BattleBoxHud(),
            new BingoButFastHud(),
            new BuildMartHud(),
            new GridRunnersHud(),
            new HoleInTheWallHud(),
            new MeltdownHud(),
            new ParkourTagHud(),
            new ParkourWarriorHud(),
            new SkyBattleHud(),
            new SurvivalGamesHud(),
            new SandsOfTimeHud(),
            new TgttosHud(),
            new RocketSpleefHud(),
            new RailroadRushHud(),
            new DodgeboltHud());

    private GameHuds() {}

    public static GameHud of(String game) {
        for (GameHud h : ALL) if (h.game.equals(game)) return h;
        return null;
    }

    public static void register() {
        for (GameHud hud : ALL) {
            for (HudPiece piece : hud.pieces()) Hud.add(piece);
            Scenes.add("hud." + hud.game, Games.name(hud.game) + " HUD", () -> Demo.start(hud.game));
        }
    }
}
