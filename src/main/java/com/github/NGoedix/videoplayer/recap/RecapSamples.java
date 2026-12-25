package com.github.NGoedix.videoplayer.recap;

import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.GameData;
import com.github.NGoedix.videoplayer.state.Teams;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Made-up results on top of the {@link Demo} event, in the same JSON the plugin sends. */
final class RecapSamples {

    interface Adder {
        void add(String id, String title, Runnable start);
    }

    private RecapSamples() {}

    static void scenes(Adder scenes) {
        scenes.add("recap", "Results after Sky Battle", () -> play("skb", true, false));
        scenes.add("recap.bb", "Results after Battle Box", () -> play("bb", true, false));
        scenes.add("recap.ar", "Results after Ace Race", () -> play("ar", true, false));
        scenes.add("recap.final", "Results with secret scores", () -> play("sg", true, true));
        scenes.add("recap.spectator", "Results for a spectator", () -> play("md", false, false));
        scenes.add("recap.evening", "Results of four games", RecapSamples::evening);
    }

    private static void play(String game, boolean playing, boolean hold) {
        Demo.start(game);
        Recap.receive(RecapData.parse(json(game, 5, playing, hold, false)));
    }

    private static void evening() {
        Demo.start("");
        String[] games = {"ar", "bb", "hitw", "tgttos"};
        for (int i = 0; i < games.length; i++) Recap.receive(RecapData.parse(json(games[i], i + 1, true, false, true)));
    }

    /** Something to show in the layout editor before any game was played. */
    static RecapData sample(String game, boolean hold) {
        return RecapData.parse(json(game, 5, true, hold, true));
    }

    private static JsonObject json(String game, int num, boolean playing, boolean hold, boolean quiet) {
        Random random = new Random(num * 31L + game.hashCode());
        double mult = num == 1 ? 1 : num < 4 ? 1.5 : 2;
        JsonObject o = new JsonObject();
        o.addProperty("game", game);
        o.addProperty("num", num);
        o.addProperty("of", 8);
        o.addProperty("mult", mult);
        o.addProperty("map", "Medieval");
        if (hold) o.addProperty("hold", true);
        if (quiet) o.addProperty("quiet", true);
        List<JsonObject> players = new ArrayList<>();
        JsonArray teams = new JsonArray();
        for (Teams.Look look : Teams.all()) {
            long sum = 0;
            for (Demo.Member m : Demo.roster()) {
                if (!m.team.equals(look.id())) continue;
                JsonObject p = new JsonObject();
                boolean me = m.id.equals(CrownState.selfId());
                long coins = 40 + random.nextInt(150) + (look.id().equals("blue") ? 60 : 0) + (me ? 30 : 0);
                sum += coins;
                p.addProperty("u", m.id.toString());
                p.addProperty("n", m.name);
                p.addProperty("t", m.team);
                p.addProperty("g", coins);
                p.addProperty("k", m.kills);
                p.addProperty("d", m.deaths);
                p.addProperty("a", m.assists);
                players.add(p);
            }
            if (hold) continue;
            long coins = Math.round(sum * mult);
            // Close together and yours a little behind, so that there is something to overtake.
            long before = num == 1 ? 0 : (num - 1) * 640L + random.nextInt(520) - (look.id().equals("blue") ? 60 : 0);
            JsonObject t = new JsonObject();
            t.addProperty("id", look.id());
            t.addProperty("coins", coins);
            t.addProperty("total", before + coins);
            teams.add(t);
        }
        players.sort((a, b) -> b.get("g").getAsInt() - a.get("g").getAsInt());
        JsonArray list = new JsonArray();
        for (int i = 0; i < players.size(); i++) {
            JsonObject p = players.get(i);
            p.addProperty("place", i + 1);
            if (!hold) list.add(p);
            if (playing && p.get("u").getAsString().equals(CrownState.selfId().toString())) o.add("me", mine(game, new GameData.Bag(p), hold));
        }
        o.add("teams", teams);
        o.add("players", list);
        return o;
    }

    private static JsonObject mine(String game, GameData.Bag p, boolean hold) {
        JsonObject me = new JsonObject();
        me.addProperty("t", p.s("t", ""));
        me.addProperty("k", 6);
        me.addProperty("d", p.i("d", 0));
        me.addProperty("a", 2);
        if (!hold) {
            me.addProperty("coins", p.i("g", 0));
            me.addProperty("place", p.i("place", 0));
        }
        JsonArray rounds = new JsonArray(), best = new JsonArray();
        switch (game) {
            case "ar" -> {
                me.addProperty("k", 0);
                me.addProperty("a", 0);
                me.addProperty("finish", 6);
                me.addProperty("time", 252_330);
                best.add("coins");
            }
            case "sg" -> me.addProperty("finish", 5);
            case "bb" -> {
                for (String r : new String[]{"W", "L", "W", "W", "D", "W", "L", "W", "W"}) rounds.add(r);
            }
            default -> {
                for (String r : new String[]{"4th", "1st", "9th"}) rounds.add(r);
                best.add("kills");
            }
        }
        me.add("rounds", rounds);
        me.add("best", best);
        return me;
    }
}
