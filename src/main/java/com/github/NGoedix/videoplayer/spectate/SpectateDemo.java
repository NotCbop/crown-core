package com.github.NGoedix.videoplayer.spectate;

import com.github.NGoedix.videoplayer.hud.Scenes;
import com.github.NGoedix.videoplayer.state.CrownState;
import com.github.NGoedix.videoplayer.state.Demo;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Plays the plugin's part for the demo scenes, so the keys work there as well. */
final class SpectateDemo {

    private static final int LOST_TICKS = 30;

    private static boolean on;
    private static Demo.Member target;
    /** Ticks until the watched player goes out, and until the camera moves on; -1 = not planned. */
    private static int fallIn = -1;
    private static int moveIn = -1;
    /** The games' own demos knock players out as they like; these stay as the scene needs them. */
    private static final Map<Demo.Member, String> FIXED = new HashMap<>();

    private SpectateDemo() {}

    static void register() {
        Scenes.add("spectate", "Watching a teammate", () -> start("skb", 2));
        Scenes.add("spectate.free", "Out, watching nobody", () -> start("skb", -1));
        Scenes.add("spectate.enemies", "Watching when your own team is out", () -> {
            start("sg", 0);
            for (Demo.Member m : Demo.roster()) if (m.team.equals("blue")) fix(m, "out");
            target = standing().get(0);
            say();
        });
        Scenes.add("spectate.last", "One player left to watch, in a race", () -> {
            start("ar", -1);
            for (Demo.Member m : Demo.roster()) fix(m, "done");
            target = Demo.roster().get(9);
            target.name = "WWMaximilianus_W";
            fix(target, "alive");
            Demo.push();
            say();
        });
        Scenes.add("spectate.fall", "The player you watch goes out", () -> {
            start("skb", 2);
            fallIn = 40;
        });
        ClientTickEvents.END_CLIENT_TICK.register(mc -> tick());
    }

    /** @param mate which of your team to watch, 1-3; 0 or less for nobody */
    private static void start(String game, int mate) {
        Demo.start(game);
        on = true;
        fallIn = moveIn = -1;
        target = null;
        FIXED.clear();
        int i = 0;
        for (Demo.Member m : Demo.roster()) {
            if (!m.team.equals("blue")) continue;
            fix(m, i == 0 ? "out" : "alive");
            if (i == mate) target = m;
            i++;
        }
        Demo.push();
        say();
    }

    private static void fix(Demo.Member m, String status) {
        FIXED.put(m, status);
        m.status = status;
    }

    private static List<Demo.Member> standing() {
        List<Demo.Member> out = new ArrayList<>();
        for (Demo.Member m : Demo.roster()) if (m.status.equals("alive")) out.add(m);
        return out;
    }

    /** @return false when no demo is on and the request belongs to the server */
    static boolean answer(String what) {
        if (!on || !Demo.active()) return false;
        String id = what.split(";")[0];
        target = null;
        for (Demo.Member m : standing()) if (m.id.toString().equals(id)) target = m;
        moveIn = -1;
        say();
        return true;
    }

    private static void tick() {
        if (!on) return;
        if (!Demo.active()) {
            on = false;
            return;
        }
        FIXED.forEach((m, status) -> m.status = status);
        if (fallIn >= 0 && fallIn-- == 0 && target != null) {
            fix(target, "out");
            target.health = 0;
            moveIn = LOST_TICKS;
            Demo.push();
            say();
        }
        if (moveIn >= 0 && moveIn-- == 0) {
            target = standing().get(0);
            for (Demo.Member m : standing()) if (m.team.equals("blue")) target = m;
            say();
        }
    }

    private static void say() {
        JsonObject o = new JsonObject();
        o.addProperty("can", true);
        o.addProperty("on", target != null);
        JsonArray list = new JsonArray();
        for (Demo.Member m : standing()) list.add(m.id.toString());
        o.add("list", list);
        if (target != null) {
            o.addProperty("target", target.id.toString());
            JsonArray hp = new JsonArray();
            hp.add(Math.round(target.health));
            hp.add(20);
            hp.add(target.kills > 6 ? 4 : 0);
            o.add("hp", hp);
        }
        CrownState.accept("spectate", o.toString());
    }
}
