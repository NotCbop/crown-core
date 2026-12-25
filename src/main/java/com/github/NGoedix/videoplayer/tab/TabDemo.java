package com.github.NGoedix.videoplayer.tab;

import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.kit.Motion;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.github.NGoedix.videoplayer.state.Teams;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Demo scenes for the player list: a game, the hub, hidden scores, a small event, a crowd and an overtake. */
final class TabDemo {

    /** @param overtake milliseconds until the standings change under the open list, 0 for never */
    private record Case(int teams, String game, String phase, boolean hold, boolean onTeam, int guests, long overtake) {}

    private static final String[] NAMES = {"Marlow", "tinyfern", "OskarPlays", "junebug_", "Kestrel9", "waffleiron", "Nixie", "BriarFox",
            "pixelpetra", "Domovoi", "soupseason", "Halcyon", "mossybrick", "Tobiah", "lanternlily42", "CrispyByte", "Vesper_", "oatmilk",
            "TheRookwoodTwins", "sundialsam", "Fennimore", "quietstorm", "Peregrin", "cloverhop", "Bramble", "ironmaple", "Saffy",
            "northerly", "Quillon", "dustbunny", "Ottoline", "riverstone", "Zephyrine", "papercrane", "Hollis", "gingersnap", "Larkin",
            "bluebottle", "Wren_", "hazelwick", "Juniper", "tidepool", "Corvid7", "moonmilk", "Alder", "saltmarsh", "Thistle", "Pim"};
    private static final long OPEN_MS = 20_000;

    private static Case scene;
    private static long changeAt;

    private TabDemo() {}

    static void register() {
        Scenes.add("tab", "Player list, in a game", () -> start(new Case(10, "skb", "live", false, true, 6, 0)));
        Scenes.add("tab.swap", "Player list, an overtake", () -> start(new Case(10, "skb", "live", false, true, 6, 1500)));
        Scenes.add("tab.lobby", "Player list, in the hub", () -> start(new Case(8, "", "lobby", false, true, 3, 0)));
        Scenes.add("tab.hidden", "Player list, hidden scores", () -> start(new Case(10, "sg", "live", true, true, 6, 0)));
        Scenes.add("tab.race", "Player list, watching a race", () -> start(new Case(8, "ar", "live", false, false, 9, 0)));
        Scenes.add("tab.small", "Player list, three teams", () -> start(new Case(3, "bb", "live", false, true, 0, 0)));
        Scenes.add("tab.crowd", "Player list, nobody on a team", () -> start(new Case(0, "", "lobby", false, false, 64, 0)));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (scene == null) return;
            if (!Demo.ownRuns()) {
                scene = null;
                TabBoard.pin(0);
                TabBoard.crowd().demo(null, Map.of());
            } else if (changeAt > 0 && Motion.now() > changeAt) {
                changeAt = 0;
                push(scene, true);
            }
        });
    }

    private static void start(Case c) {
        Demo.startOwn();
        scene = c;
        push(c, false);
        TabBoard.pin(OPEN_MS);
        changeAt = c.overtake() > 0 ? Motion.now() + c.overtake() : 0;
    }

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(("crown-demo:" + name).getBytes(StandardCharsets.UTF_8));
    }

    private static void push(Case c, boolean later) {
        CrownState.accept("event", event(c).toString());
        Random random = new Random(21);
        JsonArray teams = new JsonArray(), players = new JsonArray();
        JsonObject vitals = new JsonObject();
        Map<UUID, Integer> ping = new HashMap<>();
        int n = 0;
        for (Teams.Look look : Teams.all()) {
            // The smaller events keep Blue Bats, the team you are on here.
            if (teams.size() >= c.teams() || c.teams() < 8 && look.number() % 4 != 0 && look.number() != 1) continue;
            long coins = 0, game = 0;
            for (int i = 0; i < 4; i++) {
                boolean me = c.onTeam() && look.id().equals("blue") && i == 0;
                String name = me ? Minecraft.getInstance().getUser().getName() : NAMES[n++ % NAMES.length];
                UUID id = me ? CrownState.selfId() : id(name);
                JsonObject p = player(c, look.id(), name, id, random, look.number() == 7, me);
                if (later && look.id().equals("blue")) {
                    p.addProperty("g", p.get("g").getAsLong() + 210);
                    p.addProperty("c", p.get("c").getAsLong() + 210);
                }
                coins += p.get("c").getAsLong();
                game += p.get("g").getAsLong();
                players.add(p);
                ping.put(id, 40 + random.nextInt(500));
                JsonArray v = new JsonArray();
                v.add(3 + random.nextInt(18));
                v.add(20);
                v.add(0);
                if (!c.game().isEmpty()) vitals.add(id.toString(), v);
            }
            JsonObject t = new JsonObject();
            t.addProperty("id", look.id());
            t.addProperty("name", look.name());
            t.addProperty("coins", coins);
            t.addProperty("game", game);
            teams.add(t);
        }
        CrownState.accept("teams", teams.toString());
        CrownState.accept("players", players.toString());
        CrownState.accept("vitals", vitals.toString());
        List<Crowd.Guest> guests = new ArrayList<>();
        for (int i = 0; i < c.guests(); i++) {
            String name = NAMES[NAMES.length - 1 - i % NAMES.length] + (i >= NAMES.length ? "2" : "");
            guests.add(new Crowd.Guest(id(name), name, i < 2));
        }
        TabBoard.crowd().demo(guests, ping);
    }

    private static JsonObject event(Case c) {
        JsonObject o = new JsonObject();
        o.addProperty("id", "demo");
        o.addProperty("name", "Crown Championship 9");
        o.addProperty("phase", c.phase());
        o.addProperty("game", c.game());
        o.addProperty("num", c.hold() ? 8 : 5);
        o.addProperty("of", 8);
        o.addProperty("mult", c.game().isEmpty() ? 1 : 2);
        o.addProperty("map", c.game().equals("skb") ? "Medieval" : "");
        o.addProperty("round", c.game().isEmpty() ? 0 : 2);
        o.addProperty("rounds", c.game().isEmpty() ? 0 : 3);
        o.addProperty("hold", c.hold());
        JsonArray played = new JsonArray();
        for (String id : new String[]{"ar", "bb", "hitw", "tgttos"}) played.add(id);
        o.add("played", played);
        return o;
    }

    private static JsonObject player(Case c, String team, String name, UUID id, Random random, boolean beaten, boolean me) {
        boolean game = !c.game().isEmpty();
        int coins = 900 + random.nextInt(560), gain = game ? random.nextInt(190) : 0, dice = random.nextInt(100);
        String status = me || !game ? "alive" : beaten ? "out" : dice < 26 ? "out" : dice < 33 ? "off" : dice < 60 && c.game().equals("ar") ? "done" : "alive";
        JsonObject p = new JsonObject();
        p.addProperty("u", id.toString());
        p.addProperty("n", name);
        p.addProperty("t", team);
        p.addProperty("c", c.hold() ? 0 : coins);
        p.addProperty("g", c.hold() ? 0 : gain);
        p.addProperty("k", game && !c.game().equals("ar") ? random.nextInt(8) : 0);
        p.addProperty("s", status);
        return p;
    }
}
