package com.github.NGoedix.videoplayer.settings;

import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Games;

/**
 * A field of view of your choice for each game. The game's own option is never touched: this only changes what the
 * camera is told ({@code mixin/GameRendererFovMixin}), so nothing has to be put back after a crash.
 */
public final class GameFov {

    public static final int MIN = 30, MAX = 110;
    private static final int OWN = 0;
    private static final long EASE_MS = 400;

    /** What the editor shows right now, -1 while it is closed. */
    private static int preview = -1;
    private static int aim = OWN;
    private static double from, shown;
    private static long turnedAt;
    private static String gameSeen = "";
    private static String gameId = "";

    private GameFov() {}

    /** @return the field of view to use, given the player's own */
    public static double apply(double own) {
        int wanted = preview >= 0 ? preview : chosen();
        long now = Motion.now();
        if (wanted != aim) {
            from = shown <= 0 ? own : shown;
            aim = wanted;
            turnedAt = now;
        }
        double target = aim == OWN ? own : aim;
        float p = Motion.progress(now, turnedAt, 0, EASE_MS);
        shown = p >= 1f ? target : from + (target - from) * Motion.smooth(p);
        return shown;
    }

    private static int chosen() {
        if (!CrownConfig.gameFov.get() || CrownConfig.fovByGame.isEmpty() || !CrownState.phase().inGame()) return OWN;
        return of(id(CrownState.event().game()));
    }

    private static String id(String game) {
        if (!game.equals(gameSeen)) {
            Games.Game known = Games.of(game);
            gameSeen = game;
            gameId = known == null ? game : known.id();
        }
        return gameId;
    }

    /** The one picked for a game, 0 when it uses the player's own. */
    static int of(String game) {
        int v = CrownConfig.fovByGame.getOrDefault(game, OWN);
        return v == OWN ? OWN : Math.max(MIN, Math.min(MAX, v));
    }

    /** @param value 0 for "same as mine" */
    static void pick(String game, int value) {
        if (value == OWN) CrownConfig.fovByGame.remove(game);
        else CrownConfig.fovByGame.put(game, value);
        CrownConfig.save();
    }

    /** Shows a value in the world behind the editor (0 = the player's own); -1 ends it. */
    static void preview(int value) {
        preview = value;
    }
}
