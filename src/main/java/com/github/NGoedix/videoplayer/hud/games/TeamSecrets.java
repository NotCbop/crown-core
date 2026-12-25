package com.github.NGoedix.videoplayer.hud.games;

import com.github.NGoedix.videoplayer.hud.Hud;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.util.Util;

import java.util.Map;

/**
 * The game's data with what only your own team may know put back in. The server sends everybody the same game body, so
 * it leaves out what the other teams must not read; that comes in a body of its own ({@link OwnTeam}), or is something
 * this client sees for itself. Demo and preview data has it all in place already.
 */
class TeamSecrets {

    private static final long REFRESH_MS = 200;

    private GameData sent = GameData.EMPTY, own = GameData.EMPTY, whole = GameData.EMPTY;
    private String shown = "";
    private long at;

    /** The team on show, which need not be yours while you watch somebody; add what this client sees of it. */
    protected void team(CrownState.Team team, GameData sent, JsonObject keys) {
    }

    final GameData with(GameData data, CrownState.Team onShow) {
        if (Demo.active() || Hud.editing || data.id().isEmpty()) return data;
        long now = Util.getMillis();
        String id = onShow == null ? "" : onShow.id();
        GameData secret = OwnTeam.data(data.id());
        if (data == sent && secret == own && id.equals(shown) && now - at < REFRESH_MS) return whole;
        sent = data;
        own = secret;
        shown = id;
        at = now;
        whole = new GameData(data.id(), merge(data, secret, onShow));
        return whole;
    }

    private JsonObject merge(GameData data, GameData secret, CrownState.Team onShow) {
        JsonObject teams = new JsonObject(), players = new JsonObject(), root = new JsonObject();
        for (CrownState.Team t : CrownState.teams()) {
            JsonObject keys = both(data.team(t.id()), secret.team(t.id()));
            if (onShow != null && t.id().equals(onShow.id())) team(t, data, keys);
            teams.add(t.id(), keys);
        }
        for (CrownState.Player p : CrownState.players().values()) {
            players.add(p.id().toString(), both(data.player(p.id()), secret.player(p.id())));
        }
        root.addProperty("id", data.id());
        root.add("g", both(data.all(), secret.all()));
        root.add("t", teams);
        root.add("p", players);
        return root;
    }

    private static JsonObject both(GameData.Bag open, GameData.Bag secret) {
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : open.json().entrySet()) out.add(e.getKey(), e.getValue());
        for (Map.Entry<String, JsonElement> e : secret.json().entrySet()) out.add(e.getKey(), e.getValue());
        return out;
    }
}
