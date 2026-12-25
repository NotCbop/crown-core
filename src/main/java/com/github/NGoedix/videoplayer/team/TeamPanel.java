package com.github.NGoedix.videoplayer.team;

import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.settings.CrownConfig;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Your teammates: faces, hearts, who is out. What may be seen is the server's decision, sent as
 * {@code state;teampanel;{"show":true,"hearts":true,"distance":false}} whenever the game changes it.
 */
public final class TeamPanel {

    /**
     * @param show     the panel may be there at all
     * @param hearts   health may be shown; without it a face only says in or out
     * @param distance how far away a teammate in sight is
     */
    record Rules(boolean show, boolean hearts, boolean distance) {
        static final Rules USUAL = new Rules(true, true, false);
    }

    private static final TeamPiece PIECE = new TeamPiece();
    /** What this server said; a demo ending does not make it say it again. */
    private static Rules rules = Rules.USUAL;
    /** Forced by a demo scene: the rules, or null, and the look, or -1 for the player's own choice. */
    private static Rules demoRules;
    private static int demoStyle = -1;

    private TeamPanel() {}

    public static void register() {
        Hud.add(PIECE);
        CrownConfig.teamHudMe.onChange(v -> PIECE.sync());
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onTeams(List<CrownState.Team> was, List<CrownState.Team> now) {
                PIECE.sync();
            }

            @Override
            public void onPlayers(Map<UUID, CrownState.Player> was, Map<UUID, CrownState.Player> now) {
                PIECE.sync();
            }

            @Override
            public void onShot(String topic, JsonObject data) {
                if (topic.equals("teampanel")) setRules(new GameData.Bag(data));
            }

            @Override
            public void onClear() {
                demoRules = null;
                demoStyle = -1;
                PIECE.sync();
            }
        });
        CrownState.onLeave(() -> rules = Rules.USUAL);
        TeamDemo.register();
    }

    private static void setRules(GameData.Bag b) {
        rules = new Rules(b.b("show", true), b.b("hearts", true), b.b("distance", false));
    }

    static Rules rules() {
        if (demoRules != null) return demoRules;
        return Demo.active() ? Rules.USUAL : rules;
    }

    static int style() {
        return demoStyle >= 0 ? demoStyle : CrownConfig.teamHudStyle.get();
    }

    /** The scene's cast is ready: nothing that happened before it counts. */
    static void beginDemo(int style, Rules pretend) {
        demoStyle = style;
        demoRules = pretend;
        PIECE.forget();
    }
}
