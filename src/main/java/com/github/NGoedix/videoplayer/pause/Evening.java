package com.github.NGoedix.videoplayer.pause;

import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Games;
import com.google.gson.JsonObject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Where your team came in each game of this event. The server only sends the game being played, so the last standings
 * of every game are kept here; its results ({@code recap}) correct them. Survives a reconnect, not a new event.
 */
final class Evening implements CrownState.Listener {

    /** By event, so that a demo in between does not cost the real one its places. */
    private static final Map<String, Map<String, Integer>> EVENINGS = new HashMap<>();
    private static Map<String, Integer> places = new HashMap<>();

    private Evening() {}

    static void register() {
        CrownState.listen(new Evening());
    }

    /** Your team's place in a finished game, 0 when it is not known. */
    static int place(String game) {
        return places.getOrDefault(key(game), 0);
    }

    static void pretend(Map<String, Integer> known) {
        places.putAll(known);
    }

    private static String key(String game) {
        Games.Game known = Games.of(game);
        return known == null ? game : known.id();
    }

    @Override
    public void onEvent(CrownState.Event was, CrownState.Event now) {
        places = EVENINGS.computeIfAbsent(now.id().isEmpty() ? now.name() : now.id(), id -> new HashMap<>());
    }

    @Override
    public void onTeams(List<CrownState.Team> was, List<CrownState.Team> now) {
        CrownState.Event e = CrownState.event();
        CrownState.Team mine = CrownState.myTeam();
        if (mine == null || e.hold() || !e.phase().inGame() || e.game().isEmpty() || e.game().equals("db")) return;
        for (CrownState.Team t : now) {
            if (t.game() > 0) {
                places.put(key(e.game()), mine.gamePlace());
                return;
            }
        }
    }

    @Override
    public void onShot(String topic, JsonObject data) {
        if (!topic.equals("recap")) return;
        GameData.Bag recap = new GameData.Bag(data);
        int place = recap.i("place", 0);
        if (place > 0 && recap.has("game")) places.put(key(recap.s("game", "")), place);
    }
}
