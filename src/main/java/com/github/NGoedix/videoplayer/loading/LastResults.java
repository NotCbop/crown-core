package com.github.NGoedix.videoplayer.loading;

import com.github.NGoedix.videoplayer.Reference;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.Games;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;

/**
 * Where your team finished the last time you played each game, so the loading screen can bring it up when that game comes
 * back, usually an event later. Taken from the recap the server sends after a game and kept on this computer.
 */
final class LastResults implements CrownState.Listener {

    private static final Gson GSON = new Gson();
    private static final Map<String, Integer> PLACES = new HashMap<>();
    /** Set by demo scenes; never saved. */
    private static final Map<String, Integer> PRETEND = new HashMap<>();

    static void register() {
        load();
        CrownState.listen(new LastResults());
    }

    /** Your team's place in that game last time, 0 when it is not known. */
    static int place(String game) {
        return Demo.active() ? PRETEND.getOrDefault(game, 0) : PLACES.getOrDefault(game, 0);
    }

    static void pretend(String game, int place) {
        PRETEND.put(game, place);
    }

    @Override
    public void onShot(String topic, JsonObject data) {
        CrownState.Team mine = CrownState.myTeam();
        if (!topic.equals("recap") || mine == null || Demo.active() || !data.has("game") || data.has("test")) return;
        Games.Game game = Games.of(data.get("game").getAsString());
        int place = game == null ? 0 : placeOf(mine.id(), data);
        if (place == 0) return;
        PLACES.put(game.id(), place);
        save();
    }

    /** Counted from the coins of that game: {@code place} in a recap may mean the event's standings. */
    private static int placeOf(String team, JsonObject recap) {
        if (!recap.has("teams") || !recap.get("teams").isJsonArray()) return 0;
        JsonArray teams = recap.getAsJsonArray("teams");
        long mine = -1, best = 0;
        for (JsonElement e : teams) {
            JsonObject t = e.getAsJsonObject();
            long coins = coins(t);
            best = Math.max(best, coins);
            if (t.has("id") && t.get("id").getAsString().equals(team)) mine = coins;
        }
        if (mine < 0 || best == 0) return 0;
        int place = 1;
        for (JsonElement e : teams) {
            if (coins(e.getAsJsonObject()) > mine) place++;
        }
        return place;
    }

    /** What the team made in that game; its event total is {@code total}. */
    private static long coins(JsonObject team) {
        return team.has("coins") ? team.get("coins").getAsLong() : 0;
    }

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("crown-last-results.json");
    }

    private static void load() {
        try {
            if (!Files.exists(file())) return;
            JsonObject o = GSON.fromJson(Files.readString(file()), JsonObject.class);
            if (o != null) for (String game : o.keySet()) PLACES.put(game, o.get(game).getAsInt());
        } catch (IOException | RuntimeException e) {
            Reference.LOGGER.warn("Could not read the last results: {}", e.toString());
        }
    }

    private static void save() {
        try {
            Path file = file(), half = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(half, GSON.toJson(PLACES));
            Files.move(half, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Reference.LOGGER.warn("Could not save the last results: {}", e.toString());
        }
    }
}
