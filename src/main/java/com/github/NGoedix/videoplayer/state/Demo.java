package com.github.NGoedix.videoplayer.state;

import com.github.NGoedix.videoplayer.hud.games.GameHud;
import com.github.NGoedix.videoplayer.hud.games.GameHuds;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * A pretend event for checking the HUD without a server: 10 teams of 4 with you among them, running clock, scores and
 * the game's own demo values. Goes through the same JSON as the real thing.
 */
public final class Demo {

    private static final String[] NAMES = {"Marlow", "tinyfern", "OskarPlays", "junebug_", "Kestrel9", "waffleiron", "Nixie", "BriarFox",
            "pixelpetra", "Domovoi", "soupseason", "Halcyon", "mossybrick", "Tobiah", "lanternlily", "CrispyByte", "Vesper_", "oatmilk",
            "Rookwood", "sundialsam", "Fennimore", "quietstorm", "Peregrin", "cloverhop", "Bramble", "ironmaple", "Saffy", "northerly",
            "Quillon", "dustbunny", "Ottoline", "riverstone", "Zephyrine", "papercrane", "Hollis", "gingersnap", "Larkin", "bluebottle", "Wren_"};

    private static boolean active;
    private static boolean own;
    private static boolean previewing;
    private static String game = "";
    private static long startedAt;
    private static long lastPush;
    private static Random random = new Random(7);
    private static final List<Member> ROSTER = new ArrayList<>();

    /** One pretend player; features may change the fields before calling {@link #push()}. */
    public static final class Member {
        public UUID id;
        public String name;
        public String team;
        public int coins, gameCoins, kills, deaths, assists;
        public String status = "alive";
        public float health = 20f;
    }

    private Demo() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (active && mc.player != null && Util.getMillis() - lastPush > 250) push();
        });
        // Also when the server is left: a demo must not go on in the next one.
        CrownState.listen(new CrownState.Listener() {
            @Override
            public void onClear() {
                active = own = false;
            }
        });
    }

    /** True while made-up data is in place: a demo runs, or the layout editor is drawing its own. */
    public static boolean active() {
        return active || own || previewing;
    }

    /**
     * For a scene that brings its own teams and players through {@link CrownState#accept}: it counts as a demo, so nothing
     * of it is recorded or filed, but this class sends nothing. Ends with {@link #stop()} or another demo.
     */
    public static void startOwn() {
        stop();
        own = true;
    }

    /** Whether such a scene is still the one on screen. */
    public static boolean ownRuns() {
        return own;
    }

    /** The layout editor has its pretend data in place, for as long as it draws. */
    public static void previewing(boolean on) {
        previewing = on;
    }

    public static List<Member> roster() {
        return ROSTER;
    }

    /** Starts the pretend event in the given game ("" for the lobby between games). */
    public static void start(String gameId) {
        active = true;
        own = false;
        game = gameId == null ? "" : gameId;
        startedAt = Util.getMillis();
        random = new Random(7);
        ROSTER.clear();
        int n = 0;
        Minecraft mc = Minecraft.getInstance();
        for (Teams.Look team : Teams.all()) {
            for (int i = 0; i < 4; i++) {
                Member m = new Member();
                boolean me = team.id().equals("blue") && i == 0;
                m.name = me ? mc.getUser().getName() : NAMES[n++ % NAMES.length];
                m.id = me ? CrownState.selfId() : UUID.nameUUIDFromBytes(("crown-demo:" + m.name).getBytes(StandardCharsets.UTF_8));
                m.team = team.id();
                m.coins = 700 + random.nextInt(900) + (11 - team.number()) * 20;
                m.gameCoins = random.nextInt(260);
                m.kills = random.nextInt(9);
                m.deaths = random.nextInt(6);
                m.assists = random.nextInt(4);
                if (!me && random.nextInt(100) < 38) m.status = "out";
                m.health = 4 + random.nextInt(17);
                ROSTER.add(m);
            }
        }
        push();
    }

    public static void stop() {
        active = own = false;
        CrownState.clear();
    }

    /** Seconds since the demo began. */
    public static float seconds() {
        return (Util.getMillis() - startedAt) / 1000f;
    }

    /** Sends the whole pretend state through {@link CrownState#accept}. */
    public static void push() {
        lastPush = Util.getMillis();
        float t = seconds();
        JsonObject event = new JsonObject();
        event.addProperty("id", "demo");
        event.addProperty("name", "Crown Championship 9");
        event.addProperty("phase", game.isEmpty() ? "lobby" : game.equals("db") ? "dodgebolt" : "live");
        event.addProperty("game", game);
        event.addProperty("num", 5);
        event.addProperty("of", 8);
        event.addProperty("mult", 2.0);
        event.addProperty("map", "Medieval");
        event.addProperty("round", 2);
        event.addProperty("rounds", 3);
        JsonArray played = new JsonArray();
        for (String id : new String[]{"ar", "bb", "hitw", "tgttos"}) played.add(id);
        event.add("played", played);
        CrownState.accept("event", event.toString());

        JsonArray teams = new JsonArray();
        JsonArray players = new JsonArray();
        JsonObject vitals = new JsonObject();
        JsonObject perTeam = new JsonObject(), perPlayer = new JsonObject();
        for (Teams.Look look : Teams.all()) {
            JsonObject team = new JsonObject();
            int coins = 0, gameCoins = 0;
            for (Member m : ROSTER) {
                if (!m.team.equals(look.id())) continue;
                coins += m.coins;
                gameCoins += m.gameCoins;
                JsonObject p = new JsonObject();
                p.addProperty("u", m.id.toString());
                p.addProperty("n", m.name);
                p.addProperty("t", m.team);
                p.addProperty("c", m.coins);
                p.addProperty("g", m.gameCoins);
                p.addProperty("k", m.kills);
                p.addProperty("d", m.deaths);
                p.addProperty("a", m.assists);
                p.addProperty("s", m.status);
                players.add(p);
                perPlayer.add(m.id.toString(), new JsonObject());
                JsonArray v = new JsonArray();
                v.add("out".equals(m.status) ? 0f : m.health);
                v.add(20f);
                v.add(0f);
                vitals.add(m.id.toString(), v);
            }
            team.addProperty("id", look.id());
            team.addProperty("n", look.number());
            team.addProperty("name", look.name());
            team.addProperty("coins", coins);
            team.addProperty("game", gameCoins);
            teams.add(team);
            perTeam.add(look.id(), new JsonObject());
        }
        CrownState.accept("teams", teams.toString());
        CrownState.accept("players", players.toString());
        CrownState.accept("vitals", vitals.toString());

        JsonObject timer = new JsonObject();
        long left = 120_000L - (long) (t * 1000f) % 120_000L;
        timer.addProperty("left", left);
        timer.addProperty("total", 120_000);
        timer.addProperty("run", true);
        timer.addProperty("label", game.isEmpty() ? "Decision Dome in" : "Round ends");
        CrownState.accept("timer", timer.toString());

        JsonObject data = new JsonObject();
        data.addProperty("id", game);
        JsonObject g = new JsonObject();
        GameHud hud = GameHuds.of(game);
        if (hud != null) hud.demo(g, perTeam, perPlayer, new Random(11), t);
        data.add("g", g);
        data.add("t", perTeam);
        data.add("p", perPlayer);
        CrownState.accept("game", data.toString());
    }
}
